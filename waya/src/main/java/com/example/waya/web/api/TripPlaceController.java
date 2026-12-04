package com.example.waya.web.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.dto.request.AddTripPlaceRequest;
import com.example.waya.dto.request.UpdateTripPlaceRequest;
import com.example.waya.dto.response.TripPlaceResponse;
import com.example.waya.service.TripPlaceService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trips/{editToken}/places")
public class TripPlaceController {

    private final TripPlaceService tripPlaceService;

    public TripPlaceController(TripPlaceService tripPlaceService) {
        this.tripPlaceService = tripPlaceService;
    }

    @PostMapping
    public ResponseEntity<TripPlaceResponse> add(@PathVariable String editToken,
                                                  @Valid @RequestBody AddTripPlaceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tripPlaceService.addPlace(editToken, request));
    }

    @PatchMapping("/{id}")
    public TripPlaceResponse update(@PathVariable String editToken, @PathVariable Long id,
                                     @Valid @RequestBody UpdateTripPlaceRequest request) {
        return tripPlaceService.updatePlace(editToken, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String editToken, @PathVariable Long id) {
        tripPlaceService.deletePlace(editToken, id);
        return ResponseEntity.noContent().build();
    }
}
