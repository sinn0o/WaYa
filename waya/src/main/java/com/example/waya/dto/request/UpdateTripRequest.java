package com.example.waya.dto.request;

import java.time.LocalDate;
import java.time.LocalTime;

import com.example.waya.entity.enums.Pace;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateTripRequest {

    private String title;
    private LocalDate startDate;
    private LocalDate endDate;
    private LocalTime dayStartTime;
    private LocalTime dayEndTime;
    private Pace pace;

    @NotNull
    private Long expectedVersion;
}
