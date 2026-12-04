package com.example.waya.dto.response;

/** A place that was never placed in any existing day — fills the new day first, no choice needed. */
public record LeftoverPlaceResponse(Long tripPlaceId, String name) {
}
