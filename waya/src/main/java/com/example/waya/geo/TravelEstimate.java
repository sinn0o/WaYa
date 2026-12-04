package com.example.waya.geo;

import com.example.waya.entity.enums.MoveMode;

public record TravelEstimate(MoveMode mode, int minutes, double distanceKm) {
}
