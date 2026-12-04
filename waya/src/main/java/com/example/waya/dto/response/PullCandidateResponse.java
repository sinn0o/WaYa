package com.example.waya.dto.response;

/** A place the system proposes moving out of an existing day to help fill the new day.
 *  Checked by default in the UI — the user unchecks ones they'd rather keep where they are. */
public record PullCandidateResponse(Long tripPlaceId, String name, int stayMinutes, int fromDayIndex) {
}
