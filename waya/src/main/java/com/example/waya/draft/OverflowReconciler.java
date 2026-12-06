package com.example.waya.draft;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.DayStackResult;
import com.example.waya.draft.model.DraftBlock;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Priority;

/**
 * PRD 7.9: if a day overflows dayEndTime, drop the highest-weight 여유되면 place and
 * re-stack, up to a few attempts. Dropped places are routed to the trip-wide deferred
 * ("시간이 되면") list rather than attempting a cascading re-stack of a neighboring day —
 * a deliberate simplification to avoid unbounded cross-day recomputation.
 */
@Component
public class OverflowReconciler {

    private static final int MAX_ATTEMPTS = 5;

    private final DailyOrderer dailyOrderer;
    private final TimeStacker timeStacker;

    public OverflowReconciler(DailyOrderer dailyOrderer, TimeStacker timeStacker) {
        this.dailyOrderer = dailyOrderer;
        this.timeStacker = timeStacker;
    }

    public DayStackResult reconcile(Trip trip, List<TripPlace> dayStops, TripPlace accommodation,
                                     TripPlace lunchRestaurant, TripPlace dinnerRestaurant,
                                     List<TripPlace> availableCafes, boolean includeTravel,
                                     Map<Long, Integer> stayOverridesByTripPlaceId, boolean autoPlaceMeals) {
        List<TripPlace> mutableStops = new ArrayList<>(dayStops);
        List<TripPlace> overflowed = new ArrayList<>();

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            List<TripPlace> ordered = dailyOrderer.order(mutableStops, accommodation);
            // Map.of(): 이 경로는 전부 처음부터 새로 만드는 하루라(초안 생성/날짜 연장), 되살릴
            // 이전 자유 배치 시각이 없다.
            List<DraftBlock> blocks = timeStacker.stack(trip, ordered, accommodation,
                    lunchRestaurant, dinnerRestaurant, availableCafes, includeTravel, stayOverridesByTripPlaceId,
                    autoPlaceMeals, Map.of());

            LocalTime end = blocks.isEmpty() ? trip.getDayStartTime() : blocks.get(blocks.size() - 1).getEndTime();
            if (!end.isAfter(trip.getDayEndTime())) {
                return new DayStackResult(blocks, overflowed);
            }

            TripPlace toRemove = findHighestWeightIfTime(mutableStops, lunchRestaurant, dinnerRestaurant);
            if (toRemove == null) {
                if (!blocks.isEmpty()) {
                    blocks.get(blocks.size() - 1).setWarningMessage("예정 시간보다 일정이 늦어질 것 같아요");
                }
                return new DayStackResult(blocks, overflowed);
            }
            mutableStops.remove(toRemove);
            overflowed.add(toRemove);
        }

        List<TripPlace> ordered = dailyOrderer.order(mutableStops, accommodation);
        List<DraftBlock> blocks = timeStacker.stack(trip, ordered, accommodation,
                lunchRestaurant, dinnerRestaurant, availableCafes, includeTravel, stayOverridesByTripPlaceId,
                autoPlaceMeals, Map.of());
        return new DayStackResult(blocks, overflowed);
    }

    private TripPlace findHighestWeightIfTime(List<TripPlace> stops, TripPlace lunch, TripPlace dinner) {
        TripPlace best = null;
        int bestWeight = -1;
        for (TripPlace p : stops) {
            if (p == lunch || p == dinner || p.getPriority() != Priority.IF_TIME) {
                continue;
            }
            int weight = p.getStayMinutes() != null ? p.getStayMinutes() : 0;
            if (weight > bestWeight) {
                bestWeight = weight;
                best = p;
            }
        }
        return best;
    }
}
