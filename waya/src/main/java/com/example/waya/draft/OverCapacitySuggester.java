package com.example.waya.draft;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.OverCapacitySuggestion;
import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Priority;

/** F7: suggest removing 2-3 non-required, low-priority, high-time-savings places. */
@Component
public class OverCapacitySuggester {

    private static final int MAX_SUGGESTIONS = 3;

    public List<OverCapacitySuggestion> suggestFromClusters(List<RegionCluster> clusters) {
        return clusters.stream()
                .flatMap(c -> c.getMembers().stream())
                .filter(p -> p.getPriority() != Priority.REQUIRED)
                .sorted(Comparator.comparingInt(this::weightOf).reversed())
                .limit(MAX_SUGGESTIONS)
                .map(p -> new OverCapacitySuggestion(p.getId(), p.getDisplayName(), weightOf(p)))
                .toList();
    }

    public List<OverCapacitySuggestion> suggestFromPlaces(List<TripPlace> places) {
        return places.stream()
                .filter(p -> p.getPriority() != Priority.REQUIRED)
                .sorted(Comparator.comparingInt(this::weightOf).reversed())
                .limit(MAX_SUGGESTIONS)
                .map(p -> new OverCapacitySuggestion(p.getId(), p.getDisplayName(), weightOf(p)))
                .toList();
    }

    private int weightOf(TripPlace p) {
        return p.getStayMinutes() != null ? p.getStayMinutes() : 0;
    }
}
