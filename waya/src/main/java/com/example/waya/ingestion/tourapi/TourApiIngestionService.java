package com.example.waya.ingestion.tourapi;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.waya.entity.Place;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.PlaceSource;
import com.example.waya.entity.enums.PlaceStatus;
import com.example.waya.ingestion.IngestionResult;
import com.example.waya.ingestion.PlaceIngestionService;
import com.example.waya.ingestion.client.TourApiClient;
import com.example.waya.repository.PlaceRepository;
import tools.jackson.databind.JsonNode;

/**
 * Fetches 관광지/문화시설/쇼핑 data for Gwangju directly from TourAPI (live, with coordinates),
 * superseding the static attractions CSV which has no address/coordinates at all.
 */
@Service
public class TourApiIngestionService implements PlaceIngestionService {

    private static final Logger log = LoggerFactory.getLogger(TourApiIngestionService.class);
    private static final String[] DISTRICTS = {"동구", "서구", "남구", "북구", "광산구"};

    // contentTypeId -> Category, per PRD F2 (관광지/문화시설/쇼핑)
    private static final Map<String, Category> CONTENT_TYPE_TO_CATEGORY = new LinkedHashMap<>();

    static {
        CONTENT_TYPE_TO_CATEGORY.put("12", Category.TOURIST_SPOT);
        CONTENT_TYPE_TO_CATEGORY.put("14", Category.EXHIBITION);
        CONTENT_TYPE_TO_CATEGORY.put("38", Category.SHOPPING);
    }

    private final TourApiClient client;
    private final PlaceRepository placeRepository;

    public TourApiIngestionService(TourApiClient client, PlaceRepository placeRepository) {
        this.client = client;
        this.placeRepository = placeRepository;
    }

    @Override
    public IngestionResult ingest() {
        IngestionResult result = new IngestionResult();
        for (Map.Entry<String, Category> entry : CONTENT_TYPE_TO_CATEGORY.entrySet()) {
            ingestContentType(entry.getKey(), entry.getValue(), result);
        }
        return result;
    }

    private void ingestContentType(String contentTypeId, Category category, IngestionResult result) {
        int pageNo = 1;
        int totalCount = Integer.MAX_VALUE;
        int fetched = 0;
        while (fetched < totalCount) {
            JsonNode body = client.fetchPage(contentTypeId, pageNo);
            if (body == null) {
                result.failed("TourAPI fetch failed for contentTypeId=" + contentTypeId + " page=" + pageNo);
                break;
            }
            totalCount = body.path("totalCount").asInt(0);
            JsonNode items = body.path("items").path("item");
            if (!items.isArray() || items.isEmpty()) {
                break;
            }
            for (JsonNode item : items) {
                ingestItem(item, category, result);
                fetched++;
            }
            pageNo++;
            if (pageNo > 200) { // safety valve against a runaway loop
                break;
            }
        }
    }

    private void ingestItem(JsonNode item, Category category, IngestionResult result) {
        try {
            String sourceId = item.path("contentid").asText(null);
            String name = item.path("title").asText(null);
            double lat = item.path("mapy").asDouble(0);
            double lng = item.path("mapx").asDouble(0);
            String address = item.path("addr1").asText(null);

            if (sourceId == null || name == null || name.isBlank() || lat == 0 || lng == 0) {
                result.skipped();
                return;
            }
            if (placeRepository.existsBySourceAndSourceId(PlaceSource.TOUR_API, sourceId)) {
                result.skipped();
                return;
            }

            Place place = new Place();
            place.setSource(PlaceSource.TOUR_API);
            place.setSourceId(sourceId);
            place.setName(name);
            place.setCategory(category);
            place.setLat(lat);
            place.setLng(lng);
            place.setAddress(address);
            place.setDistrict(matchDistrict(address));
            place.setStatus(PlaceStatus.ACTIVE);
            place.setSourceUpdatedAt(LocalDate.now());
            placeRepository.save(place);
            result.imported();
        } catch (Exception ex) {
            log.warn("Failed to ingest TourAPI item: {}", ex.getMessage());
            result.failed(ex.getMessage());
        }
    }

    private String matchDistrict(String address) {
        if (address == null) {
            return null;
        }
        for (String district : DISTRICTS) {
            if (address.contains(district)) {
                return district;
            }
        }
        return null;
    }
}
