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
                // 같은 지역이 쪼개진 형제 날짜(같은 groupKey) 중 자리가 남은 곳이 있으면 거기부터 채운다 —
                // 그래야 식당이 그룹의 첫 날에만 몰리지 않고 형제 날짜들에 고르게 퍼진다. 형제가 없거나
                // 전부 꽉 찼으면 기존처럼 바로 옆 날짜로 넘긴다.
                Integer target = leastLoadedSiblingDay(dayClusters, day, byDay);
                if (target == null) {
                    int neighbor = (day < n) ? day + 1 : day - 1;
                    target = (neighbor >= 1 && neighbor <= n && byDay.get(neighbor).size() < MAX_PER_DAY) ? neighbor : null;
                }
                if (target != null) {
                    byDay.get(target).add(farthest);
                } else {
                    deferred.add(farthest);
                }
            }
        }
        return new MealAssignmentResult(byDay, deferred);
    }

    /** dayClusters.get(currentDay-1)와 같은 groupKey(한 지역이 쪼개진 형제 날짜)를 가진 다른 날짜 중,
     *  아직 MAX_PER_DAY 미만으로 비어있는 날짜 중 가장 적게 채워진 날짜를 찾는다. groupKey가 없거나
     *  형제가 없으면(혹은 전부 꽉 찼으면) null. */
    private Integer leastLoadedSiblingDay(List<RegionCluster> dayClusters, int currentDay,
                                           Map<Integer, List<TripPlace>> byDay) {
        String groupKey = dayClusters.get(currentDay - 1).getGroupKey();
        if (groupKey == null) {
            return null;
        }
        Integer best = null;
        int bestSize = MAX_PER_DAY;
        for (int i = 0; i < dayClusters.size(); i++) {
            int dayIdx = i + 1;
            if (dayIdx == currentDay || !groupKey.equals(dayClusters.get(i).getGroupKey())) {
                continue;
            }
            int size = byDay.get(dayIdx).size();
            if (size < bestSize) {
                bestSize = size;
                best = dayIdx;
            }
        }
        return best;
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
