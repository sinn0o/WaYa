package com.example.waya.web.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.draft.DraftGenerationService;
import com.example.waya.dto.request.DraftRequest;
import com.example.waya.dto.request.ExtendApplyRequest;
import com.example.waya.dto.response.DraftGenerationResponse;
import com.example.waya.dto.response.ExtendPreviewResponse;
import com.example.waya.service.TripExtensionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trips/{editToken}/draft")
public class DraftController {

    private final DraftGenerationService draftGenerationService;
    private final TripExtensionService tripExtensionService;

    public DraftController(DraftGenerationService draftGenerationService, TripExtensionService tripExtensionService) {
        this.draftGenerationService = draftGenerationService;
        this.tripExtensionService = tripExtensionService;
    }

    /** Existing persisted schedule, if this trip has ever had a draft generated; 204 otherwise. */
    @GetMapping
    public ResponseEntity<DraftGenerationResponse> getExisting(@PathVariable String editToken) {
        DraftGenerationResponse existing = draftGenerationService.getExisting(editToken);
        return existing != null ? ResponseEntity.ok(existing) : ResponseEntity.noContent().build();
    }

    @PostMapping
    public DraftGenerationResponse generate(@PathVariable String editToken,
                                             @RequestBody(required = false) DraftRequest request) {
        boolean forceProceed = request != null && request.isForceProceed();
        java.util.Set<Long> excluded = request != null && request.getExcludedTripPlaceIds() != null
                ? new java.util.HashSet<>(request.getExcludedTripPlaceIds())
                : java.util.Set.of();
        return draftGenerationService.generate(editToken, forceProceed, excluded);
    }

    /** Preview of what filling a newly-added day (trip duration extended) would do. */
    @GetMapping("/extend-preview")
    public ExtendPreviewResponse extendPreview(@PathVariable String editToken) {
        return tripExtensionService.preview(editToken);
    }

    @PostMapping("/extend")
    public DraftGenerationResponse extendApply(@PathVariable String editToken,
                                                @Valid @RequestBody ExtendApplyRequest request) {
        return tripExtensionService.apply(editToken, request);
    }
}
