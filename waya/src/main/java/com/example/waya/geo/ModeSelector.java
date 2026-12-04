package com.example.waya.geo;

import com.example.waya.entity.enums.MoveMode;

public final class ModeSelector {

    private ModeSelector() {
    }

    // PRD 초깃값은 1.0km였으나, 1.0~2.0km 구간이 충분히 걸을 만한 거리인데도 버스로 튀는 문제가 실측에서
    // 드러나 2.0km로 올려 보정했다(예: 1.01km 거리가 버스 20~30분으로 나오던 사례).
    private static final double WALK_THRESHOLD_KM = 2.0;

    /** PRD section 6: <=2.0km walk; else transit; transit>=60min or >=30min slower than taxi -> taxi. */
    public static MoveMode select(double distanceKm, int transitMinutes, int taxiMinutes) {
        if (distanceKm <= WALK_THRESHOLD_KM) {
            return MoveMode.WALK;
        }
        if (transitMinutes >= 60 || transitMinutes >= taxiMinutes + 30) {
            return MoveMode.TAXI;
        }
        return MoveMode.TRANSIT;
    }
}
