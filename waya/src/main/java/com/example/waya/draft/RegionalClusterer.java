package com.example.waya.draft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.geo.GeoUtils;
import com.example.waya.geo.UnionFind;

/**
 * PRD 7.2: single-linkage clustering of non-restaurant places within epsKm of each other
 * (connected components over a pairwise-distance graph — DBSCAN with minPts=1 in effect,
 * the simplest correct implementation at this scale). Orphan singleton clusters are merged
 * into the nearest multi-member cluster when one exists.
 */
@Component
public class RegionalClusterer {

    private static final double DEFAULT_EPS_KM = 1.5;

    public List<RegionCluster> cluster(List<TripPlace> places) {
        return cluster(places, DEFAULT_EPS_KM);
    }

    public List<RegionCluster> cluster(List<TripPlace> places, double epsKm) {
        if (places.isEmpty()) {
            return new ArrayList<>();
        }

        UnionFind uf = new UnionFind(places.size());
        for (int i = 0; i < places.size(); i++) {
            for (int j = i + 1; j < places.size(); j++) {
                double d = GeoUtils.haversineKm(places.get(i).getLat(), places.get(i).getLng(),
                        places.get(j).getLat(), places.get(j).getLng());
                if (d <= epsKm) {
                    uf.union(i, j);
                }
            }
        }

        Map<Integer, RegionCluster> byRoot = new HashMap<>();
        for (int i = 0; i < places.size(); i++) {
            int root = uf.find(i);
            byRoot.computeIfAbsent(root, k -> new RegionCluster()).addMember(places.get(i));
        }
        List<RegionCluster> clusters = new ArrayList<>(byRoot.values());
        clusters.forEach(RegionCluster::recomputeCentroid);

        return mergeOrphans(clusters);
    }

    private List<RegionCluster> mergeOrphans(List<RegionCluster> clusters) {
        List<RegionCluster> big = new ArrayList<>();
        List<RegionCluster> singles = new ArrayList<>();
        for (RegionCluster c : clusters) {
            if (c.getMembers().size() > 1) {
                big.add(c);
            } else {
                singles.add(c);
            }
        }
        if (big.isEmpty()) {
            // Nothing to merge orphans into — leave every place as its own single-member cluster.
            return clusters;
        }
        for (RegionCluster single : singles) {
            RegionCluster nearest = big.get(0);
            double bestDist = Double.MAX_VALUE;
            for (RegionCluster candidate : big) {
                double d = GeoUtils.haversineKm(single.getCenterLat(), single.getCenterLng(),
                        candidate.getCenterLat(), candidate.getCenterLng());
                if (d < bestDist) {
                    bestDist = d;
                    nearest = candidate;
                }
            }
            for (TripPlace p : single.getMembers()) {
                nearest.addMember(p);
            }
            nearest.recomputeCentroid();
        }
        return big;
    }
}
