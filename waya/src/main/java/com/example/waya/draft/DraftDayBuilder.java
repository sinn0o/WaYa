package com.example.waya.draft;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.DraftBlock;
import com.example.waya.draft.model.DraftDayBuildResult;
import com.example.waya.draft.model.MealPairResolver;
import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripDay;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MealPreference;
import com.example.waya.entity.enums.Priority;
import com.example.waya.repository.ScheduleBlockRepository;
import com.example.waya.repository.TripDayRepository;
import com.example.waya.repository.TripPlaceRepository;

/**
 * Builds and persists a single day's {@link TripDay}/{@link ScheduleBlock} rows from a region
 * cluster + its assigned restaurants. Extracted out of {@link DraftGenerationService} so a full
 * `/draft` regenerate and the incremental "fill a newly-added day" feature ({@code
 * com.example.waya.service.TripExtensionService}) build a day through exactly the same code path
 * — no parallel reimplementation that can quietly drift apart.
 */
@Component
public class DraftDayBuilder {

    private final TripPlaceRepository tripPlaceRepository;
    private final TripDayRepository tripDayRepository;
    private final ScheduleBlockRepository scheduleBlockRepository;
    private final OverflowReconciler overflowReconciler;

    public DraftDayBuilder(TripPlaceRepository tripPlaceRepository, TripDayRepository tripDayRepository,
                            ScheduleBlockRepository scheduleBlockRepository, OverflowReconciler overflowReconciler) {
        this.tripPlaceRepository = tripPlaceRepository;
        this.tripDayRepository = tripDayRepository;
        this.scheduleBlockRepository = scheduleBlockRepository;
        this.overflowReconciler = overflowReconciler;
    }

    public DraftDayBuildResult buildAndPersistDay(Trip trip, int dayIndex, RegionCluster cluster,
                                                   List<TripPlace> dayRestaurants, TripPlace accommodation,
                                                   List<TripPlace> cafes, int capacityMinutes) {
        List<TripPlace> dayNonRestaurantStops = cluster.getMembers();
        TripPlace[] lunchDinner = MealPairResolver.resolveLunchDinner(dayRestaurants);
        TripPlace lunch = lunchDinner[0];
        TripPlace dinner = lunchDinner[1];
        if (lunch == null) {
            lunch = tripPlaceRepository.save(buildMealPlaceholder(trip, MealPreference.LUNCH));
        }
        if (dinner == null) {
            dinner = tripPlaceRepository.save(buildMealPlaceholder(trip, MealPreference.DINNER));
        }

        // 좌표 없는 "현지에서 고르기" 플레이스홀더는 TSP 좌표 계산에 넣을 수 없어 제외한다 — TimeStacker가
        // lunchRestaurant/dinnerRestaurant 파라미터로 따로 받아 식사 시간대에 맞춰 끼워넣는다.
        List<TripPlace> dayStops = new ArrayList<>(dayNonRestaurantStops);
        if (lunch.getLat() != null) {
            dayStops.add(lunch);
        }
        if (dinner.getLat() != null) {
            dayStops.add(dinner);
        }

        com.example.waya.draft.model.DayStackResult dayResult = overflowReconciler.reconcile(trip, dayStops,
                accommodation, lunch, dinner, cafes, false, Map.of(), true);

        LocalDate date = trip.getStartDate().plusDays(dayIndex - 1);
        boolean lightDay = dayNonRestaurantStops.isEmpty() && dayRestaurants.isEmpty();

        TripDay tripDay = new TripDay();
        tripDay.setTrip(trip);
        tripDay.setDayIndex(dayIndex);
        tripDay.setDateValue(date);
        tripDay.setClusterLabel(cluster.districtLabel());
        tripDay.setCenterLat(cluster.getCenterLat());
        tripDay.setCenterLng(cluster.getCenterLng());
        tripDay.setCapacityMinutes(capacityMinutes);
        tripDay.setPlannedMinutes(dayResult.blocks().stream().mapToInt(DraftBlock::getMinutes).sum());
        tripDay.setLightDay(lightDay);
        tripDayRepository.save(tripDay);

        List<ScheduleBlock> entities = persistBlocks(trip, dayIndex, dayResult.blocks());
        return new DraftDayBuildResult(tripDay, entities, dayResult.overflowed());
    }

    /**
     * Synthesizes the "현지에서 고르기" placeholder for a day that has no lunch/dinner restaurant
     * assigned. Coordinate-less (a real TripPlace so it's draggable/editable like any other stop),
     * marked systemGenerated so it's cleaned up and regenerated on every full redraft.
     */
    private TripPlace buildMealPlaceholder(Trip trip, MealPreference mealPreference) {
        TripPlace placeholder = new TripPlace();
        placeholder.setTrip(trip);
        placeholder.setDisplayName("현지에서 고르기");
        placeholder.setCategory(Category.RESTAURANT);
        placeholder.setMealPreference(mealPreference);
        placeholder.setStayMinutes(90);
        placeholder.setPriority(Priority.WANT);
        placeholder.setSystemGenerated(true);
        return placeholder;
    }

    private List<ScheduleBlock> persistBlocks(Trip trip, int dayIndex, List<DraftBlock> blocks) {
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
            sb.setFromLat(b.getFromLat());
            sb.setFromLng(b.getFromLng());
            sb.setToLat(b.getToLat());
            sb.setToLng(b.getToLng());
            sb.setWarningMessage(b.getWarningMessage());
            saved.add(scheduleBlockRepository.save(sb));
        }
        return saved;
    }
}
