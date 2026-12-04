package com.example.waya.draft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;

/** PRD 7.3: merge clusters whose weight &lt;= capacity/2 into their nearest neighbor, capacity-permitting. */
@Component
public class ClusterMerger {

    /** Opportunistic merge of genuinely small clusters only (weight &lt;= capacity/2). */
    public List<RegionCluster> mergeSmall(List<RegionCluster> clusters, int capacityMinutes) {
        List<RegionCluster> result = new ArrayList<>(clusters);
        boolean changed = true;
        while (changed && result.size() > 1) {
            changed = false;
            for (RegionCluster small : new ArrayList<>(result)) {
                if (small.weightMinutes() > capacityMinutes / 2.0) {
                    continue;
                }
                RegionCluster nearest = findNearestMergeable(small, result, capacityMinutes);
                if (nearest != null) {
                    mergeInto(nearest, small);
                    result.remove(small);
                    changed = true;
                    break;
                }
            }
        }
        return result;
    }

    /** Forced merge of the single closest pair that still fits under capacity, used when D&gt;N. */
    public boolean forceMergeSmallestPair(List<RegionCluster> clusters, int capacityMinutes) {
        RegionCluster bestA = null;
        RegionCluster bestB = null;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < clusters.size(); i++) {
            for (int j = i + 1; j < clusters.size(); j++) {
                RegionCluster a = clusters.get(i);
                RegionCluster b = clusters.get(j);
                if (a.weightMinutes() + b.weightMinutes() > capacityMinutes) {
                    continue;
                }
                double d = GeoUtils.haversineKm(a.getCenterLat(), a.getCenterLng(), b.getCenterLat(), b.getCenterLng());
                if (d < bestDist) {
                    bestDist = d;
                    bestA = a;
                    bestB = b;
                }
            }
        }
        if (bestA == null) {
            return false;
        }
        mergeInto(bestA, bestB);
        clusters.remove(bestB);
        return true;
    }

    private RegionCluster findNearestMergeable(RegionCluster small, List<RegionCluster> all, int capacityMinutes) {
        RegionCluster best = null;
        double bestDist = Double.MAX_VALUE;
        for (RegionCluster candidate : all) {
            if (candidate == small) {
                continue;
            }
            if (candidate.weightMinutes() + small.weightMinutes() > capacityMinutes) {
                continue;
            }
            double d = GeoUtils.haversineKm(small.getCenterLat(), small.getCenterLng(),
                    candidate.getCenterLat(), candidate.getCenterLng());
            if (d < bestDist) {
                bestDist = d;
                best = candidate;
            }
        }
        return best;
    }

    private void mergeInto(RegionCluster target, RegionCluster source) {
        for (TripPlace p : source.getMembers()) {
            target.addMember(p);
        }
        target.recomputeCentroid();
    }
}
