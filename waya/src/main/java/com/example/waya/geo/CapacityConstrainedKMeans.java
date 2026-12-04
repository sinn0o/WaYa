package com.example.waya.geo;

import java.util.ArrayList;
import java.util.List;

import com.example.waya.entity.TripPlace;

/**
 * k-means with a capacity constraint per cluster (PRD 7.4). Seeding uses a deterministic
 * greedy farthest-point heuristic (a simplification of probabilistic k-means++ — reasonable
 * at this scale, where a trip has at most a few dozen places).
 */
public final class CapacityConstrainedKMeans {

    private CapacityConstrainedKMeans() {
    }

    public static List<List<TripPlace>> run(List<TripPlace> points, int k, int capacityMinutes, int maxIterations) {
        if (points.isEmpty()) {
            return new ArrayList<>();
        }
        k = Math.max(1, Math.min(k, points.size()));

        double[][] centroids = farthestPointSeed(points, k);
        List<List<TripPlace>> groups = assign(points, centroids, capacityMinutes);

        for (int iter = 1; iter < maxIterations; iter++) {
            double[][] newCentroids = recomputeCentroids(groups, centroids);
            groups = assign(points, newCentroids, capacityMinutes);
            centroids = newCentroids;
        }
        return groups;
    }

    private static double[][] farthestPointSeed(List<TripPlace> points, int k) {
        double[][] centroids = new double[k][2];
        TripPlace first = points.get(0);
        centroids[0][0] = first.getLat();
        centroids[0][1] = first.getLng();

        for (int c = 1; c < k; c++) {
            double bestDist = -1;
            TripPlace bestPoint = points.get(0);
            for (TripPlace p : points) {
                double minDistToChosen = Double.MAX_VALUE;
                for (int i = 0; i < c; i++) {
                    double d = GeoUtils.haversineKm(p.getLat(), p.getLng(), centroids[i][0], centroids[i][1]);
                    minDistToChosen = Math.min(minDistToChosen, d);
                }
                if (minDistToChosen > bestDist) {
                    bestDist = minDistToChosen;
                    bestPoint = p;
                }
            }
            centroids[c][0] = bestPoint.getLat();
            centroids[c][1] = bestPoint.getLng();
        }
        return centroids;
    }

    private static List<List<TripPlace>> assign(List<TripPlace> points, double[][] centroids, int capacityMinutes) {
        int k = centroids.length;
        List<List<TripPlace>> groups = new ArrayList<>();
        int[] groupWeight = new int[k];
        for (int i = 0; i < k; i++) {
            groups.add(new ArrayList<>());
        }

        for (TripPlace p : points) {
            Integer[] order = sortedCentroidIndexesByDistance(p, centroids);
            int chosen = -1;
            for (int idx : order) {
                if (groupWeight[idx] + weightOf(p) <= capacityMinutes) {
                    chosen = idx;
                    break;
                }
            }
            if (chosen == -1) {
                // all over capacity: put it in the currently-lightest group
                chosen = 0;
                for (int i = 1; i < k; i++) {
                    if (groupWeight[i] < groupWeight[chosen]) {
                        chosen = i;
                    }
                }
            }
            groups.get(chosen).add(p);
            groupWeight[chosen] += weightOf(p);
        }
        return groups;
    }

    private static Integer[] sortedCentroidIndexesByDistance(TripPlace p, double[][] centroids) {
        Integer[] idx = new Integer[centroids.length];
        for (int i = 0; i < centroids.length; i++) {
            idx[i] = i;
        }
        java.util.Arrays.sort(idx, (a, b) -> Double.compare(
                GeoUtils.haversineKm(p.getLat(), p.getLng(), centroids[a][0], centroids[a][1]),
                GeoUtils.haversineKm(p.getLat(), p.getLng(), centroids[b][0], centroids[b][1])));
        return idx;
    }

    private static double[][] recomputeCentroids(List<List<TripPlace>> groups, double[][] previous) {
        double[][] centroids = new double[groups.size()][2];
        for (int i = 0; i < groups.size(); i++) {
            List<TripPlace> group = groups.get(i);
            if (group.isEmpty()) {
                centroids[i] = previous[i];
                continue;
            }
            double sumLat = 0;
            double sumLng = 0;
            for (TripPlace p : group) {
                sumLat += p.getLat();
                sumLng += p.getLng();
            }
            centroids[i][0] = sumLat / group.size();
            centroids[i][1] = sumLng / group.size();
        }
        return centroids;
    }

    private static int weightOf(TripPlace p) {
        return p.getStayMinutes() != null ? p.getStayMinutes() : 0;
    }
}
