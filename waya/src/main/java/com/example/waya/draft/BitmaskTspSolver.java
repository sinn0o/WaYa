package com.example.waya.draft;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.entity.TripPlace;
import com.example.waya.geo.TravelTimeEstimator;

/**
 * Held-Karp DP for the shortest Hamiltonian PATH (not cycle) visiting all of a day's stops,
 * minimizing travel time only (PRD 7.7; meal-window/fatigue penalties are applied afterward
 * as a documented post-hoc approximation rather than embedded in the DP state). Usable up to
 * ~8-10 stops (state space 2^n * n).
 */
@Component
public class BitmaskTspSolver {

    private final TravelTimeEstimator travelTimeEstimator;

    public BitmaskTspSolver(TravelTimeEstimator travelTimeEstimator) {
        this.travelTimeEstimator = travelTimeEstimator;
    }

    /** startCoord null means free choice of starting stop (minimized along with the rest). */
    public List<TripPlace> solve(List<TripPlace> stops, double[] startCoord) {
        int n = stops.size();
        if (n == 0) {
            return new ArrayList<>();
        }
        if (n == 1) {
            return new ArrayList<>(stops);
        }

        int[][] cost = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i != j) {
                    cost[i][j] = travelMinutes(stops.get(i), stops.get(j));
                }
            }
        }
        int[] startCost = new int[n];
        for (int i = 0; i < n; i++) {
            startCost[i] = startCoord != null ? travelMinutesFromCoord(startCoord, stops.get(i)) : 0;
        }

        int fullMask = (1 << n) - 1;
        int[][] dp = new int[1 << n][n];
        int[][] parent = new int[1 << n][n];
        for (int[] row : dp) {
            java.util.Arrays.fill(row, Integer.MAX_VALUE / 2);
        }
        for (int i = 0; i < n; i++) {
            dp[1 << i][i] = startCost[i];
            parent[1 << i][i] = -1;
        }

        for (int mask = 1; mask <= fullMask; mask++) {
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) == 0 || dp[mask][i] >= Integer.MAX_VALUE / 2) {
                    continue;
                }
                for (int j = 0; j < n; j++) {
                    if ((mask & (1 << j)) != 0) {
                        continue;
                    }
                    int nextMask = mask | (1 << j);
                    int candidate = dp[mask][i] + cost[i][j];
                    if (candidate < dp[nextMask][j]) {
                        dp[nextMask][j] = candidate;
                        parent[nextMask][j] = i;
                    }
                }
            }
        }

        int bestEnd = 0;
        int bestCost = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            if (dp[fullMask][i] < bestCost) {
                bestCost = dp[fullMask][i];
                bestEnd = i;
            }
        }

        int[] order = new int[n];
        int mask = fullMask;
        int cur = bestEnd;
        for (int idx = n - 1; idx >= 0; idx--) {
            order[idx] = cur;
            int prev = parent[mask][cur];
            mask ^= (1 << cur);
            cur = prev;
        }

        List<TripPlace> result = new ArrayList<>(n);
        for (int idx : order) {
            result.add(stops.get(idx));
        }
        return result;
    }

    private int travelMinutes(TripPlace a, TripPlace b) {
        return travelTimeEstimator.estimate(a.getLat(), a.getLng(), b.getLat(), b.getLng()).minutes();
    }

    private int travelMinutesFromCoord(double[] coord, TripPlace b) {
        return travelTimeEstimator.estimate(coord[0], coord[1], b.getLat(), b.getLng()).minutes();
    }
}
