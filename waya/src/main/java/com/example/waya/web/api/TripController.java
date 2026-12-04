package com.example.waya.web.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.dto.request.CreateTripRequest;
import com.example.waya.dto.request.UpdateTripRequest;
import com.example.waya.dto.response.TripCreatedResponse;
import com.example.waya.dto.response.TripDetailResponse;
import com.example.waya.service.TripService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @PostMapping
    public ResponseEntity<TripCreatedResponse> create(@Valid @RequestBody CreateTripRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tripService.createTrip(request));
    }

    @GetMapping("/{token}")
    public TripDetailResponse getByToken(@PathVariable String token) {
        return tripService.getByToken(token);
    }

    @PatchMapping("/{editToken}")
    public TripDetailResponse update(@PathVariable String editToken, @Valid @RequestBody UpdateTripRequest request) {
        return tripService.updateTrip(editToken, request);
    }

    @DeleteMapping("/{editToken}")
    public ResponseEntity<Void> delete(@PathVariable String editToken) {
        tripService.deleteTrip(editToken);
        return ResponseEntity.noContent().build();
    }
}
