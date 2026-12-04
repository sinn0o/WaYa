package com.example.waya.dto.response;

import com.example.waya.entity.Place;
import com.example.waya.entity.enums.Category;

public record PlaceSummaryResponse(
        Long id,
        String name,
        Category category,
        Double lat,
        Double lng,
        String address,
        String district
) {
    public static PlaceSummaryResponse from(Place place) {
        return new PlaceSummaryResponse(place.getId(), place.getName(), place.getCategory(),
                place.getLat(), place.getLng(), place.getAddress(), place.getDistrict());
    }
}
