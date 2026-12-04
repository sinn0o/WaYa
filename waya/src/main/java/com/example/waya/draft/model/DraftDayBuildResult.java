package com.example.waya.draft.model;

import java.util.List;

import com.example.waya.entity.ScheduleBlock;
import com.example.waya.entity.TripDay;
import com.example.waya.entity.TripPlace;

/** What {@code DraftDayBuilder.buildAndPersistDay} hands back: the persisted day, its persisted
 *  blocks, and any place that didn't fit and got pushed to the trip-wide deferred list. */
public record DraftDayBuildResult(TripDay tripDay, List<ScheduleBlock> blocks, List<TripPlace> overflowed) {
}
