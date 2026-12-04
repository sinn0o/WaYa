package com.example.waya.draft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.OverCapacitySuggestion;
import com.example.waya.draft.model.ReconciliationResult;
import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Priority;

/** PRD 7.3: reconcile the number of regional clusters against the trip's day count N. */
@Component
public class ClusterReconciler {

    private final ClusterMerger clusterMerger;
    private final ClusterSplitter clusterSplitter;
    private final OverCapacitySuggester overCapacitySuggester;

    public ClusterReconciler(ClusterMerger clusterMerger, ClusterSplitter clusterSplitter,
                              OverCapacitySuggester overCapacitySuggester) {
        this.clusterMerger = clusterMerger;
        this.clusterSplitter = clusterSplitter;
        this.overCapacitySuggester = overCapacitySuggester;
    }

    public ReconciliationResult reconcile(List<RegionCluster> clusters, int n, int capacityMinutes,
                                           boolean forceProceed, List<String> warnings) {
        List<RegionCluster> working = new ArrayList<>(clusters);

        if (working.size() > n) {
            working = clusterMerger.mergeSmall(working, capacityMinutes);
        }

        int d = sumRequiredDays(working, capacityMinutes);

        if (d > n) {
            if (!forceProceed) {
                List<OverCapacitySuggestion> suggestions = overCapacitySuggester.suggestFromClusters(working);
                return new ReconciliationResult(true, List.of(), suggestions, List.of());
            }
            List<TripPlace> deferred = new ArrayList<>();
            int guard = 0;
            while (d > n && guard++ < 200) {
                boolean merged = clusterMerger.forceMergeSmallestPair(working, capacityMinutes);
                if (!merged) {
                    TripPlace dropped = dropLowestPriorityMember(working);
                    if (dropped == null) {
                        break;
                    }
                    deferred.add(dropped);
                }
                working.removeIf(c -> c.getMembers().isEmpty());
                d = sumRequiredDays(working, capacityMinutes);
            }
            List<RegionCluster> dayClusters = splitAllToDaySize(working, capacityMinutes, warnings);
            return new ReconciliationResult(false, dayClusters, List.of(), deferred);
        }

        if (d < n) {
            int guard = 0;
            while (d < n && guard++ < 50) {
                RegionCluster largest = working.stream()
                        .filter(c -> c.getMembers().size() > 1)
                        .max(Comparator.comparingInt(RegionCluster::weightMinutes))
                        .orElse(null);
                if (largest == null) {
                    break; // cannot split further; remaining slack becomes light days downstream
                }
                working.remove(largest);
                int newD = largest.requiredDays(capacityMinutes) + 1;
                List<RegionCluster> split = clusterSplitter.split(largest, newD, capacityMinutes, warnings);
                working.addAll(split);
                // split() already tags sub-pieces with groupKey/siblingIndex and each requires exactly 1 day
                d = sumDaySizedCount(working, capacityMinutes);
            }
        }

        List<RegionCluster> dayClusters = splitAllToDaySize(working, capacityMinutes, warnings);
        return new ReconciliationResult(false, dayClusters, List.of(), List.of());
    }

    private List<RegionCluster> splitAllToDaySize(List<RegionCluster> working, int capacityMinutes,
                                                    List<String> warnings) {
        List<RegionCluster> result = new ArrayList<>();
        for (RegionCluster cluster : working) {
            int d = cluster.requiredDays(capacityMinutes);
            result.addAll(clusterSplitter.split(cluster, d, capacityMinutes, warnings));
        }
        return result;
    }

    private int sumRequiredDays(List<RegionCluster> clusters, int capacityMinutes) {
        return clusters.stream().mapToInt(c -> c.requiredDays(capacityMinutes)).sum();
    }

    /** After an in-progress split, each produced cluster represents exactly one day. */
    private int sumDaySizedCount(List<RegionCluster> working, int capacityMinutes) {
        int total = 0;
        for (RegionCluster c : working) {
            total += (c.getGroupKey() != null) ? 1 : c.requiredDays(capacityMinutes);
        }
        return total;
    }

    private TripPlace dropLowestPriorityMember(List<RegionCluster> clusters) {
        TripPlace best = null;
        RegionCluster bestCluster = null;
        for (RegionCluster c : clusters) {
            for (TripPlace p : c.getMembers()) {
                if (p.getPriority() == Priority.REQUIRED) {
                    continue;
                }
                if (best == null || rank(p.getPriority()) > rank(best.getPriority())
                        || (rank(p.getPriority()) == rank(best.getPriority())
                            && weight(p) > weight(best))) {
                    best = p;
                    bestCluster = c;
                }
            }
        }
        if (best != null) {
            bestCluster.getMembers().remove(best);
            bestCluster.recomputeCentroid();
        }
        return best;
    }

    private int rank(Priority priority) {
        return switch (priority) {
            case REQUIRED -> 0;
            case WANT -> 1;
            case IF_TIME -> 2;
        };
    }

    private int weight(TripPlace p) {
        return p.getStayMinutes() != null ? p.getStayMinutes() : 0;
    }
}
