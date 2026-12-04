package com.example.waya.geo;

import com.example.waya.entity.enums.Pace;

/** PRD 7.10 rest-trigger thresholds — initial values, tune via real usage. */
public final class PaceConfig {

    private PaceConfig() {
    }

    public static int threshold(Pace pace) {
        return switch (pace) {
            case RELAXED -> 6;
            case NORMAL -> 8;
            case PACKED -> 10;
        };
    }
}
