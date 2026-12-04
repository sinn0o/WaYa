package com.example.waya.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.waya.entity.Trip;

public interface TripRepository extends JpaRepository<Trip, Long> {

    Optional<Trip> findByEditToken(String editToken);

    Optional<Trip> findByViewToken(String viewToken);
}
