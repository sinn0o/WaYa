package com.example.waya.service;

import java.time.LocalTime;
import java.util.ArrayList;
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
                    int newMinutes = Math.max(0, minutes);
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
                    LocalTime newStart = request.getNewStartTime();
                    LocalTime newEnd = newStart.plusMinutes(target.effectiveMinutes());
                    target.setStartTime(newStart);
                    target.setEndTime(newEnd);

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
                cafePool, includeTravel, stayOverrides, false);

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
