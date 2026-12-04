package com.example.waya.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateScheduleRequest {

    @NotNull
    private Long expectedVersion;

    @NotNull
    private List<DayUpdate> days;

    @Getter
    @Setter
    public static class DayUpdate {
        @NotNull
        private Integer dayIndex;
        @NotNull
        private List<Long> tripPlaceIdsInOrder;
    }
}
