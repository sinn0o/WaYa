package com.example.waya.dto.request;

import java.time.LocalTime;

import com.example.waya.entity.enums.MoveMode;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ScheduleFixRequest {

    @NotNull
    private Integer dayIndex;

    @NotNull
    private Long blockId;

    @NotNull
    private FixAction action;

    /** Minutes to apply (shift amount for the first 3 actions); defaults to 15 when omitted. */
    private Integer minutes;

    /** Used only by MOVE_TO_TIME: the block's new absolute start time. */
    private LocalTime newStartTime;

    /** Used only by SET_TRAVEL_MINUTES: when present, re-estimates minutes for this mode
     *  (distance-based) instead of trusting the client-sent `minutes`. */
    private MoveMode mode;

    @NotNull
    private Long expectedVersion;

    public enum FixAction {
        PUSH_DEPARTURE_EARLIER,
        SHRINK_PREVIOUS_STAY,
        SWITCH_TO_TAXI,
        /** blockId identifies the MOVE block itself; `minutes` is the new absolute duration. */
        SET_TRAVEL_MINUTES,
        /** Freely repositions a non-MOVE block to `newStartTime`, leaving gaps as free time. */
        MOVE_TO_TIME,
        /** blockId identifies a PLACE/MEAL_SLOT/REST block; `minutes` is the new absolute stay duration. */
        SET_STAY_MINUTES
    }
}
