package com.example.waya.dto.response;

import java.util.List;

/** Preview of what "fill the newly-added day" would do, before the user commits to it. */
public record ExtendPreviewResponse(
        int oldDayCount,
        int newDayCount,
        List<PullCandidateResponse> pullCandidates,
        List<LeftoverPlaceResponse> leftoverPlaces,
        boolean fillsReasonably,
        List<String> warnings
) {
}
