package com.example.waya.draft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Priority;

/**
 * PRD 7.4 fallback for clusters too tightly packed to split by distance (diameter &lt;1km):
 * balance by priority + weight instead, via greedy round-robin onto the currently-lightest group.
 */
public final class PriorityBalancedSplitter {

    private PriorityBalancedSplitter() {
    }

    public static List<List<TripPlace>> split(List<TripPlace> members, int k) {
        List<List<TripPlace>> groups = new ArrayList<>();
        for (int i = 0; i < k; i++) {
            groups.add(new ArrayList<>());
        }
        List<TripPlace> sorted = new ArrayList<>(members);
        sorted.sort(Comparator.comparingInt((TripPlace p) -> priorityRank(p.getPriority()))
                .thenComparing((TripPlace p) -> -weightOf(p)));

        int[] groupWeight = new int[k];
        for (TripPlace p : sorted) {
            int lightest = 0;
            for (int i = 1; i < k; i++) {
                if (groupWeight[i] < groupWeight[lightest]) {
                    lightest = i;
                }
            }
            groups.get(lightest).add(p);
            groupWeight[lightest] += weightOf(p);
        }
        return groups;
    }

    private static int priorityRank(Priority priority) {
        return switch (priority) {
            case REQUIRED -> 0;
            case WANT -> 1;
            case IF_TIME -> 2;
        };
    }

    private static int weightOf(TripPlace p) {
        return p.getStayMinutes() != null ? p.getStayMinutes() : 0;
    }
}
