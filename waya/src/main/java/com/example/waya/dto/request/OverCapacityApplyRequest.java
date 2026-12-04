package com.example.waya.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OverCapacityApplyRequest {

    @NotNull
    private Long tripPlaceId;

    @NotNull
    private Action action;

    /** Required when action=MOVE. */
    private Integer targetDayIndex;

    @NotNull
    private Long expectedVersion;

    public enum Action {
        REMOVE,
        MOVE
    }
}
