package com.example.waya.dto.response;

import java.time.LocalDate;
import java.util.List;

import com.example.waya.entity.ScheduleBlock;

/** Carries persisted entities across package boundaries so DraftResponseBuilder can map them. */
public record DraftDayResponseHolder(
        int dayIndex,
        LocalDate date,
        String clusterLabel,
        boolean lightDay,
        List<ScheduleBlock> blocks
) {
}
