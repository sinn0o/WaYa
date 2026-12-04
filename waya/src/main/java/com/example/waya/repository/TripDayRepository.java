package com.example.waya.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.waya.entity.TripDay;

public interface TripDayRepository extends JpaRepository<TripDay, Long> {

    List<TripDay> findByTripIdOrderByDayIndexAsc(Long tripId);

    void deleteByTripId(Long tripId);
}
