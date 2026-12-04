package com.example.waya.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.waya.dto.request.AddTripPlaceRequest;
import com.example.waya.dto.request.UpdateTripPlaceRequest;
import com.example.waya.dto.response.TripPlaceResponse;
import com.example.waya.entity.Place;
import com.example.waya.entity.Trip;
import com.example.waya.entity.TripPlace;
import com.example.waya.entity.vo.KakaoPlaceRef;
import com.example.waya.exception.VersionConflictException;
import com.example.waya.geo.DistrictLookup;
import com.example.waya.repository.PlaceRepository;
import com.example.waya.repository.ScheduleBlockRepository;
import com.example.waya.repository.TripPlaceRepository;
import com.example.waya.repository.TripRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class TripPlaceService {

    private final TripRepository tripRepository;
    private final TripPlaceRepository tripPlaceRepository;
    private final PlaceRepository placeRepository;
    private final ScheduleBlockRepository scheduleBlockRepository;

    public TripPlaceService(TripRepository tripRepository, TripPlaceRepository tripPlaceRepository,
                             PlaceRepository placeRepository, ScheduleBlockRepository scheduleBlockRepository) {
        this.tripRepository = tripRepository;
        this.tripPlaceRepository = tripPlaceRepository;
        this.placeRepository = placeRepository;
        this.scheduleBlockRepository = scheduleBlockRepository;
    }

    @Transactional
    public TripPlaceResponse addPlace(String editToken, AddTripPlaceRequest request) {
        Trip trip = requireTrip(editToken);

        TripPlace tripPlace = new TripPlace();
        tripPlace.setTrip(trip);

        if (request.getPlaceId() != null) {
            Place place = placeRepository.findById(request.getPlaceId())
                    .orElseThrow(() -> new EntityNotFoundException("Place not found: " + request.getPlaceId()));
            tripPlace.setPlace(place);
            tripPlace.setDisplayName(place.getName());
            tripPlace.setLat(place.getLat());
            tripPlace.setLng(place.getLng());
            tripPlace.setAddress(place.getAddress());
            tripPlace.setDistrict(place.getDistrict());
        } else {
            if (request.getCustomName() == null || request.getCustomName().isBlank()) {
                throw new IllegalArgumentException("customName은 placeId가 없을 때 필수입니다");
            }
            boolean hasCoords = request.getLat() != null && request.getLng() != null;
            if (!hasCoords && (request.getLat() != null || request.getLng() != null)) {
                throw new IllegalArgumentException("lat/lng는 둘 다 있거나 둘 다 없어야 합니다");
            }
            tripPlace.setDisplayName(request.getCustomName());
            if (hasCoords) {
                tripPlace.setLat(request.getLat());
                tripPlace.setLng(request.getLng());
                tripPlace.setAddress(request.getAddress());
                tripPlace.setDistrict(DistrictLookup.nearest(request.getLat(), request.getLng()));
            }
            // 좌표가 둘 다 없으면 "자유 블록"(주소/핀 없는 미확정 일정) — lat/lng/address/district는 null로 둔다.
        }

        if (request.getKakaoPlaceId() != null || request.getKakaoPlaceUrl() != null) {
            tripPlace.setKakaoRef(new KakaoPlaceRef(request.getKakaoPlaceId(), request.getKakaoPlaceUrl()));
        }

        tripPlace.setCategory(request.getCategory());
        tripPlace.setStayMinutes(
                request.getStayMinutes() != null ? request.getStayMinutes() : request.getCategory().defaultStayMinutes());
        tripPlace.setPriority(request.getPriority());
        tripPlace.setMealPreference(request.getMealPreference() != null
                ? request.getMealPreference()
                : com.example.waya.entity.enums.MealPreference.NONE);
        tripPlace.setMemo(request.getMemo());

        tripPlace = tripPlaceRepository.save(tripPlace);
        return TripPlaceResponse.from(tripPlace);
    }

    @Transactional
    public TripPlaceResponse updatePlace(String editToken, Long tripPlaceId, UpdateTripPlaceRequest request) {
        Trip trip = requireTrip(editToken);
        if (!trip.getVersion().equals(request.getExpectedVersion())) {
            throw new VersionConflictException(trip.getVersion());
        }
        TripPlace tripPlace = tripPlaceRepository.findById(tripPlaceId)
                .filter(tp -> tp.getTrip().getId().equals(trip.getId()))
                .orElseThrow(() -> new EntityNotFoundException("TripPlace not found: " + tripPlaceId));

        if (request.getCategory() != null) {
            tripPlace.setCategory(request.getCategory());
            if (request.getStayMinutes() == null) {
                // Category-dependent default only applies when the caller didn't also
                // specify an explicit stayMinutes in the same request (that wins either way).
                tripPlace.setStayMinutes(request.getCategory().defaultStayMinutes());
            }
        }
        if (request.getStayMinutes() != null) {
            tripPlace.setStayMinutes(request.getStayMinutes());
        }
        if (request.getPriority() != null) {
            tripPlace.setPriority(request.getPriority());
        }
        if (request.getMealPreference() != null) {
            tripPlace.setMealPreference(request.getMealPreference());
        }
        if (request.getMemo() != null) {
            tripPlace.setMemo(request.getMemo());
        }
        if (request.getLat() != null && request.getLng() != null) {
            tripPlace.setLat(request.getLat());
            tripPlace.setLng(request.getLng());
            tripPlace.setDistrict(DistrictLookup.nearest(request.getLat(), request.getLng()));
        }

        tripPlace = tripPlaceRepository.save(tripPlace);
        bumpTripVersion(trip);
        return TripPlaceResponse.from(tripPlace);
    }

    @Transactional
    public void deletePlace(String editToken, Long tripPlaceId) {
        Trip trip = requireTrip(editToken);
        tripPlaceRepository.findById(tripPlaceId)
                .filter(tp -> tp.getTrip().getId().equals(trip.getId()))
                .ifPresent(tp -> {
                    // Stale schedule blocks from a previous draft may still reference this
                    // place; they'd be wiped on the next /draft regenerate anyway, so clear
                    // them now rather than let the FK constraint block the delete.
                    scheduleBlockRepository.deleteByTripPlaceId(tp.getId());
                    tripPlaceRepository.delete(tp);
                });
        bumpTripVersion(trip);
    }

    private Trip requireTrip(String editToken) {
        return tripRepository.findByEditToken(editToken)
                .orElseThrow(() -> new com.example.waya.exception.TripNotFoundException(editToken));
    }

    /** Child mutations alone wouldn't bump Trip.@Version; touch+save Trip explicitly so the lock fires. */
    private void bumpTripVersion(Trip trip) {
        trip.setUpdatedAt(java.time.Instant.now());
        tripRepository.save(trip);
    }
}
