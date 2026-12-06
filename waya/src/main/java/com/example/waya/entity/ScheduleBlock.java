package com.example.waya.entity;

import java.time.LocalTime;

import com.example.waya.entity.enums.BlockType;
import com.example.waya.entity.enums.MoveMode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "schedule_block")
@Getter
@Setter
@NoArgsConstructor
public class ScheduleBlock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(nullable = false)
    private Integer dayIndex;

    @Column(nullable = false)
    private Integer orderIndex;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BlockType type;

    /** Null for synthetic MEAL_SLOT ("현지에서 고르기") / REST placeholder blocks. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_place_id")
    private TripPlace tripPlace;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    private MoveMode moveMode;

    private Integer estimatedMinutes;

    /** Takes precedence over estimatedMinutes when present. */
    private Integer userOverrideMinutes;

    /** Set only by a MOVE_TO_TIME free-placement edit — a never-earlier-than floor that a later
     *  restack (reorder/confirm/unconfirm) must honor for this place, carried forward across
     *  restacks via {@code ScheduleService.restackDay}. Unlike {@code startTime}, this is NOT
     *  whatever time the place happened to land at last time — it's only ever set by an explicit
     *  user pin, so an ordinary restack can't silently ratchet every place's time later and later. */
    private LocalTime pinnedMinStartTime;

    // Coordinate snapshot for MOVE blocks so deep links / redraw never need a join back.
    private Double fromLat;
    private Double fromLng;
    private Double toLat;
    private Double toLng;

    private String warningMessage;

    public int effectiveMinutes() {
        return userOverrideMinutes != null ? userOverrideMinutes : (estimatedMinutes != null ? estimatedMinutes : 0);
    }
}
