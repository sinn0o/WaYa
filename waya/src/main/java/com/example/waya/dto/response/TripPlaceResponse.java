package com.example.waya.dto.response;

import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MealPreference;
import com.example.waya.entity.enums.Priority;

public record TripPlaceResponse(
        Long id,
        String displayName,
        Double lat,
        Double lng,
        String address,
        Category category,
        Integer stayMinutes,
        Priority priority,
        MealPreference mealPreference,
        String memo,
        boolean accommodation,
        String kakaoPlaceId,
        String kakaoPlaceUrl
) {
    public static TripPlaceResponse from(TripPlace tp) {
        String kakaoId = tp.getKakaoRef() != null ? tp.getKakaoRef().getKakaoPlaceId() : null;
        String kakaoUrl = tp.getKakaoRef() != null ? tp.getKakaoRef().getKakaoPlaceUrl() : null;
        return new TripPlaceResponse(tp.getId(), tp.getDisplayName(), tp.getLat(), tp.getLng(),
                tp.getAddress(), tp.getCategory(), tp.getStayMinutes(), tp.getPriority(),
                tp.getMealPreference(), tp.getMemo(), tp.isAccommodation(), kakaoId, kakaoUrl);
    }
}
