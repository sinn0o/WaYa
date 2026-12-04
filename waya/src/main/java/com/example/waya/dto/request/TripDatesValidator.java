package com.example.waya.dto.request;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class TripDatesValidator implements ConstraintValidator<ValidTripDates, CreateTripRequest> {

    private static final long MAX_SPAN_DAYS = 3; // 4 days = 3 nights span from start to end

    @Override
    public boolean isValid(CreateTripRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getStartDate() == null || request.getEndDate() == null) {
            return true; // let @NotNull handle missing fields
        }
        LocalDate start = request.getStartDate();
        LocalDate end = request.getEndDate();
        if (end.isBefore(start)) {
            return false;
        }
        return ChronoUnit.DAYS.between(start, end) <= MAX_SPAN_DAYS;
    }
}
