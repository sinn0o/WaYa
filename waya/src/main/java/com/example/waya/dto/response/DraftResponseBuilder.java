package com.example.waya.dto.response;

import java.util.List;

import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.Category;

public final class DraftResponseBuilder {

    private DraftResponseBuilder() {
    }

    public static DraftGenerationResponse build(List<DraftDayResponseHolder> days, List<TripPlace> deferred,
                                                  List<String> warnings) {
        List<DraftDayResponse> dayResponses = days.stream()
                .map(h -> new DraftDayResponse(h.dayIndex(), h.date(), h.clusterLabel(), h.lightDay(),
                        h.blocks().stream().map(DraftResponseBuilder::toBlockResponse).toList()))
                .toList();

        List<DeferredPlaceResponse> deferredResponses = deferred.stream()
                .map(p -> new DeferredPlaceResponse(p.getId(), p.getDisplayName()))
                .toList();

        List<String> allWarnings = new java.util.ArrayList<>(warnings);
        days.forEach(h -> h.blocks().forEach(b -> {
            if (b.getWarningMessage() != null) {
                allWarnings.add(b.getWarningMessage());
            }
        }));

        return new DraftGenerationResponse("OK", dayResponses, deferredResponses, allWarnings, List.of(), false);
    }

    /** Used by confirm/unconfirm: re-stacked days, no deferred/warnings recompute. */
    public static DraftGenerationResponse buildConfirmResponse(List<DraftDayResponseHolder> days, boolean confirmed) {
        List<DraftDayResponse> dayResponses = days.stream()
                .map(h -> new DraftDayResponse(h.dayIndex(), h.date(), h.clusterLabel(), h.lightDay(),
                        h.blocks().stream().map(DraftResponseBuilder::toBlockResponse).toList()))
                .toList();
        return new DraftGenerationResponse("OK", dayResponses, List.of(), List.of(), List.of(), confirmed);
    }

    /** Used by the trip-extension feature: only the touched days (restacked old days + brand-new
     *  ones) are included, with deferred places/warnings carried over like a normal generation. */
    public static DraftGenerationResponse buildExtendResponse(List<DraftDayResponseHolder> days,
                                                                List<TripPlace> deferred, List<String> warnings,
                                                                boolean confirmed) {
        List<DraftDayResponse> dayResponses = days.stream()
                .map(h -> new DraftDayResponse(h.dayIndex(), h.date(), h.clusterLabel(), h.lightDay(),
                        h.blocks().stream().map(DraftResponseBuilder::toBlockResponse).toList()))
                .toList();

        List<DeferredPlaceResponse> deferredResponses = deferred.stream()
                .map(p -> new DeferredPlaceResponse(p.getId(), p.getDisplayName()))
                .toList();

        List<String> allWarnings = new java.util.ArrayList<>(warnings);
        days.forEach(h -> h.blocks().forEach(b -> {
            if (b.getWarningMessage() != null) {
                allWarnings.add(b.getWarningMessage());
            }
        }));

        return new DraftGenerationResponse("OK", dayResponses, deferredResponses, allWarnings, List.of(), confirmed);
    }

    private static ScheduleBlockResponse toBlockResponse(ScheduleBlock b) {
        String placeName = b.getTripPlace() != null ? b.getTripPlace().getDisplayName() : null;
        Long tripPlaceId = b.getTripPlace() != null ? b.getTripPlace().getId() : null;
        Category category = b.getTripPlace() != null ? b.getTripPlace().getCategory() : null;
        Double lat = b.getTripPlace() != null ? b.getTripPlace().getLat() : null;
        Double lng = b.getTripPlace() != null ? b.getTripPlace().getLng() : null;
        return new ScheduleBlockResponse(b.getId(), b.getType(), tripPlaceId, placeName, category,
                b.getStartTime(), b.getEndTime(), b.getMoveMode(), b.effectiveMinutes(), b.getWarningMessage(),
                lat, lng, b.getFromLat(), b.getFromLng(), b.getToLat(), b.getToLng());
    }
}
