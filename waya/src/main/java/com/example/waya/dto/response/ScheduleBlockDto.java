package com.example.waya.dto.response;

import java.time.LocalTime;

import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MoveMode;

public record ScheduleBlockDto(
        Long id,
        Integer dayIndex,
        BlockType type,
        Long tripPlaceId,
        String placeName,
        Category category,
        LocalTime startTime,
        LocalTime endTime,
        MoveMode moveMode,
        Integer minutes,
        String warningMessage,
        Double lat,
        Double lng,
        Double fromLat,
        Double fromLng,
        Double toLat,
        Double toLng
) {
    public static ScheduleBlockDto from(ScheduleBlock b) {
        String placeName = b.getTripPlace() != null ? b.getTripPlace().getDisplayName() : null;
        Long tripPlaceId = b.getTripPlace() != null ? b.getTripPlace().getId() : null;
        Category category = b.getTripPlace() != null ? b.getTripPlace().getCategory() : null;
        Double lat = b.getTripPlace() != null ? b.getTripPlace().getLat() : null;
        Double lng = b.getTripPlace() != null ? b.getTripPlace().getLng() : null;
        return new ScheduleBlockDto(b.getId(), b.getDayIndex(), b.getType(), tripPlaceId, placeName, category,
                b.getStartTime(), b.getEndTime(), b.getMoveMode(), b.effectiveMinutes(), b.getWarningMessage(),
                lat, lng, b.getFromLat(), b.getFromLng(), b.getToLat(), b.getToLng());
    }
}
