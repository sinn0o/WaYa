package com.example.waya.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.waya.entity.ScheduleBlock;

public interface ScheduleBlockRepository extends JpaRepository<ScheduleBlock, Long> {

    List<ScheduleBlock> findByTripIdOrderByDayIndexAscOrderIndexAsc(Long tripId);

    List<ScheduleBlock> findByTripIdAndDayIndexOrderByOrderIndexAsc(Long tripId, Integer dayIndex);

    void deleteByTripId(Long tripId);

    void deleteByTripIdAndDayIndex(Long tripId, Integer dayIndex);

    void deleteByTripPlaceId(Long tripPlaceId);
}
