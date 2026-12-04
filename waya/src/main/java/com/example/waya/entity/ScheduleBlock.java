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
