package com.example.waya.draft.model;

import java.util.List;
import java.util.Map;

import com.example.waya.entity.TripPlace;

public record MealAssignmentResult(Map<Integer, List<TripPlace>> byDay, List<TripPlace> deferred) {
}
