package com.example.waya.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ExtendApplyRequest {

    @NotNull
    private Long expectedVersion;

    /** Pull-candidate tripPlaceIds the user unchecked in the preview — these stay on their
     *  original day instead of moving to the new one. */
    private List<Long> excludedTripPlaceIds = List.of();
}
