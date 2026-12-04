package com.example.waya.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Per-date clustering result. Fully regenerated (delete + reinsert) on every /draft call.
 */
@Entity
@Table(name = "trip_day")
@Getter
@Setter
@NoArgsConstructor
public class TripDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(nullable = false)
    private Integer dayIndex;

    @Column(nullable = false)
    private LocalDate dateValue;

    private String clusterLabel;

    private Double centerLat;

    private Double centerLng;

    @Column(nullable = false)
    private Integer plannedMinutes = 0;

    @Column(nullable = false)
    private Integer capacityMinutes = 0;

    @Column(nullable = false)
    private boolean lightDay = false;
}
