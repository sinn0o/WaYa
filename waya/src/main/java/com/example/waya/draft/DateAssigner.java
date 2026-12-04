package com.example.waya.draft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;

/**
 * PRD 7.5: order day-sized clusters across the trip's dates. Sub-clusters split from the
 * same parent region (shared groupKey) are kept together, in their assigned sibling order,
 * and the whole trip's day count N is small (&lt;=4) so brute-force permutation is cheap.
 */
@Component
public class DateAssigner {

    public List<RegionCluster> assign(List<RegionCluster> dayClusters, TripPlace accommodation) {
        List<List<RegionCluster>> groups = groupBySiblingOrder(dayClusters);
        if (groups.size() <= 1) {
            return flatten(groups);
        }

        List<List<RegionCluster>> middle = new ArrayList<>(groups);
        List<RegionCluster> first = null;
        List<RegionCluster> last = null;

        if (accommodation != null) {
            first = removeNearestGroup(middle, accommodation.getLat(), accommodation.getLng());
            if (!middle.isEmpty()) {
                last = removeNearestGroup(middle, accommodation.getLat(), accommodation.getLng());
            }
        }

        List<List<RegionCluster>> bestOrder = bruteForcePermute(middle);

        List<List<RegionCluster>> finalOrder = new ArrayList<>();
        if (first != null) {
            finalOrder.add(first);
        }
        finalOrder.addAll(bestOrder);
        if (last != null) {
            finalOrder.add(last);
        }
        return flatten(finalOrder);
    }

    private List<List<RegionCluster>> groupBySiblingOrder(List<RegionCluster> dayClusters) {
        Map<String, List<RegionCluster>> byGroup = new LinkedHashMap<>();
        for (RegionCluster c : dayClusters) {
            byGroup.computeIfAbsent(c.getGroupKey(), k -> new ArrayList<>()).add(c);
        }
        for (List<RegionCluster> group : byGroup.values()) {
            group.sort(Comparator.comparingInt(RegionCluster::getSiblingIndex));
        }
        return new ArrayList<>(byGroup.values());
    }

    private List<RegionCluster> removeNearestGroup(List<List<RegionCluster>> groups, double lat, double lng) {
        List<RegionCluster> nearest = null;
        double bestDist = Double.MAX_VALUE;
        for (List<RegionCluster> group : groups) {
            for (RegionCluster c : group) {
                double d = GeoUtils.haversineKm(lat, lng, c.getCenterLat(), c.getCenterLng());
                if (d < bestDist) {
                    bestDist = d;
                    nearest = group;
                }
            }
        }
        if (nearest != null) {
            groups.remove(nearest);
        }
        return nearest;
    }

    /** N<=4 total days means at most a handful of groups — full permutation search is cheap. */
    private List<List<RegionCluster>> bruteForcePermute(List<List<RegionCluster>> groups) {
        if (groups.size() <= 1) {
            return groups;
        }
        List<List<List<RegionCluster>>> permutations = new ArrayList<>();
        permute(groups, 0, permutations);

        List<List<RegionCluster>> best = permutations.get(0);
        double bestCost = totalTransitionCost(best);
        for (List<List<RegionCluster>> candidate : permutations) {
            double cost = totalTransitionCost(candidate);
            if (cost < bestCost) {
                bestCost = cost;
                best = candidate;
            }
        }
        return best;
    }

    private void permute(List<List<RegionCluster>> items, int k, List<List<List<RegionCluster>>> out) {
        if (k == items.size()) {
            out.add(new ArrayList<>(items));
            return;
        }
        for (int i = k; i < items.size(); i++) {
            Collections.swap(items, k, i);
            permute(items, k + 1, out);
            Collections.swap(items, k, i);
        }
    }

    private double totalTransitionCost(List<List<RegionCluster>> order) {
        double cost = 0;
        for (int i = 0; i < order.size() - 1; i++) {
            RegionCluster from = order.get(i).get(order.get(i).size() - 1);
            RegionCluster to = order.get(i + 1).get(0);
            cost += GeoUtils.haversineKm(from.getCenterLat(), from.getCenterLng(), to.getCenterLat(), to.getCenterLng());
        }
        return cost;
    }

    private List<RegionCluster> flatten(List<List<RegionCluster>> groups) {
        List<RegionCluster> result = new ArrayList<>();
        for (List<RegionCluster> group : groups) {
            result.addAll(group);
        }
        return result;
    }
}
