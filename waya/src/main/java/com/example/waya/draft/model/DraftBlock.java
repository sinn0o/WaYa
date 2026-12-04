package com.example.waya.draft.model;

import java.time.LocalTime;

import com.example.waya.entity.TripPlace;
import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.MoveMode;

import lombok.Getter;
import lombok.Setter;

/** Working (pre-persistence) representation of a single day's schedule block. */
@Getter
@Setter
public class DraftBlock {

    private BlockType type;
    private TripPlace tripPlace; // null for synthetic MEAL_SLOT/REST blocks
    private int minutes;
    private MoveMode moveMode; // MOVE only
    private Double fromLat;
    private Double fromLng;
    private Double toLat;
    private Double toLng;
    private String warningMessage;
    private LocalTime startTime;
    private LocalTime endTime;

    public static DraftBlock place(TripPlace tripPlace, int minutes) {
        DraftBlock b = new DraftBlock();
        b.type = BlockType.PLACE;
        b.tripPlace = tripPlace;
        b.minutes = minutes;
        return b;
    }

    public static DraftBlock move(MoveMode mode, int minutes, double fromLat, double fromLng,
                                   double toLat, double toLng) {
        DraftBlock b = new DraftBlock();
        b.type = BlockType.MOVE;
        b.moveMode = mode;
        b.minutes = minutes;
        b.fromLat = fromLat;
        b.fromLng = fromLng;
        b.toLat = toLat;
        b.toLng = toLng;
        return b;
    }

    public static DraftBlock mealSlot(int minutes) {
        DraftBlock b = new DraftBlock();
        b.type = BlockType.MEAL_SLOT;
        b.minutes = minutes;
        return b;
    }

    public static DraftBlock rest(int minutes, TripPlace cafe) {
        DraftBlock b = new DraftBlock();
        b.type = BlockType.REST;
        b.minutes = minutes;
        b.tripPlace = cafe; // a user-added nearby cafe, if used instead of the generic rest block
        return b;
    }

    /** Zero-duration bookend marking departure from / return to the accommodation. */
    public static DraftBlock accommodation(TripPlace accommodation) {
        DraftBlock b = new DraftBlock();
        b.type = BlockType.ACCOMMODATION;
        b.tripPlace = accommodation;
        b.minutes = 0;
        return b;
    }
}
