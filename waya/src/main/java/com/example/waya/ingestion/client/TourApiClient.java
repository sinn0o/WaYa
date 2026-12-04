package com.example.waya.ingestion.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.example.waya.config.TourApiProperties;
import tools.jackson.databind.JsonNode;

/**
 * Client for 한국관광공사 TourAPI's areaBasedList2 endpoint. Endpoint/version naming
 * (KorService1 vs KorService2) and exact field semantics should be re-verified against
 * live documentation at implementation/runtime (PRD open item).
 */
@Component
public class TourApiClient {

    private static final Logger log = LoggerFactory.getLogger(TourApiClient.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final int NUM_OF_ROWS = 100;

    private final RestClient restClient;
    private final TourApiProperties properties;

    public TourApiClient(RestClient restClient, TourApiProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    /** Returns the raw "response.body" node for the given content type / page, or null on failure. */
    public JsonNode fetchPage(String contentTypeId, int pageNo) {
        if (!properties.hasKey()) {
            return null;
        }
        // listYN is not a valid KorService2 parameter — including it causes
        // INVALID_REQUEST_PARAMETER_ERROR(listYN) (confirmed against the live API).
        String uri = properties.getBaseUrl() + "/areaBasedList2"
                + "?serviceKey={key}&MobileOS=ETC&MobileApp=waya&_type=json"
                + "&arrange=A&areaCode={area}&contentTypeId={ct}"
                + "&numOfRows={rows}&pageNo={page}";
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                JsonNode root = restClient.get()
                        .uri(uri, properties.getService().getKey(), properties.getAreaCode(),
                                contentTypeId, NUM_OF_ROWS, pageNo)
                        .retrieve()
                        .body(JsonNode.class);
                if (root == null) {
                    return null;
                }
                return root.path("response").path("body");
            } catch (RestClientException ex) {
                log.warn("TourAPI fetch attempt {} failed (contentTypeId={}, page={}): {}",
                        attempt, contentTypeId, pageNo, ex.getMessage());
                if (attempt == MAX_ATTEMPTS) {
                    return null;
                }
                backoff(attempt);
            }
        }
        return null;
    }

    public int numOfRows() {
        return NUM_OF_ROWS;
    }

    private void backoff(int attempt) {
        try {
            Thread.sleep(500L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
