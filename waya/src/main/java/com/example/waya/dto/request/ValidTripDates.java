package com.example.waya.dto.request;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** endDate must not be before startDate, and the span must be at most 4 days (PRD F1). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = TripDatesValidator.class)
public @interface ValidTripDates {
    String message() default "종료일이 시작일보다 앞서거나 여행 기간이 4일을 초과합니다";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
