package com.example.waya.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.example.waya.draft.model.OverCapacitySuggestion;
import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MoveMode;

public record DraftGenerationResponse(
        String status, // OK | NEEDS_CONFIRMATION
        List<DraftDayResponse> days,
        List<DeferredPlaceResponse> deferredPlaces,
        List<String> warnings,
        List<OverCapacitySuggestion> overCapacitySuggestions,
        boolean confirmed
) {
}

record DraftDayResponse(
        int dayIndex,
        LocalDate date,
        String clusterLabel,
        boolean lightDay,
        List<ScheduleBlockResponse> blocks
) {
}

record ScheduleBlockResponse(
        Long id,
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
}

record DeferredPlaceResponse(Long tripPlaceId, String name) {
}
