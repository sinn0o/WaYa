package com.example.waya.entity;

import java.time.Instant;

import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.MealPreference;
import com.example.waya.entity.enums.Priority;
import com.example.waya.entity.vo.KakaoPlaceRef;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A place as added to a specific trip. Always carries a concrete coordinate+name
 * snapshot (from Place at add-time, or from pin-drop/geocode for custom places) so
 * later mutation of the shared Place catalog never silently changes a trip's plan.
 */
@Entity
@Table(name = "trip_place")
@Getter
@Setter
@NoArgsConstructor
public class TripPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    /** Set when added from public-DB search; null for pin/address custom places. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id")
    private Place place;

    @Column(nullable = false)
    private String displayName;

    /** Null for a "free block" (no address/pin) — a loose, undetermined-location plan. */
    private Double lat;

    private Double lng;

    private String address;

    @Embedded
    private KakaoPlaceRef kakaoRef;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Column(nullable = false)
    private Integer stayMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MealPreference mealPreference = MealPreference.NONE;

    private String memo;

    private String district;

    /** True only for system-synthesized placeholders (e.g. "현지에서 고르기") — cleaned up and
     *  regenerated on every full "초안 다시 생성하기", unlike a user-added free block. */
    @Column(nullable = false)
    private boolean systemGenerated = false;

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

    /** Derived from category (no separate stored flag) — "숙소" is just another category now. */
    public boolean isAccommodation() {
        return category == Category.ACCOMMODATION;
    }
}
