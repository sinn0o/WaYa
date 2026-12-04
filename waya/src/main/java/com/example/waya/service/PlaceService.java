package com.example.waya.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.waya.dto.response.PlaceSummaryResponse;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.PlaceStatus;
import com.example.waya.repository.PlaceRepository;

@Service
public class PlaceService {

    private final PlaceRepository placeRepository;

    public PlaceService(PlaceRepository placeRepository) {
        this.placeRepository = placeRepository;
    }

    @Transactional(readOnly = true)
    public Page<PlaceSummaryResponse> search(String q, Category category, int page, int size) {
        String normalizedQ = (q == null || q.isBlank()) ? null : q.trim();
        Page<com.example.waya.entity.Place> results = placeRepository.search(
                normalizedQ, category, PlaceStatus.ACTIVE, PageRequest.of(page, size));
        return results.map(PlaceSummaryResponse::from);
    }
}
