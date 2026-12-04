package com.example.waya.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.waya.entity.TripPlace;

public interface TripPlaceRepository extends JpaRepository<TripPlace, Long> {

    List<TripPlace> findByTripIdOrderByIdAsc(Long tripId);

    void deleteByTripIdAndId(Long tripId, Long id);

    void deleteByTripId(Long tripId);
}
