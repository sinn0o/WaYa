package com.example.waya.web.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.dto.response.GeocodeResponse;
import com.example.waya.ingestion.client.JusoGeocodingClient;

/** Thin proxy over the Juso geocoder for F3's address-entry flow. */
@RestController
public class GeocodeController {

    private final JusoGeocodingClient jusoGeocodingClient;

    public GeocodeController(JusoGeocodingClient jusoGeocodingClient) {
        this.jusoGeocodingClient = jusoGeocodingClient;
    }

    @GetMapping("/api/geocode")
    public GeocodeResponse geocode(@RequestParam String address) {
        return jusoGeocodingClient.geocodeWithFallback(address)
                .map(m -> GeocodeResponse.of(m.lat(), m.lng(), m.exact(), m.matchedAddress()))
                .orElse(GeocodeResponse.notFound());
    }
}
