package com.example.waya.geo;

import org.springframework.stereotype.Component;

/**
 * PLACEHOLDER formula pending the real Gwangju published taxi fare table (PRD section 17,
 * explicitly undecided). Approximates base fare + distance-based increment only.
 */
@Component
public class TaxiFareEstimator {

    private static final int BASE_FARE_WON = 4800;
    private static final double BASE_DISTANCE_KM = 1.6;
    private static final int WON_PER_KM_OVER_BASE = 1000;

    public int estimateFareWon(double distanceKm) {
        if (distanceKm <= BASE_DISTANCE_KM) {
            return BASE_FARE_WON;
        }
        double extraKm = distanceKm - BASE_DISTANCE_KM;
        return (int) Math.round(BASE_FARE_WON + extraKm * WON_PER_KM_OVER_BASE);
    }
}
