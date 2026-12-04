package com.example.waya.draft;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.example.waya.entity.TripPlace;

/** PRD 7.7: order a day's stops (places + that day's assigned restaurants) by travel time. */
@Component
public class DailyOrderer {

    private static final int BITMASK_THRESHOLD = 8;

    private final BitmaskTspSolver bitmaskTspSolver;
    private final NearestNeighborConstructor nearestNeighborConstructor;
    private final TwoOptImprover twoOptImprover;

    public DailyOrderer(BitmaskTspSolver bitmaskTspSolver, NearestNeighborConstructor nearestNeighborConstructor,
                         TwoOptImprover twoOptImprover) {
        this.bitmaskTspSolver = bitmaskTspSolver;
        this.nearestNeighborConstructor = nearestNeighborConstructor;
        this.twoOptImprover = twoOptImprover;
    }

    /** accommodation may be null (free choice of starting stop). */
    public List<TripPlace> order(List<TripPlace> dayStops, TripPlace accommodation) {
        if (dayStops.size() <= 1) {
            return new ArrayList<>(dayStops);
        }
        double[] startCoord = accommodation != null
                ? new double[]{accommodation.getLat(), accommodation.getLng()}
                : null;

        if (dayStops.size() <= BITMASK_THRESHOLD) {
            return bitmaskTspSolver.solve(dayStops, startCoord);
        }
        List<TripPlace> nn = nearestNeighborConstructor.construct(dayStops, startCoord);
        return twoOptImprover.improve(nn, startCoord);
    }
}
