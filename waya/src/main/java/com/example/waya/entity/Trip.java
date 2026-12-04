package com.example.waya.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.example.waya.entity.enums.Pace;
import com.example.waya.entity.enums.TripStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "trip")
@Getter
@Setter
@NoArgsConstructor
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(nullable = false)
    private LocalTime dayStartTime = LocalTime.of(9, 0);

    @Column(nullable = false)
    private LocalTime dayEndTime = LocalTime.of(21, 0);

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Pace pace;

    /** DRAFT: blocks stacked by stay duration only, no travel time. CONFIRMED: real MOVE blocks included. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TripStatus status = TripStatus.DRAFT;

    @Column(nullable = false, unique = true, updatable = false)
    private String editToken;

    @Column(nullable = false, unique = true, updatable = false)
    private String viewToken;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
