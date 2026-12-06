package com.example.waya.service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.waya.draft.OverCapacitySuggester;
import com.example.waya.draft.TimeStacker;
import com.example.waya.draft.model.DraftBlock;
import com.example.waya.draft.model.MealPairResolver;
import com.example.waya.draft.model.OverCapacitySuggestion;
import com.example.waya.dto.request.OverCapacityApplyRequest;
import com.example.waya.dto.request.ScheduleFixRequest;
import com.example.waya.dto.request.UpdateScheduleRequest;
import com.example.waya.dto.response.DraftDayResponseHolder;
import com.example.waya.dto.response.DraftGenerationResponse;
import com.example.waya.dto.response.DraftResponseBuilder;
import com.example.waya.dto.response.ScheduleBlockDto;
import com.example.waya.dto.response.ScheduleUpdateResponse;
import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripDay;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MoveMode;
import com.example.waya.entity.enums.TripStatus;
import com.example.waya.exception.TripNotFoundException;
import com.example.waya.exception.VersionConflictException;
import com.example.waya.geo.TravelTimeEstimator;
import com.example.waya.repository.ScheduleBlockRepository;
import com.example.waya.repository.TripDayRepository;
import com.example.waya.repository.TripPlaceRepository;
import com.example.waya.repository.TripRepository;

import jakarta.persistence.EntityNotFoundException;

/**
 * F6 drag-to-reorder persistence and the 3 auto-fix actions, plus F7's per-day over-capacity
 * suggestion/apply flow. Re-ordering itself is NOT recomputed here (the client already supplies
 * the user's chosen order) — only rest-insertion/time-stacking (TimeStacker) are re-run for the
 * affected day(s), per the plan's "re-run only steps 8-10" guidance.
 */
@Service
public class ScheduleService {

    private final TripRepository tripRepository;
    private final TripPlaceRepository tripPlaceRepository;
    private final ScheduleBlockRepository scheduleBlockRepository;
    private final TripDayRepository tripDayRepository;
    private final TimeStacker timeStacker;
    private final TravelTimeEstimator travelTimeEstimator;
    private final OverCapacitySuggester overCapacitySuggester;

    public ScheduleService(TripRepository tripRepository, TripPlaceRepository tripPlaceRepository,
                            ScheduleBlockRepository scheduleBlockRepository, TripDayRepository tripDayRepository,
                            TimeStacker timeStacker, TravelTimeEstimator travelTimeEstimator,
                            OverCapacitySuggester overCapacitySuggester) {
        this.tripRepository = tripRepository;
        this.tripPlaceRepository = tripPlaceRepository;
        this.scheduleBlockRepository = scheduleBlockRepository;
        this.tripDayRepository = tripDayRepository;
        this.timeStacker = timeStacker;
        this.travelTimeEstimator = travelTimeEstimator;
        this.overCapacitySuggester = overCapacitySuggester;
    }

    @Transactional(readOnly = true)
    public List<OverCapacitySuggestion> getOverCapacitySuggestions(String editToken, int dayIndex) {
        Trip trip = requireTrip(editToken);
        List<TripPlace> stops = currentStopsForDay(trip, dayIndex);
        return overCapacitySuggester.suggestFromPlaces(stops);
    }

    /** F8 mobile "today" view: resolves by either token, returns only today's blocks. */
    @Transactional(readOnly = true)
    public List<ScheduleBlockDto> getToday(String token) {
        Trip trip = tripRepository.findByEditToken(token)
                .or(() -> tripRepository.findByViewToken(token))
                .orElseThrow(() -> new TripNotFoundException(token));
        int dayIndex = (int) (java.time.LocalDate.now().toEpochDay() - trip.getStartDate().toEpochDay()) + 1;
        if (dayIndex < 1 || dayIndex > (int) (trip.getEndDate().toEpochDay() - trip.getStartDate().toEpochDay()) + 1) {
            return List.of();
        }
        return scheduleBlockRepository.findByTripIdAndDayIndexOrderByOrderIndexAsc(trip.getId(), dayIndex)
                .stream().map(ScheduleBlockDto::from).toList();
    }

    @Transactional
    public ScheduleUpdateResponse updateSchedule(String editToken, UpdateScheduleRequest request) {
        Trip trip = requireTrip(editToken);
        checkVersion(trip, request.getExpectedVersion());
        TripPlace accommodation = findAccommodation(trip);
        boolean includeTravel = trip.getStatus() == TripStatus.CONFIRMED;

        List<ScheduleBlock> updated = new ArrayList<>();
        for (UpdateScheduleRequest.DayUpdate dayUpdate : request.getDays()) {
            List<TripPlace> stops = dayUpdate.getTripPlaceIdsInOrder().stream()
                    .map(id -> tripPlaceRepository.findById(id)
                            .orElseThrow(() -> new EntityNotFoundException("TripPlace not found: " + id)))
                    .toList();
            updated.addAll(restackDay(trip, dayUpdate.getDayIndex(), stops, accommodation, includeTravel));
        }
        bumpVersion(trip);
        return new ScheduleUpdateResponse(request.getExpectedVersion() + 1,
                updated.stream().map(ScheduleBlockDto::from).toList());
    }

    @Transactional
    public ScheduleUpdateResponse applyFix(String editToken, ScheduleFixRequest request) {
        Trip trip = requireTrip(editToken);
        checkVersion(trip, request.getExpectedVersion());

        List<ScheduleBlock> dayBlocks = scheduleBlockRepository
                .findByTripIdAndDayIndexOrderByOrderIndexAsc(trip.getId(), request.getDayIndex());
        int idx = indexOfBlockId(dayBlocks, request.getBlockId());
        if (idx < 0) {
            throw new EntityNotFoundException("ScheduleBlock not found: " + request.getBlockId());
        }
        if (dayBlocks.get(idx).getType() == BlockType.ACCOMMODATION) {
            throw new IllegalArgumentException("숙소 블록은 고정되어 있어 수정할 수 없습니다");
        }
        int minutes = request.getMinutes() != null ? request.getMinutes() : 15;

        switch (request.getAction()) {
            case PUSH_DEPARTURE_EARLIER -> {
                int shiftFromIdx = indexOfPrevType(dayBlocks, idx, BlockType.MOVE);
                shiftFrom(dayBlocks, shiftFromIdx >= 0 ? shiftFromIdx : idx, minutes);
            }
            case SHRINK_PREVIOUS_STAY -> {
                int prevIdx = indexOfPrevType(dayBlocks, idx, BlockType.PLACE);
                if (prevIdx >= 0) {
                    ScheduleBlock prevPlace = dayBlocks.get(prevIdx);
                    int newDuration = Math.max(10, prevPlace.effectiveMinutes() - minutes);
                    int actualShrink = prevPlace.effectiveMinutes() - newDuration;
                    prevPlace.setUserOverrideMinutes(newDuration);
                    prevPlace.setEndTime(prevPlace.getStartTime().plusMinutes(newDuration));
                    shiftFrom(dayBlocks, idx, actualShrink);
                }
            }
            case SWITCH_TO_TAXI -> {
                int prevIdx = indexOfPrevType(dayBlocks, idx, BlockType.MOVE);
                if (prevIdx >= 0) {
                    ScheduleBlock prevMove = dayBlocks.get(prevIdx);
                    int oldMinutes = prevMove.effectiveMinutes();
                    int newMinutes = travelTimeEstimator.minutesFor(MoveMode.TAXI,
                            prevMove.getFromLat(), prevMove.getFromLng(), prevMove.getToLat(), prevMove.getToLng());
                    prevMove.setMoveMode(MoveMode.TAXI);
                    prevMove.setUserOverrideMinutes(newMinutes);
                    prevMove.setEndTime(prevMove.getStartTime().plusMinutes(newMinutes));
                    int delta = oldMinutes - newMinutes;
                    if (delta != 0) {
                        shiftFrom(dayBlocks, idx, delta);
                    }
                }
            }
            case SET_TRAVEL_MINUTES -> {
                ScheduleBlock moveBlock = dayBlocks.get(idx);
                if (moveBlock.getType() == BlockType.MOVE) {
                    int oldMinutes = moveBlock.effectiveMinutes();
                    int newMinutes;
                    if (request.getMode() != null) {
                        // 교통수단 전환(도보/버스/택시) — 사용자가 보낸 분을 그대로 믿지 않고, 그 수단
                        // 기준으로 거리 기반 소요시간을 다시 추정한다(SWITCH_TO_TAXI가 이미 하던 것과 동일).
                        newMinutes = travelTimeEstimator.minutesFor(request.getMode(),
                                moveBlock.getFromLat(), moveBlock.getFromLng(), moveBlock.getToLat(), moveBlock.getToLng());
                        moveBlock.setMoveMode(request.getMode());
                    } else {
                        newMinutes = Math.max(0, minutes);
                    }
                    moveBlock.setUserOverrideMinutes(newMinutes);
                    moveBlock.setEndTime(moveBlock.getStartTime().plusMinutes(newMinutes));
                    int delta = oldMinutes - newMinutes;
                    if (delta != 0) {
                        shiftFrom(dayBlocks, idx + 1, delta);
                    }
                }
            }
            case SET_STAY_MINUTES -> {
                ScheduleBlock stayBlock = dayBlocks.get(idx);
                if (stayBlock.getType() != BlockType.MOVE) {
                    int oldMinutes = stayBlock.effectiveMinutes();
                    int newMinutes = Math.max(10, minutes);
                    stayBlock.setUserOverrideMinutes(newMinutes);
                    stayBlock.setEndTime(stayBlock.getStartTime().plusMinutes(newMinutes));
                    int delta = oldMinutes - newMinutes;
                    if (delta != 0) {
                        shiftFrom(dayBlocks, idx + 1, delta);
                    }
                }
            }
            case MOVE_TO_TIME -> {
                ScheduleBlock target = dayBlocks.get(idx);
                if (target.getType() != BlockType.MOVE && request.getNewStartTime() != null) {
                    // 겹치면 거부하는 대신, 겹치는 블록들 중 가장 늦게 끝나는 블록 바로 뒤로 붙인다
                    // (사용자가 그 틈에 정확히 끼워 맞출 필요 없이 대충 겹치게 놓아도 알아서 붙음).
                    LocalTime newStart = resolveOverlap(dayBlocks, target, request.getNewStartTime(), target.effectiveMinutes());
                    LocalTime newEnd = newStart.plusMinutes(target.effectiveMinutes());
                    target.setStartTime(newStart);
                    target.setEndTime(newEnd);
                    if (target.getTripPlace() != null) {
                        target.setPinnedMinStartTime(newStart);
                    }

                    int prevMoveIdx = indexOfPrevType(dayBlocks, idx, BlockType.MOVE);
                    if (prevMoveIdx >= 0) {
                        ScheduleBlock prevMove = dayBlocks.get(prevMoveIdx);
                        prevMove.setEndTime(newStart);
                        prevMove.setStartTime(newStart.minusMinutes(prevMove.effectiveMinutes()));
                    }
                    int nextMoveIdx = indexOfNextType(dayBlocks, idx, BlockType.MOVE);
                    if (nextMoveIdx >= 0) {
                        ScheduleBlock nextMove = dayBlocks.get(nextMoveIdx);
                        nextMove.setStartTime(newEnd);
                        nextMove.setEndTime(newEnd.plusMinutes(nextMove.effectiveMinutes()));
                    }
                    // 자유 배치로 시간 순서가 배열 순서와 달라질 수 있으니, 시작 시각 기준으로 다시 정렬하고
                    // orderIndex를 새로 매긴다 — 안 그러면 이후 PUSH_DEPARTURE_EARLIER 등 "배열상 이전/
                    // 다음"을 가정하는 액션들이 엉뚱한 블록을 집을 수 있다.
                    dayBlocks.sort(Comparator.comparing(ScheduleBlock::getStartTime));
                    for (int i = 0; i < dayBlocks.size(); i++) {
                        dayBlocks.get(i).setOrderIndex(i);
                    }
                }
            }
        }

        scheduleBlockRepository.saveAll(dayBlocks);
        bumpVersion(trip);
        return new ScheduleUpdateResponse(request.getExpectedVersion() + 1,
                dayBlocks.stream().map(ScheduleBlockDto::from).toList());
    }

    @Transactional
    public List<ScheduleBlockDto> applyOverCapacity(String editToken, int dayIndex, OverCapacityApplyRequest request) {
        Trip trip = requireTrip(editToken);
        checkVersion(trip, request.getExpectedVersion());
        TripPlace accommodation = findAccommodation(trip);
        boolean includeTravel = trip.getStatus() == TripStatus.CONFIRMED;

        TripPlace target = tripPlaceRepository.findById(request.getTripPlaceId())
                .orElseThrow(() -> new EntityNotFoundException("TripPlace not found: " + request.getTripPlaceId()));

        List<TripPlace> sourceStops = currentStopsForDay(trip, dayIndex);
        sourceStops.removeIf(p -> p.getId().equals(target.getId()));
        List<ScheduleBlock> result = new ArrayList<>(restackDay(trip, dayIndex, sourceStops, accommodation, includeTravel));

        if (request.getAction() == OverCapacityApplyRequest.Action.MOVE && request.getTargetDayIndex() != null) {
            List<TripPlace> targetStops = currentStopsForDay(trip, request.getTargetDayIndex());
            targetStops.add(target);
            result.addAll(restackDay(trip, request.getTargetDayIndex(), targetStops, accommodation, includeTravel));
        } else {
            tripPlaceRepository.delete(target);
        }

        bumpVersion(trip);
        return result.stream().map(ScheduleBlockDto::from).toList();
    }

    /**
     * Re-stacks every day of the trip using its CURRENT place order (no re-clustering/re-ordering),
     * toggling between the travel-free DRAFT stack and the real-travel CONFIRMED stack.
     */
    @Transactional
    public DraftGenerationResponse setConfirmed(String editToken, Long expectedVersion, boolean confirmed) {
        Trip trip = requireTrip(editToken);
        checkVersion(trip, expectedVersion);
        TripPlace accommodation = findAccommodation(trip);

        Map<Integer, TripDay> dayByIndex = tripDayRepository.findByTripIdOrderByDayIndexAsc(trip.getId()).stream()
                .collect(Collectors.toMap(TripDay::getDayIndex, d -> d));

        int n = (int) (trip.getEndDate().toEpochDay() - trip.getStartDate().toEpochDay()) + 1;
        List<DraftDayResponseHolder> dayHolders = new ArrayList<>();
        for (int dayIndex = 1; dayIndex <= n; dayIndex++) {
            List<TripPlace> stops = currentStopsForDay(trip, dayIndex);
            List<ScheduleBlock> blocks = restackDay(trip, dayIndex, stops, accommodation, confirmed);
            TripDay day = dayByIndex.get(dayIndex);
            dayHolders.add(new DraftDayResponseHolder(dayIndex,
                    day != null ? day.getDateValue() : trip.getStartDate().plusDays(dayIndex - 1),
                    day != null ? day.getClusterLabel() : null,
                    day != null && day.isLightDay(), blocks));
        }

        trip.setStatus(confirmed ? TripStatus.CONFIRMED : TripStatus.DRAFT);
        bumpVersion(trip);

        return DraftResponseBuilder.buildConfirmResponse(dayHolders, confirmed);
    }

    /**
     * A day's current user-ordered stops: PLACE blocks, plus any cafe already inserted as a REST
     * block — auto-inserted cafes aren't pinned, so the user can freely reorder them like any
     * other place once they're on the day.
     */
    List<TripPlace> currentStopsForDay(Trip trip, int dayIndex) {
        return scheduleBlockRepository.findByTripIdAndDayIndexOrderByOrderIndexAsc(trip.getId(), dayIndex).stream()
                .filter(b -> (b.getType() == BlockType.PLACE || b.getType() == BlockType.REST) && b.getTripPlace() != null)
                .map(ScheduleBlock::getTripPlace)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    List<ScheduleBlock> restackDay(Trip trip, int dayIndex, List<TripPlace> stops, TripPlace accommodation,
                                    boolean includeTravel) {
        // Capture any prior SET_STAY_MINUTES edits before the old rows are wiped, so a reorder/
        // confirm/unconfirm restack doesn't silently revert a place back to its default duration.
        Map<Long, Integer> stayOverrides = scheduleBlockRepository
                .findByTripIdAndDayIndexOrderByOrderIndexAsc(trip.getId(), dayIndex).stream()
                .filter(b -> (b.getType() == BlockType.PLACE || b.getType() == BlockType.REST)
                        && b.getTripPlace() != null && b.getUserOverrideMinutes() != null)
                .collect(Collectors.toMap(b -> b.getTripPlace().getId(), ScheduleBlock::getUserOverrideMinutes, (a, b2) -> a));

        // DRAFT 그리드에서 자유 배치(MOVE_TO_TIME)로 손봐둔 시각은, 재적재(reorder/확정/되돌리기)
        // 때도 "최소한 이 시각 이후"로는 지켜준다 — 실제 이동시간을 반영하면 자연스레 이보다 늦어질
        // 수는 있어도, 사용자가 일부러 늦춰둔 블록이 다시 앞으로 당겨지는 일은 없게 한다.
        // 반드시 pinnedMinStartTime(명시적으로 고정한 경우에만 세팅됨)만 읽어야 한다 — 그냥
        // startTime을 읽으면 자연스레 밀린 시각까지 전부 "고정값"으로 오해해서, 재적재할 때마다
        // 시각이 점점 더 뒤로 밀리기만 하는 래칫 버그가 된다.
        Map<Long, LocalTime> minStartTimes = scheduleBlockRepository
                .findByTripIdAndDayIndexOrderByOrderIndexAsc(trip.getId(), dayIndex).stream()
                .filter(b -> (b.getType() == BlockType.PLACE || b.getType() == BlockType.REST)
                        && b.getTripPlace() != null && b.getPinnedMinStartTime() != null)
                .collect(Collectors.toMap(b -> b.getTripPlace().getId(), ScheduleBlock::getPinnedMinStartTime, (a, b2) -> a));

        List<TripPlace> restaurantsInStops = stops.stream()
                .filter(p -> p.getCategory() == Category.RESTAURANT)
                .toList();
        TripPlace[] lunchDinner = MealPairResolver.resolveLunchDinner(restaurantsInStops);

        // 다른 날짜에서 이미 쓰이고 있는 카페는, 이 날이 아무리 "안 쓴 카페"로 착각해도 후보에서 뺀다 —
        // 안 그러면 같은 카페가 두 날짜에 동시에 꽂히는 중복이 생길 수 있다.
        Set<Long> usedOnOtherDays = scheduleBlockRepository.findByTripIdOrderByDayIndexAscOrderIndexAsc(trip.getId())
                .stream()
                .filter(b -> b.getDayIndex() != dayIndex && b.getTripPlace() != null)
                .map(b -> b.getTripPlace().getId())
                .collect(Collectors.toSet());

        List<TripPlace> cafePool = tripPlaceRepository.findByTripIdOrderByIdAsc(trip.getId()).stream()
                .filter(p -> p.getCategory() == Category.CAFE)
                .filter(p -> stops.stream().noneMatch(s -> s.getId().equals(p.getId())))
                .filter(p -> !usedOnOtherDays.contains(p.getId()))
                .toList();

        // autoPlaceMeals=false: this path is always a user-driven restack (reorder/confirm/unconfirm/
        // over-capacity move), so the exact order the user already has is honored — the meal-window
        // repositioning algorithm only runs during the initial /draft generation.
        List<DraftBlock> blocks = timeStacker.stack(trip, stops, accommodation, lunchDinner[0], lunchDinner[1],
                cafePool, includeTravel, stayOverrides, false, minStartTimes);

        scheduleBlockRepository.deleteByTripIdAndDayIndex(trip.getId(), dayIndex);
        List<ScheduleBlock> saved = new ArrayList<>();
        int orderIndex = 0;
        for (DraftBlock b : blocks) {
            ScheduleBlock sb = new ScheduleBlock();
            sb.setTrip(trip);
            sb.setDayIndex(dayIndex);
            sb.setOrderIndex(orderIndex++);
            sb.setType(b.getType());
            sb.setTripPlace(b.getTripPlace());
            sb.setStartTime(b.getStartTime());
            sb.setEndTime(b.getEndTime());
            sb.setMoveMode(b.getMoveMode());
            sb.setEstimatedMinutes(b.getMinutes());
            if (b.getTripPlace() != null && stayOverrides.containsKey(b.getTripPlace().getId())) {
                sb.setUserOverrideMinutes(stayOverrides.get(b.getTripPlace().getId()));
            }
            if (b.getTripPlace() != null && minStartTimes.containsKey(b.getTripPlace().getId())) {
                sb.setPinnedMinStartTime(minStartTimes.get(b.getTripPlace().getId()));
            }
            sb.setFromLat(b.getFromLat());
            sb.setFromLng(b.getFromLng());
            sb.setToLat(b.getToLat());
            sb.setToLng(b.getToLng());
            sb.setWarningMessage(b.getWarningMessage());
            saved.add(scheduleBlockRepository.save(sb));
        }
        return saved;
    }

    private void shiftFrom(List<ScheduleBlock> blocks, int fromIdx, int minutesEarlier) {
        if (fromIdx < 0 || minutesEarlier == 0) {
            return;
        }
        for (int i = fromIdx; i < blocks.size(); i++) {
            ScheduleBlock b = blocks.get(i);
            b.setStartTime(b.getStartTime().minusMinutes(minutesEarlier));
            b.setEndTime(b.getEndTime().minusMinutes(minutesEarlier));
        }
    }

    /** MOVE_TO_TIME 자유 배치의 유일한 제약 — 겹침만 금지, 간격(빈 시간)은 허용한다.
     *  MOVE/ACCOMMODATION은 자기 자리를 안 가지는(이동 구간·고정 북엔드) 블록이라 비교 대상에서 뺀다. */
    /** requestedStart에 두면 겹치는 블록이 있는 한, 그 블록들 중 가장 늦게 끝나는 시각으로 계속
     *  밀어서(연쇄적으로 겹칠 수도 있으니 반복) 더 이상 안 겹치는 시작 시각을 찾는다. */
    private LocalTime resolveOverlap(List<ScheduleBlock> dayBlocks, ScheduleBlock target,
                                      LocalTime requestedStart, int durationMinutes) {
        LocalTime start = requestedStart;
        for (int guard = 0; guard < dayBlocks.size() + 1; guard++) {
            LocalTime end = start.plusMinutes(durationMinutes);
            LocalTime latestConflictEnd = null;
            for (ScheduleBlock b : dayBlocks) {
                if (b == target || b.getType() == BlockType.MOVE || b.getType() == BlockType.ACCOMMODATION) {
                    continue;
                }
                if (start.isBefore(b.getEndTime()) && b.getStartTime().isBefore(end)) {
                    if (latestConflictEnd == null || b.getEndTime().isAfter(latestConflictEnd)) {
                        latestConflictEnd = b.getEndTime();
                    }
                }
            }
            if (latestConflictEnd == null) {
                return start;
            }
            start = latestConflictEnd;
        }
        return start;
    }

    private int indexOfBlockId(List<ScheduleBlock> blocks, Long blockId) {
        for (int i = 0; i < blocks.size(); i++) {
            if (blocks.get(i).getId().equals(blockId)) {
                return i;
            }
        }
        return -1;
    }

    private int indexOfPrevType(List<ScheduleBlock> blocks, int idx, BlockType type) {
        for (int i = idx - 1; i >= 0; i--) {
            if (blocks.get(i).getType() == type) {
                return i;
            }
        }
        return -1;
    }

    private int indexOfNextType(List<ScheduleBlock> blocks, int idx, BlockType type) {
        for (int i = idx + 1; i < blocks.size(); i++) {
            if (blocks.get(i).getType() == type) {
                return i;
            }
        }
        return -1;
    }

    TripPlace findAccommodation(Trip trip) {
        return tripPlaceRepository.findByTripIdOrderByIdAsc(trip.getId()).stream()
                .filter(TripPlace::isAccommodation)
                .findFirst()
                .orElse(null);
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
}
