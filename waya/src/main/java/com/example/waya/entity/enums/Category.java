package com.example.waya.entity.enums;

/**
 * Default stay-minutes per PRD F4 (관광지120/전시90/쇼핑75/식당90/카페120).
 * ACCOMMODATION is a UX addition beyond PRD F4's 5 categories — it's never scheduled as a
 * destination (see TripPlace.isAccommodation()/DraftGenerationService's exclusion filter),
 * only used as a day-start/end anchor, so its stay-minutes is unused (0).
 */
public enum Category {
    TOURIST_SPOT(120),
    EXHIBITION(90),
    RESTAURANT(90),
    CAFE(120),
    SHOPPING(75),
    ACCOMMODATION(0);

    private final int defaultStayMinutes;

    Category(int defaultStayMinutes) {
        this.defaultStayMinutes = defaultStayMinutes;
    }

    public int defaultStayMinutes() {
        return defaultStayMinutes;
    }
}
