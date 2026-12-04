package com.example.waya.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.example.waya.entity.enums.Pace;

public record TripDetailResponse(
        Long id,
        String title,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime dayStartTime,
        LocalTime dayEndTime,
        Pace pace,
        Long version,
        boolean editable,
        boolean confirmed,
        String viewToken, // only populated when resolved via editToken — never leaks editToken the other way
        List<TripPlaceResponse> places
) {
}
