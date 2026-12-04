package com.example.waya.dto.request;

import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MealPreference;
import com.example.waya.entity.enums.Priority;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateTripPlaceRequest {

    private Category category;
    private Integer stayMinutes;
    private Priority priority;
    private MealPreference mealPreference;
    private String memo;
    private Double lat;
    private Double lng;

    @NotNull
    private Long expectedVersion;
}
