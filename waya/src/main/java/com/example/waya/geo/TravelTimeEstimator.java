package com.example.waya.geo;

import org.springframework.stereotype.Component;

import com.example.waya.entity.enums.MoveMode;

/** Straight-line (haversine) distance-based travel time estimation, PRD section 6. */
@Component
public class TravelTimeEstimator {

    public TravelEstimate estimate(double lat1, double lng1, double lat2, double lng2) {
        double distanceKm = GeoUtils.haversineKm(lat1, lng1, lat2, lng2);
        int walkMin = walkMinutesForDistance(distanceKm);
        int transitMin = transitMinutesForDistance(distanceKm);
        int taxiMin = taxiMinutesForDistance(distanceKm);
        MoveMode mode = ModeSelector.select(distanceKm, transitMin, taxiMin);
        int minutes = switch (mode) {
            case WALK -> walkMin;
            case TRANSIT -> transitMin;
            case TAXI -> taxiMin;
        };
        return new TravelEstimate(mode, minutes, distanceKm);
    }

    public int minutesFor(MoveMode mode, double lat1, double lng1, double lat2, double lng2) {
        double distanceKm = GeoUtils.haversineKm(lat1, lng1, lat2, lng2);
        return switch (mode) {
            case WALK -> walkMinutesForDistance(distanceKm);
            case TRANSIT -> transitMinutesForDistance(distanceKm);
            case TAXI -> taxiMinutesForDistance(distanceKm);
        };
    }

    public int walkMinutes(double lat1, double lng1, double lat2, double lng2) {
        return walkMinutesForDistance(GeoUtils.haversineKm(lat1, lng1, lat2, lng2));
    }

    private int walkMinutesForDistance(double distanceKm) {
        double base = distanceKm * 1.3 / 4.2 * 60.0;
        double buffer = Math.max(base * 0.10, 5.0);
        return roundUpTo10(base + buffer);
    }

    private int transitMinutesForDistance(double distanceKm) {
        // PRD 초깃값(15분+20분 고정)은 동구 일대처럼 가까운 거리에서도 40~50분으로 나와 실측과 크게 어긋났다.
        // 정류장 도보 접근+대기(8분)만 기본으로 두고, 나머지 모드와 동일하게 버퍼를 거리 비례로 바꿔 보정했다.
        double base = 8.0 + distanceKm * 1.3 / 18.0 * 60.0;
        double buffer = Math.max(base * 0.15, 5.0);
        return roundUpTo10(base + buffer);
    }

    private int taxiMinutesForDistance(double distanceKm) {
        double base = 5.0 + distanceKm * 1.4 / 22.0 * 60.0;
        double buffer = Math.max(base * 0.20, 5.0);
        return roundUpTo10(base + buffer);
    }

    private int roundUpTo10(double minutes) {
        return (int) (Math.ceil(minutes / 10.0) * 10.0);
    }
}
