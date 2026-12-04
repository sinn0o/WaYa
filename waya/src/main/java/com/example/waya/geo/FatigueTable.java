package com.example.waya.geo;

import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MoveMode;

/** PRD 7.10 — fatigue delta per hour by block type. Initial values, tune via real usage. */
public final class FatigueTable {

    private FatigueTable() {
    }

    public static double perHourRate(BlockType type, Category category, MoveMode moveMode) {
        if (type == BlockType.MOVE) {
            if (moveMode == null) {
                return 0;
            }
            return switch (moveMode) {
                case WALK -> 2;
                case TRANSIT -> 1;
                case TAXI -> 0;
            };
        }
        if (type == BlockType.MEAL_SLOT) {
            return -2;
        }
        if (type == BlockType.REST) {
            return -3;
        }
        // PLACE
        if (category == null) {
            return 0;
        }
        return switch (category) {
            case TOURIST_SPOT -> 3;
            case EXHIBITION, SHOPPING -> 2;
            case RESTAURANT -> -2;
            case CAFE -> -3;
            case ACCOMMODATION -> 0; // never scheduled as a PLACE block, defensive only
        };
    }
}
