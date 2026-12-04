package com.example.waya.draft.model;

import java.util.List;

import com.example.waya.entity.TripPlace;

public record ReconciliationResult(
        boolean needsConfirmation,
        List<RegionCluster> dayClusters,
        List<OverCapacitySuggestion> suggestions,
        List<TripPlace> deferredToIfTime
) {
}
