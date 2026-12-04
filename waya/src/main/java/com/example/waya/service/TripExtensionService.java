package com.example.waya.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.waya.draft.CapacityCalculator;
import com.example.waya.draft.ClusterReconciler;
import com.example.waya.draft.DateAssigner;
import com.example.waya.draft.DraftDayBuilder;
import com.example.waya.draft.MealSlotAssigner;
import com.example.waya.draft.RegionalClusterer;
import com.example.waya.draft.model.DraftDayBuildResult;
import com.example.waya.draft.model.MealAssignmentResult;
import com.example.waya.draft.model.ReconciliationResult;
import com.example.waya.draft.model.RegionCluster;
import com.example.waya.dto.request.ExtendApplyRequest;
import com.example.waya.dto.response.DraftDayResponseHolder;
import com.example.waya.dto.response.DraftGenerationResponse;
import com.example.waya.dto.response.DraftResponseBuilder;
import com.example.waya.dto.response.ExtendPreviewResponse;
import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripDay;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.Priority;
import com.example.waya.entity.enums.TripStatus;
import com.example.waya.exception.TripNotFoundException;
import com.example.waya.exception.VersionConflictException;
import com.example.waya.repository.ScheduleBlockRepository;
import com.example.waya.repository.TripDayRepository;
import com.example.waya.repository.TripPlaceRepository;
import com.example.waya.repository.TripRepository;

/**
 * Fills a newly-added day after a trip's date range is extended (e.g. 1박2일 → 2박3일), WITHOUT
 * re-clustering or otherwise touching the existing days' order — see the "왜 전체 재클러스터링은
 * 안 되는가" note in the design plan. Days 1..oldN are only ever subtracted from (a pull candidate
 * removed, remainder restacked via {@link ScheduleService#restackDay}); the new day(s) are built
 * from the leftover/pulled subset through the exact same {@link DraftDayBuilder} a normal
 * `/draft` generation uses.
 *
 * v1 only supports extending by exactly one day — see the plan's risk table for why going further
 * (multiple new days at once) is a meaningfully harder scheduling problem, not just "the same
 * thing twice".
 */
@Service
public class TripExtensionService {

    /** If the never-placed ("leftover") pool alone covers at least this fraction of the new
     *  day's capacity, don't touch the existing days at all. Tunable — not an exact science. */
    private static final double FILL_THRESHOLD_RATIO = 0.6;
    /** Never pull more than this many places out of any single existing day. */
    private static final int MAX_PULL_PER_DAY = 2;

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
    private final ScheduleService scheduleService;

    public TripExtensionService(TripRepository tripRepository, TripPlaceRepository tripPlaceRepository,
                                 TripDayRepository tripDayRepository, ScheduleBlockRepository scheduleBlockRepository,
                                 CapacityCalculator capacityCalculator, RegionalClusterer regionalClusterer,
                                 ClusterReconciler clusterReconciler, DateAssigner dateAssigner,
                                 MealSlotAssigner mealSlotAssigner, DraftDayBuilder draftDayBuilder,
                                 ScheduleService scheduleService) {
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
        this.scheduleService = scheduleService;
    }

    @Transactional(readOnly = true)
    public ExtendPreviewResponse preview(String editToken) {
        Trip trip = requireTrip(editToken);
        ExtensionPlan plan = computePlan(trip, Set.of());

        List<com.example.waya.dto.response.PullCandidateResponse> pullResponses = plan.pulledPlaces().stream()
                .map(p -> new com.example.waya.dto.response.PullCandidateResponse(p.place().getId(),
                        p.place().getDisplayName(), effectiveStay(p.place()), p.fromDayIndex()))
                .toList();
        List<com.example.waya.dto.response.LeftoverPlaceResponse> leftoverResponses = plan.leftoverPlaces().stream()
                .map(p -> new com.example.waya.dto.response.LeftoverPlaceResponse(p.getId(), p.getDisplayName()))
                .toList();
        boolean fillsReasonably = plan.pulledPlaces().isEmpty();
        return new ExtendPreviewResponse(plan.oldN(), plan.newN(), pullResponses, leftoverResponses,
                fillsReasonably, plan.warnings());
    }

    @Transactional
    public DraftGenerationResponse apply(String editToken, ExtendApplyRequest request) {
        Trip trip = requireTrip(editToken);
        checkVersion(trip, request.getExpectedVersion());
        Set<Long> excluded = new HashSet<>(
                request.getExcludedTripPlaceIds() != null ? request.getExcludedTripPlaceIds() : List.of());

        ExtensionPlan plan = computePlan(trip, excluded);
        if (plan.numNewDays() <= 0) {
            throw new IllegalArgumentException("늘어난 날짜가 없습니다 — 날짜를 먼저 늘려주세요");
        }

        boolean includeTravel = trip.getStatus() == TripStatus.CONFIRMED;
        List<DraftDayResponseHolder> touchedHolders = new ArrayList<>();
        List<TripPlace> deferred = new ArrayList<>();
        List<String> warnings = new ArrayList<>(plan.warnings());

        // 1) 장소를 뺏긴 기존 날짜만 재계산 — 나머지 장소는 순서 그대로 유지.
        var pullsByOldDay = plan.pulledPlaces().stream()
                .collect(java.util.stream.Collectors.groupingBy(PulledPlace::fromDayIndex));
        for (var entry : pullsByOldDay.entrySet()) {
            int oldDayIndex = entry.getKey();
            Set<Long> removeIds = entry.getValue().stream().map(p -> p.place().getId())
                    .collect(java.util.stream.Collectors.toSet());
            List<TripPlace> remaining = scheduleService.currentStopsForDay(trip, oldDayIndex).stream()
                    .filter(p -> !removeIds.contains(p.getId()))
                    .toList();
            List<ScheduleBlock> blocks = scheduleService.restackDay(trip, oldDayIndex, remaining,
                    plan.accommodation(), includeTravel);
            TripDay day = plan.oldDaysByIndex().get(oldDayIndex);
            touchedHolders.add(new DraftDayResponseHolder(oldDayIndex, day.getDateValue(), day.getClusterLabel(),
                    day.isLightDay(), blocks));
        }

        // 2) 새 날짜(들) 생성 — 기존 /draft 생성과 완전히 동일한 DraftDayBuilder를 그대로 사용.
        for (int i = 0; i < plan.numNewDays(); i++) {
            int dayIndex = plan.oldN() + 1 + i;
            RegionCluster cluster = i < plan.orderedClusters().size() ? plan.orderedClusters().get(i) : emptyCluster();
            List<TripPlace> dayRestaurants = plan.mealAssignment().byDay().getOrDefault(i + 1, List.of());
            DraftDayBuildResult result = draftDayBuilder.buildAndPersistDay(trip, dayIndex, cluster, dayRestaurants,
                    plan.accommodation(), plan.leftoverCafes(), plan.capacityMinutes());
            deferred.addAll(result.overflowed());
            touchedHolders.add(new DraftDayResponseHolder(dayIndex, result.tripDay().getDateValue(),
                    result.tripDay().getClusterLabel(), result.tripDay().isLightDay(), result.blocks()));
        }

        bumpVersion(trip);
        return DraftResponseBuilder.buildExtendResponse(touchedHolders, deferred, warnings, includeTravel);
    }

    private ExtensionPlan computePlan(Trip trip, Set<Long> excludedFromPull) {
        List<TripDay> oldDays = tripDayRepository.findByTripIdOrderByDayIndexAsc(trip.getId());
        int oldN = oldDays.stream().mapToInt(TripDay::getDayIndex).max().orElse(0);
        int newN = (int) (trip.getEndDate().toEpochDay() - trip.getStartDate().toEpochDay()) + 1;
        int numNewDays = newN - oldN;

        if (oldN <= 0 || numNewDays <= 0) {
            return ExtensionPlan.none(oldN, newN);
        }
        if (numNewDays > 1) {
            throw new IllegalArgumentException("한 번에 하루씩만 늘려주세요 (지금은 " + numNewDays + "일 늘어났어요)");
        }

        var oldDaysByIndex = oldDays.stream()
                .collect(java.util.stream.Collectors.toMap(TripDay::getDayIndex, d -> d));

        List<TripPlace> tripPlaces = tripPlaceRepository.findByTripIdOrderByIdAsc(trip.getId());
        TripPlace accommodation = tripPlaces.stream().filter(TripPlace::isAccommodation).findFirst().orElse(null);

        Set<Long> usedPlaceIds = scheduleBlockRepository.findByTripIdOrderByDayIndexAscOrderIndexAsc(trip.getId())
                .stream()
                .filter(b -> b.getDayIndex() <= oldN && b.getTripPlace() != null)
                .map(b -> b.getTripPlace().getId())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

        List<TripPlace> leftoverPlaces = tripPlaces.stream()
                .filter(p -> !p.isAccommodation() && p.getLat() != null && !p.isSystemGenerated())
                .filter(p -> p.getCategory() != Category.RESTAURANT && p.getCategory() != Category.CAFE)
                .filter(p -> !usedPlaceIds.contains(p.getId()))
                .toList();
        List<TripPlace> leftoverRestaurants = tripPlaces.stream()
                .filter(p -> !p.isAccommodation() && p.getLat() != null && !p.isSystemGenerated())
                .filter(p -> p.getCategory() == Category.RESTAURANT)
                .filter(p -> !usedPlaceIds.contains(p.getId()))
                .toList();
        List<TripPlace> leftoverCafes = tripPlaces.stream()
                .filter(p -> !p.isAccommodation() && p.getLat() != null && !p.isSystemGenerated())
                .filter(p -> p.getCategory() == Category.CAFE)
                .filter(p -> !usedPlaceIds.contains(p.getId()))
                .toList();

        int capacityMinutes = capacityCalculator.computeDailyCapacityMinutes(trip);
        int targetMinutes = capacityMinutes * numNewDays;
        int leftoverMinutes = leftoverPlaces.stream().mapToInt(TripExtensionService::stayMinutesOf).sum();

        List<PulledPlace> pulled = new ArrayList<>();
        if (leftoverMinutes < targetMinutes * FILL_THRESHOLD_RATIO) {
            pulled = pullFromOldDays(trip, oldN, excludedFromPull, targetMinutes - leftoverMinutes);
        }

        List<TripPlace> newDayPool = new ArrayList<>(leftoverPlaces);
        pulled.forEach(p -> newDayPool.add(p.place()));

        List<String> warnings = new ArrayList<>();
        List<RegionCluster> clusters = regionalClusterer.cluster(newDayPool);
        ReconciliationResult reconciliation = clusterReconciler.reconcile(clusters, numNewDays, capacityMinutes,
                true, warnings);
        List<RegionCluster> orderedClusters = dateAssigner.assign(reconciliation.dayClusters(), accommodation);
        padToSize(orderedClusters, numNewDays, accommodation);

        MealAssignmentResult mealAssignment = mealSlotAssigner.assign(orderedClusters, leftoverRestaurants);
        warnings.addAll(reconciliation.deferredToIfTime().stream()
                .map(p -> p.getDisplayName() + "은(는) 새 날짜에도 다 들어가지 못해 '시간이 되면'으로 남았어요")
                .toList());

        return new ExtensionPlan(oldN, newN, numNewDays, oldDaysByIndex, accommodation, leftoverPlaces, leftoverCafes,
                pulled, orderedClusters, mealAssignment, capacityMinutes, warnings);
    }

    /** Greedily pulls up to `neededMinutes` worth of non-required, non-meal places out of the
     *  existing days — IF_TIME first, then WANT, biggest stay-minutes first within each tier
     *  (the exact same ranking {@code OverCapacitySuggester} already uses). Never empties a day's
     *  last non-meal place, never pulls more than {@link #MAX_PULL_PER_DAY} from one day. */
    private List<PulledPlace> pullFromOldDays(Trip trip, int oldN, Set<Long> excludedFromPull, int neededMinutes) {
        record Candidate(TripPlace place, int dayIndex) {
        }
        List<Candidate> candidates = new ArrayList<>();
        var pullCountByDay = new java.util.HashMap<Integer, Integer>();
        var nonMealCountByDay = new java.util.HashMap<Integer, Integer>();

        for (int d = 1; d <= oldN; d++) {
            List<TripPlace> stops = scheduleService.currentStopsForDay(trip, d);
            List<TripPlace> nonMeal = stops.stream()
                    .filter(p -> p.getCategory() != Category.RESTAURANT && p.getCategory() != Category.CAFE)
                    .toList();
            nonMealCountByDay.put(d, nonMeal.size());
            for (TripPlace p : nonMeal) {
                if (p.getPriority() != Priority.REQUIRED && !excludedFromPull.contains(p.getId())) {
                    candidates.add(new Candidate(p, d));
                }
            }
        }

        candidates.sort(Comparator
                .comparingInt((Candidate c) -> priorityRank(c.place().getPriority()))
                .reversed()
                .thenComparingInt(c -> -stayMinutesOf(c.place())));

        List<PulledPlace> pulled = new ArrayList<>();
        int gathered = 0;
        for (Candidate c : candidates) {
            if (gathered >= neededMinutes) {
                break;
            }
            int alreadyPulled = pullCountByDay.getOrDefault(c.dayIndex(), 0);
            if (alreadyPulled >= MAX_PULL_PER_DAY) {
                continue;
            }
            int remainingNonMeal = nonMealCountByDay.get(c.dayIndex()) - alreadyPulled;
            if (remainingNonMeal <= 1) {
                continue; // 그 날의 마지막 비식사 일정은 남겨둔다
            }
            pulled.add(new PulledPlace(c.place(), c.dayIndex()));
            pullCountByDay.merge(c.dayIndex(), 1, Integer::sum);
            gathered += stayMinutesOf(c.place());
        }
        return pulled;
    }

    private int priorityRank(Priority priority) {
        // IF_TIME이 WANT보다 먼저 빠져나가야 하므로(덜 아쉬운 것부터), IF_TIME에 더 높은 순위를 준다.
        return switch (priority) {
            case IF_TIME -> 2;
            case WANT -> 1;
            case REQUIRED -> 0;
        };
    }

    private void padToSize(List<RegionCluster> orderedClusters, int size, TripPlace accommodation) {
        while (orderedClusters.size() < size) {
            RegionCluster empty = new RegionCluster();
            if (accommodation != null) {
                empty.setCenterLat(accommodation.getLat());
                empty.setCenterLng(accommodation.getLng());
            }
            orderedClusters.add(empty);
        }
    }

    private RegionCluster emptyCluster() {
        return new RegionCluster();
    }

    private static int stayMinutesOf(TripPlace p) {
        return p.getStayMinutes() != null ? p.getStayMinutes() : 0;
    }

    private int effectiveStay(TripPlace p) {
        return stayMinutesOf(p);
    }

    private Trip requireTrip(String editToken) {
        return tripRepository.findByEditToken(editToken).orElseThrow(() -> new TripNotFoundException(editToken));
    }

    private void checkVersion(Trip trip, Long expectedVersion) {
        if (!trip.getVersion().equals(expectedVersion)) {
            throw new VersionConflictException(trip.getVersion());
        }
    }

    private void bumpVersion(Trip trip) {
        trip.setUpdatedAt(java.time.Instant.now());
        tripRepository.save(trip);
    }

    private record PulledPlace(TripPlace place, int fromDayIndex) {
    }

    private record ExtensionPlan(
            int oldN,
            int newN,
            int numNewDays,
            java.util.Map<Integer, TripDay> oldDaysByIndex,
            TripPlace accommodation,
            List<TripPlace> leftoverPlaces,
            List<TripPlace> leftoverCafes,
            List<PulledPlace> pulledPlaces,
            List<RegionCluster> orderedClusters,
            MealAssignmentResult mealAssignment,
            int capacityMinutes,
            List<String> warnings
    ) {
        static ExtensionPlan none(int oldN, int newN) {
            return new ExtensionPlan(oldN, newN, 0, java.util.Map.of(), null, List.of(), List.of(), List.of(),
                    List.of(), new MealAssignmentResult(java.util.Map.of(), List.of()), 0, List.of());
        }
    }
}
