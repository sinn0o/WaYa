package com.example.waya.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.waya.draft.model.DraftDayBuildResult;
import com.example.waya.draft.model.MealAssignmentResult;
import com.example.waya.draft.model.ReconciliationResult;
import com.example.waya.draft.model.RegionCluster;
import com.example.waya.dto.response.DraftGenerationResponse;
import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripDay;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.TripStatus;
import com.example.waya.repository.ScheduleBlockRepository;
import com.example.waya.repository.TripDayRepository;
import com.example.waya.repository.TripPlaceRepository;
import com.example.waya.repository.TripRepository;

import jakarta.persistence.EntityNotFoundException;

/**
 * Orchestrates PRD section 7 end to end: regional clustering -> day-count reconciliation ->
 * splitting/merging -> date assignment -> meal-slot assignment -> per-day ordering/time-stacking
 * -> persistence. A full regenerate-and-replace on every call (no incremental diffing).
 *
 * CAFE-category trip places are deliberately excluded from clustering/TSP ordering and used
 * only as the candidate pool for rest-insertion (PRD F4's "카페 120분(휴식용 카페 30분)" split
 * is resolved this way, since there is no separate "is this a rest cafe" flag on TripPlace).
 */
@Service
public class DraftGenerationService {

    private final TripRepository tripRepository;
    private final TripPlaceRepository tripPlaceRepository;
    private final TripDayRepository tripDayRepository;
    private final ScheduleBlockRepository scheduleBlockRepository;

    private final CapacityCalculator capacityCalculator;
    private final RegionalClusterer regionalClusterer;
    private final ClusterReconciler clusterReconciler;
    private final DateAssigner dateAssigner;
    private final MealSlotAssigner mealSlotAssigner;
    private final DraftDayBuilder draftDayBuilder;

    public DraftGenerationService(TripRepository tripRepository, TripPlaceRepository tripPlaceRepository,
                                   TripDayRepository tripDayRepository, ScheduleBlockRepository scheduleBlockRepository,
                                   CapacityCalculator capacityCalculator, RegionalClusterer regionalClusterer,
                                   ClusterReconciler clusterReconciler, DateAssigner dateAssigner,
                                   MealSlotAssigner mealSlotAssigner, DraftDayBuilder draftDayBuilder) {
        this.tripRepository = tripRepository;
        this.tripPlaceRepository = tripPlaceRepository;
        this.tripDayRepository = tripDayRepository;
        this.scheduleBlockRepository = scheduleBlockRepository;
        this.capacityCalculator = capacityCalculator;
        this.regionalClusterer = regionalClusterer;
        this.clusterReconciler = clusterReconciler;
        this.dateAssigner = dateAssigner;
        this.mealSlotAssigner = mealSlotAssigner;
        this.draftDayBuilder = draftDayBuilder;
    }

    /**
     * Returns the already-persisted schedule as-is (no regeneration), or null if this trip has
     * never had a draft generated — the caller should fall back to {@link #generate} in that case.
     * Lets reloading the /draft page resume an edited/confirmed itinerary instead of silently
     * wiping it back to a freshly-regenerated one on every visit.
     */
    @Transactional(readOnly = true)
    public DraftGenerationResponse getExisting(String token) {
        // 읽기 전용이라 viewToken으로도 조회 가능해야 한다 — /t/{viewToken}/draft(공유 링크로 보기)도
        // 똑같이 이 엔드포인트를 타는데, editToken만 받으면 그 페이지에서 "일정을 불러오지 못했습니다"
        // 로 바로 깨진다. 쓰기 작업(generate 등)은 여전히 editToken만 허용해 수정 권한을 지킨다.
        Trip trip = tripRepository.findByEditToken(token).or(() -> tripRepository.findByViewToken(token))
                .orElseThrow(() -> new EntityNotFoundException("Trip not found: " + token));
        List<TripDay> tripDays = tripDayRepository.findByTripIdOrderByDayIndexAsc(trip.getId());
        if (tripDays.isEmpty()) {
            return null;
        }
        Map<Integer, List<ScheduleBlock>> blocksByDay = scheduleBlockRepository
                .findByTripIdOrderByDayIndexAscOrderIndexAsc(trip.getId()).stream()
                .collect(Collectors.groupingBy(ScheduleBlock::getDayIndex, LinkedHashMap::new, Collectors.toList()));
        List<com.example.waya.dto.response.DraftDayResponseHolder> holders = tripDays.stream()
                .map(d -> new com.example.waya.dto.response.DraftDayResponseHolder(d.getDayIndex(), d.getDateValue(),
                        d.getClusterLabel(), d.isLightDay(), blocksByDay.getOrDefault(d.getDayIndex(), List.of())))
                .toList();
        return com.example.waya.dto.response.DraftResponseBuilder.buildConfirmResponse(holders,
                trip.getStatus() == TripStatus.CONFIRMED);
    }

    @Transactional
    public DraftGenerationResponse generate(String editToken, boolean forceProceed) {
        return generate(editToken, forceProceed, java.util.Set.of());
    }

    /**
     * @param excludedTripPlaceIds places to leave out of this generation only(용량 초과 추천에서
     *                             "선택한 장소만 데려가고 진행하기") — they stay in the trip's place
     *                             list untouched, just don't participate in clustering/scheduling
     *                             for this run, so they're never deleted and reappear on the next
     *                             regenerate unless excluded again.
     */
    @Transactional
    public DraftGenerationResponse generate(String editToken, boolean forceProceed, java.util.Set<Long> excludedTripPlaceIds) {
        Trip trip = tripRepository.findByEditToken(editToken)
                .orElseThrow(() -> new EntityNotFoundException("Trip not found: " + editToken));
        List<TripPlace> tripPlaces = tripPlaceRepository.findByTripIdOrderByIdAsc(trip.getId());
        if (excludedTripPlaceIds != null && !excludedTripPlaceIds.isEmpty()) {
            tripPlaces = tripPlaces.stream().filter(p -> !excludedTripPlaceIds.contains(p.getId())).toList();
        }

        // Full replace: wipe the previous draft's schedule before touching trip_place rows
        // (schedule_block FKs trip_place, so the leftover placeholder cleanup below must come after this).
        scheduleBlockRepository.deleteByTripId(trip.getId());
        tripDayRepository.deleteByTripId(trip.getId());

        List<TripPlace> staleSystemGenerated = tripPlaces.stream().filter(TripPlace::isSystemGenerated).toList();
        if (!staleSystemGenerated.isEmpty()) {
            tripPlaceRepository.deleteAll(staleSystemGenerated);
            tripPlaces = tripPlaces.stream().filter(p -> !p.isSystemGenerated()).toList();
        }

        TripPlace accommodation = tripPlaces.stream().filter(TripPlace::isAccommodation).findFirst().orElse(null);
        // 좌표 없는 "자유 블록"(사용자가 직접 추가한, 미확정 위치의 일정)은 클러스터링/TSP/식당 거리 계산에
        // 참여할 수 없다 — 초안 자동 생성에는 끼워넣지 않고, 사용자가 드래그로 직접 배치하도록 둔다.
        List<TripPlace> clusterInputs = tripPlaces.stream()
                .filter(p -> !p.isAccommodation() && p.getLat() != null)
                .filter(p -> p.getCategory() != Category.RESTAURANT && p.getCategory() != Category.CAFE)
                .toList();
        List<TripPlace> restaurants = tripPlaces.stream()
                .filter(p -> !p.isAccommodation() && p.getLat() != null && p.getCategory() == Category.RESTAURANT)
                .toList();
        // 가변 리스트로 들고 있다가, 어느 날짜가 카페를 하나 골라 쓰면 그 즉시 풀에서 빼서 다음 날짜가
        // 같은 카페를 중복으로 또 고르지 않게 한다(각 날짜는 독립적으로 TimeStacker를 돌리므로, 이 목록을
        // 공유해서 넘기지 않으면 같은 카페가 여러 날짜에 동시에 꽂힐 수 있다).
        List<TripPlace> cafes = new ArrayList<>(tripPlaces.stream()
                .filter(p -> !p.isAccommodation() && p.getLat() != null && p.getCategory() == Category.CAFE)
                .toList());

        int n = (int) (trip.getEndDate().toEpochDay() - trip.getStartDate().toEpochDay()) + 1;
        int capacityMinutes = capacityCalculator.computeDailyCapacityMinutes(trip);

        List<String> warnings = new ArrayList<>();
        List<RegionCluster> clusters = regionalClusterer.cluster(clusterInputs);
        ReconciliationResult reconciliation = clusterReconciler.reconcile(clusters, n, capacityMinutes, forceProceed, warnings);

        if (reconciliation.needsConfirmation()) {
            return new DraftGenerationResponse("NEEDS_CONFIRMATION", List.of(), List.of(), warnings,
                    reconciliation.suggestions(), false);
        }

        List<RegionCluster> orderedClusters = dateAssigner.assign(reconciliation.dayClusters(), accommodation);
        padWithLightDays(orderedClusters, n, clusterInputs, accommodation);

        MealAssignmentResult mealAssignment = mealSlotAssigner.assign(orderedClusters, restaurants);

        List<TripPlace> deferred = new ArrayList<>(reconciliation.deferredToIfTime());
        deferred.addAll(mealAssignment.deferred());

        List<com.example.waya.dto.response.DraftDayResponseHolder> dayHolders = new ArrayList<>();

        for (int dayIndex = 1; dayIndex <= n; dayIndex++) {
            RegionCluster cluster = orderedClusters.get(dayIndex - 1);
            List<TripPlace> dayRestaurants = mealAssignment.byDay().getOrDefault(dayIndex, List.of());
            DraftDayBuildResult result = draftDayBuilder.buildAndPersistDay(trip, dayIndex, cluster, dayRestaurants,
                    accommodation, cafes, capacityMinutes);
            deferred.addAll(result.overflowed());
            // 이 날짜가 자동으로 고른 카페는 다음 날짜들의 후보 풀에서 제거한다.
            result.blocks().stream()
                    .filter(b -> b.getTripPlace() != null && b.getTripPlace().getCategory() == Category.CAFE)
                    .forEach(b -> cafes.removeIf(c -> c.getId().equals(b.getTripPlace().getId())));
            dayHolders.add(new com.example.waya.dto.response.DraftDayResponseHolder(dayIndex,
                    result.tripDay().getDateValue(), result.tripDay().getClusterLabel(), result.tripDay().isLightDay(),
                    result.blocks()));
        }

        trip.setStatus(TripStatus.DRAFT);
        tripRepository.save(trip);

        return com.example.waya.dto.response.DraftResponseBuilder.build(dayHolders, deferred, warnings);
    }

    private void padWithLightDays(List<RegionCluster> orderedClusters, int n, List<TripPlace> clusterInputs,
                                   TripPlace accommodation) {
        if (orderedClusters.size() >= n) {
            return;
        }
        double[] fallback = fallbackCenter(orderedClusters, clusterInputs, accommodation);
        while (orderedClusters.size() < n) {
            RegionCluster empty = new RegionCluster();
            empty.setCenterLat(fallback[0]);
            empty.setCenterLng(fallback[1]);
            orderedClusters.add(empty);
        }
    }

    private double[] fallbackCenter(List<RegionCluster> orderedClusters, List<TripPlace> clusterInputs,
                                     TripPlace accommodation) {
        if (!orderedClusters.isEmpty()) {
            RegionCluster last = orderedClusters.get(orderedClusters.size() - 1);
            return new double[]{last.getCenterLat(), last.getCenterLng()};
        }
        if (accommodation != null) {
            return new double[]{accommodation.getLat(), accommodation.getLng()};
        }
        if (!clusterInputs.isEmpty()) {
            double sumLat = 0;
            double sumLng = 0;
            for (TripPlace p : clusterInputs) {
                sumLat += p.getLat();
                sumLng += p.getLng();
            }
            return new double[]{sumLat / clusterInputs.size(), sumLng / clusterInputs.size()};
        }
        return new double[]{35.1595, 126.8526}; // Gwangju city center fallback
    }
}
