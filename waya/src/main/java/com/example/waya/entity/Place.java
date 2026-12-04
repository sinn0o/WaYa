package com.example.waya.entity;

import java.time.Instant;
import java.time.LocalDate;

import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.PlaceSource;
import com.example.waya.entity.enums.PlaceStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Public place database, batch-loaded from TourAPI / license CSV data.
 * Never mutated by end users directly; TripPlace snapshots what it needs at add-time.
 */
@Entity
@Table(
        name = "place",
        uniqueConstraints = @UniqueConstraint(columnNames = {"source", "source_id"}),
        indexes = @Index(name = "idx_place_status_category", columnList = "status, category")
)
@Getter
@Setter
@NoArgsConstructor
public class Place {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PlaceSource source;

    @Column(name = "source_id", nullable = false)
    private String sourceId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    private String address;

    /** One of the 5 Gwangju districts (동구/서구/남구/북구/광산구), used for cluster labeling. */
    private String district;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PlaceStatus status = PlaceStatus.ACTIVE;

    private LocalDate sourceUpdatedAt;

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
