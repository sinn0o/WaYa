package com.example.waya.draft.model;

import java.util.List;

import com.example.waya.entity.TripPlace;

public record DayStackResult(List<DraftBlock> blocks, List<TripPlace> overflowed) {
}
