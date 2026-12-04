package com.example.waya.entity.enums;

public enum BlockType {
    PLACE,
    MOVE,
    MEAL_SLOT,
    REST,
    /** Fixed bookend marking the day's start/end at the trip's accommodation — never reorderable or editable. */
    ACCOMMODATION
}
