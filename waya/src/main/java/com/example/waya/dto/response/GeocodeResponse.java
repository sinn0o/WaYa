package com.example.waya.dto.response;

public record GeocodeResponse(boolean found, Double lat, Double lng, boolean exact, String matchedAddress) {

    public static GeocodeResponse notFound() {
        return new GeocodeResponse(false, null, null, false, null);
    }

    public static GeocodeResponse of(double lat, double lng, boolean exact, String matchedAddress) {
        return new GeocodeResponse(true, lat, lng, exact, matchedAddress);
    }
}
