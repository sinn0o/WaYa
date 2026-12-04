package com.example.waya.dto.request;

import java.time.LocalDate;
import java.time.LocalTime;

import com.example.waya.entity.enums.Pace;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ValidTripDates
public class CreateTripRequest {

    @NotBlank
    private String title;

    @NotNull
    private LocalDate startDate;

    @NotNull
    private LocalDate endDate;

    private LocalTime dayStartTime = LocalTime.of(9, 0);

    private LocalTime dayEndTime = LocalTime.of(21, 0);

    @NotNull
    private Pace pace;
}
