package com.example.waya.draft;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.waya.draft.model.RegionCluster;
import com.example.waya.entity.TripPlace;
import com.example.waya.geo.CapacityConstrainedKMeans;

/** PRD 7.4: split a cluster needing d&gt;1 days into d day-sized sub-clusters. */
@Component
public class ClusterSplitter {

    private static final double TIGHT_DIAMETER_KM = 1.0;

    public List<RegionCluster> split(RegionCluster cluster, int d, int capacityMinutes, List<String> warnings) {
        String groupKey = "grp-" + UUID.randomUUID();

        if (d <= 1) {
            cluster.setGroupKey(groupKey);
            cluster.setSiblingIndex(0);
            return List.of(cluster);
        }

        List<TripPlace> members = new ArrayList<>(cluster.getMembers());
        List<TripPlace> oversized = new ArrayList<>();
        Iterator<TripPlace> it = members.iterator();
        while (it.hasNext()) {
            TripPlace p = it.next();
            int w = p.getStayMinutes() != null ? p.getStayMinutes() : 0;
            if (w > capacityMinutes) {
                oversized.add(p);
                it.remove();
                warnings.add(p.getDisplayName() + "은 체류시간이 하루 용량을 초과해 단독으로 하루를 사용합니다");
            }
        }

        int remainingD = Math.max(d - oversized.size(), members.isEmpty() ? 0 : 1);
        List<List<TripPlace>> groups;
        if (members.isEmpty()) {
            groups = new ArrayList<>();
        } else if (cluster.diameterKm() >= TIGHT_DIAMETER_KM) {
            groups = CapacityConstrainedKMeans.run(members, remainingD, capacityMinutes, 10);
        } else {
            groups = PriorityBalancedSplitter.split(members, remainingD);
        }

        List<RegionCluster> result = new ArrayList<>();
        int siblingIndex = 0;
        for (List<TripPlace> group : groups) {
            if (group.isEmpty()) {
                continue;
            }
            RegionCluster rc = new RegionCluster();
            group.forEach(rc::addMember);
            rc.recomputeCentroid();
            rc.setGroupKey(groupKey);
            rc.setSiblingIndex(siblingIndex++);
            result.add(rc);
        }
        for (TripPlace single : oversized) {
            RegionCluster rc = new RegionCluster();
            rc.addMember(single);
            rc.recomputeCentroid();
            rc.setGroupKey(groupKey);
            rc.setSiblingIndex(siblingIndex++);
            result.add(rc);
        }
        return result;
    }
}
