package com.example.waya.dto.response;

public record TripCreatedResponse(
        Long id,
        String editToken,
        String viewToken,
        String editUrl,
        String viewUrl
) {
}
