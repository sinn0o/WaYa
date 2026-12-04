package com.example.waya.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.waya.dto.request.CreateTripRequest;
import com.example.waya.dto.request.UpdateTripRequest;
import com.example.waya.dto.response.TripCreatedResponse;
import com.example.waya.dto.response.TripDetailResponse;
import com.example.waya.dto.response.TripPlaceResponse;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripPlace;
import com.example.waya.exception.TripNotFoundException;
import com.example.waya.exception.VersionConflictException;
import com.example.waya.repository.ScheduleBlockRepository;
import com.example.waya.repository.TripDayRepository;
import com.example.waya.repository.TripPlaceRepository;
import com.example.waya.repository.TripRepository;
import com.example.waya.util.TokenGenerator;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final TripPlaceRepository tripPlaceRepository;
    private final TripDayRepository tripDayRepository;
    private final ScheduleBlockRepository scheduleBlockRepository;

    public TripService(TripRepository tripRepository, TripPlaceRepository tripPlaceRepository,
                        TripDayRepository tripDayRepository, ScheduleBlockRepository scheduleBlockRepository) {
        this.tripRepository = tripRepository;
        this.tripPlaceRepository = tripPlaceRepository;
        this.tripDayRepository = tripDayRepository;
        this.scheduleBlockRepository = scheduleBlockRepository;
    }

    @Transactional
    public TripCreatedResponse createTrip(CreateTripRequest request) {
        Trip trip = new Trip();
        trip.setTitle(request.getTitle());
        trip.setStartDate(request.getStartDate());
        trip.setEndDate(request.getEndDate());
        if (request.getDayStartTime() != null) {
            trip.setDayStartTime(request.getDayStartTime());
        }
        if (request.getDayEndTime() != null) {
            trip.setDayEndTime(request.getDayEndTime());
        }
        trip.setPace(request.getPace());
        trip.setEditToken(TokenGenerator.generate());
        trip.setViewToken(TokenGenerator.generate());
        trip = tripRepository.save(trip);

        return new TripCreatedResponse(trip.getId(), trip.getEditToken(), trip.getViewToken(),
                "/e/" + trip.getEditToken(), "/t/" + trip.getViewToken());
    }

    /** Resolves by either edit or view token; the caller is told whether it can mutate. */
    @Transactional(readOnly = true)
    public TripDetailResponse getByToken(String token) {
        Trip trip = tripRepository.findByEditToken(token).orElse(null);
        boolean editable = trip != null;
        if (trip == null) {
            trip = tripRepository.findByViewToken(token).orElse(null);
        }
        if (trip == null) {
            throw new TripNotFoundException(token);
        }
        return toDetail(trip, editable);
    }

    /** Looks up strictly by editToken — a viewToken here must resolve as not-found (404). */
    @Transactional(readOnly = true)
    public Trip requireByEditToken(String editToken) {
        return tripRepository.findByEditToken(editToken)
                .orElseThrow(() -> new TripNotFoundException(editToken));
    }

    @Transactional
    public TripDetailResponse updateTrip(String editToken, UpdateTripRequest request) {
        Trip trip = requireByEditToken(editToken);
        if (!trip.getVersion().equals(request.getExpectedVersion())) {
            throw new VersionConflictException(trip.getVersion());
        }
        if (request.getTitle() != null) {
            trip.setTitle(request.getTitle());
        }
        if (request.getStartDate() != null) {
            trip.setStartDate(request.getStartDate());
        }
        if (request.getEndDate() != null) {
            trip.setEndDate(request.getEndDate());
        }
        if (request.getDayStartTime() != null) {
            trip.setDayStartTime(request.getDayStartTime());
        }
        if (request.getDayEndTime() != null) {
            trip.setDayEndTime(request.getDayEndTime());
        }
        if (request.getPace() != null) {
            trip.setPace(request.getPace());
        }
        if (trip.getEndDate().isBefore(trip.getStartDate())) {
            throw new IllegalArgumentException("종료일이 시작일보다 앞설 수 없습니다");
        }
        trip = tripRepository.save(trip); // bumps @Version, touches updatedAt via @PreUpdate
        return toDetail(trip, true);
    }

    /** 영구 삭제 — FK 순서상 schedule_block -> trip_day -> trip_place -> trip 순으로 지운다
     *  (DraftGenerationService.generate()의 전체 재생성 때 쓰는 삭제 순서와 동일). */
    @Transactional
    public void deleteTrip(String editToken) {
        Trip trip = requireByEditToken(editToken);
        scheduleBlockRepository.deleteByTripId(trip.getId());
        tripDayRepository.deleteByTripId(trip.getId());
        tripPlaceRepository.deleteByTripId(trip.getId());
        tripRepository.delete(trip);
    }

    private TripDetailResponse toDetail(Trip trip, boolean editable) {
        List<TripPlace> tripPlaces = tripPlaceRepository.findByTripIdOrderByIdAsc(trip.getId());
        List<TripPlaceResponse> placeResponses = tripPlaces.stream().map(TripPlaceResponse::from).toList();
        String viewToken = editable ? trip.getViewToken() : null;
        return new TripDetailResponse(trip.getId(), trip.getTitle(), trip.getStartDate(), trip.getEndDate(),
                trip.getDayStartTime(), trip.getDayEndTime(), trip.getPace(), trip.getVersion(), editable,
                trip.getStatus() == com.example.waya.entity.enums.TripStatus.CONFIRMED, viewToken, placeResponses);
    }
}
