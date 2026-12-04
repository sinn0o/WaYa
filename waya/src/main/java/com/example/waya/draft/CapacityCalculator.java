package com.example.waya.draft;

import java.time.Duration;
import java.time.LocalTime;

import org.springframework.stereotype.Component;

import com.example.waya.entity.Trip;

/** PRD 7.1: C = activeMinutes - 2 meals(180min) - travel/rest buffer (20% of active minutes). */
@Component
public class CapacityCalculator {

    private static final int MEAL_MINUTES_PER_DAY = 180;
    private static final double BUFFER_RATIO = 0.20;

    public int computeDailyCapacityMinutes(Trip trip) {
        int activeMinutes = activeMinutes(trip.getDayStartTime(), trip.getDayEndTime());
        int buffer = (int) Math.round(activeMinutes * BUFFER_RATIO);
        return Math.max(0, activeMinutes - MEAL_MINUTES_PER_DAY - buffer);
    }

    private int activeMinutes(LocalTime start, LocalTime end) {
        return (int) Duration.between(start, end).toMinutes();
    }
}
