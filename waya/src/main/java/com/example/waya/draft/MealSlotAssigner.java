package com.example.waya.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.MealAssignmentResult;
import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;

/**
 * PRD 7.6: assign each restaurant to the day whose cluster-center is nearest. Meal
 * preference (lunch/dinner) decides which slot within the day; that split happens in
 * {@link DailyOrderer}/{@link com.example.waya.draft.RestInserter} time-stacking.
 */
@Component
public class MealSlotAssigner {

    private static final int MAX_PER_DAY = 2;

    /** dayClusters must have exactly one entry per day index (1..N), padded with light-day placeholders. */
    public MealAssignmentResult assign(List<RegionCluster> dayClusters, List<TripPlace> restaurants) {
        int n = dayClusters.size();
        Map<Integer, List<TripPlace>> byDay = new LinkedHashMap<>();
        for (int i = 1; i <= n; i++) {
            byDay.put(i, new ArrayList<>());
        }
        List<TripPlace> deferred = new ArrayList<>();

        if (n == 0) {
            return new MealAssignmentResult(byDay, new ArrayList<>(restaurants));
        }

        for (TripPlace restaurant : restaurants) {
            int dayIdx = nearestDayIndex(dayClusters, restaurant);
            byDay.get(dayIdx).add(restaurant);
        }

        for (int day = 1; day <= n; day++) {
            List<TripPlace> list = byDay.get(day);
            while (list.size() > MAX_PER_DAY) {
                RegionCluster cluster = dayClusters.get(day - 1);
                TripPlace farthest = farthestFrom(list, cluster);
                list.remove(farthest);
                int neighbor = (day < n) ? day + 1 : day - 1;
                if (neighbor >= 1 && neighbor <= n && byDay.get(neighbor).size() < MAX_PER_DAY) {
                    byDay.get(neighbor).add(farthest);
                } else {
                    deferred.add(farthest);
                }
            }
        }
        return new MealAssignmentResult(byDay, deferred);
    }

    private int nearestDayIndex(List<RegionCluster> dayClusters, TripPlace restaurant) {
        int best = 1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < dayClusters.size(); i++) {
            RegionCluster c = dayClusters.get(i);
            double d = GeoUtils.haversineKm(restaurant.getLat(), restaurant.getLng(), c.getCenterLat(), c.getCenterLng());
            if (d < bestDist) {
                bestDist = d;
                best = i + 1;
            }
        }
        return best;
    }

    private TripPlace farthestFrom(List<TripPlace> list, RegionCluster cluster) {
        TripPlace farthest = list.get(0);
        double bestDist = -1;
        for (TripPlace p : list) {
            double d = GeoUtils.haversineKm(p.getLat(), p.getLng(), cluster.getCenterLat(), cluster.getCenterLng());
            if (d > bestDist) {
                bestDist = d;
                farthest = p;
            }
        }
        return farthest;
    }
}
