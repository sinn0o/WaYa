package com.example.waya.dto.request;

import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MealPreference;
import com.example.waya.entity.enums.Priority;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Either placeId (from public-DB search) or customName+lat+lng (pin/address flow) must be set.
 * customName is required whenever placeId is absent (F3: name is always user-entered for custom places).
 */
@Getter
@Setter
public class AddTripPlaceRequest {

    private Long placeId;

    private String customName;
    private Double lat;
    private Double lng;
    private String address;

    private String kakaoPlaceId;
    private String kakaoPlaceUrl;

    @NotNull
    private Category category;

    private Integer stayMinutes;

    @NotNull
    private Priority priority;

    private MealPreference mealPreference;

    private String memo;
}
