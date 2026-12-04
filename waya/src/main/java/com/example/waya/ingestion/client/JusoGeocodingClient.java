package com.example.waya.ingestion.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.example.waya.config.JusoProperties;
import com.example.waya.geo.CoordinateTransformer;
import com.example.waya.geo.CoordinateTransformer.GeoPoint;
import tools.jackson.databind.JsonNode;

/**
 * Client for the 행정안전부 도로명주소(Juso) API. The basic address-search endpoint
 * (addrLinkApi.do) does NOT return coordinates (confirmed against the live API) — a
 * second call to the separate 좌표제공 endpoint (addrCoordApi.do), keyed by the fields
 * from the first response (admCd/rnMgtSn/udrtYn/buldMnnm/buldSlno), is required. Its
 * entX/entY come back in Korea 2000 / Unified CS (EPSG:5179, UTM-K — confirmed by
 * magnitude against the live API: false easting/northing 1,000,000/2,000,000), converted
 * to WGS84 via {@link CoordinateTransformer}. Rate limiting/retry are hand-rolled (no
 * resilience4j dependency) to avoid a third-party auto-config library of unverified
 * compatibility with this project's very recent Spring Boot version.
 */
@Component
public class JusoGeocodingClient {

    private static final Logger log = LoggerFactory.getLogger(JusoGeocodingClient.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final int MIN_TOKENS_FOR_FALLBACK = 2;

    private final RestClient restClient;
    private final JusoProperties properties;
    private final CoordinateTransformer coordinateTransformer;
    private final long throttleMs;

    public JusoGeocodingClient(RestClient restClient,
                                JusoProperties properties,
                                CoordinateTransformer coordinateTransformer,
                                com.example.waya.config.AppProperties appProperties) {
        this.restClient = restClient;
        this.properties = properties;
        this.coordinateTransformer = coordinateTransformer;
        this.throttleMs = appProperties.getIngestion().getThrottleMs();
    }

    /** Exact-match only — used by bulk CSV ingestion, where a silent near-match would be risky at scale. */
    public Optional<GeoPoint> geocode(String address) {
        return resolveOnce(address).map(Match::point);
    }

    /**
     * Interactive single-address lookup (F3): tries the address as typed, then — if that
     * finds nothing — progressively drops trailing tokens (detail/building-level parts first)
     * and retries, so a near-miss still resolves to a sensible coordinate. The caller can tell
     * an approximate hit from an exact one via {@link GeocodeMatch#exact()}.
     */
    public Optional<GeocodeMatch> geocodeWithFallback(String address) {
        if (address == null || address.isBlank()) {
            return Optional.empty();
        }
        Optional<Match> exact = resolveOnce(address);
        if (exact.isPresent()) {
            Match m = exact.get();
            return Optional.of(new GeocodeMatch(m.point().lat(), m.point().lng(), true, m.matchedAddress()));
        }

        String[] tokens = address.trim().split("\\s+");
        for (int dropFrom = tokens.length - 1; dropFrom >= MIN_TOKENS_FOR_FALLBACK; dropFrom--) {
            String truncated = String.join(" ", List.of(tokens).subList(0, dropFrom));
            Optional<Match> approx = resolveOnce(truncated);
            if (approx.isPresent()) {
                Match m = approx.get();
                return Optional.of(new GeocodeMatch(m.point().lat(), m.point().lng(), false, m.matchedAddress()));
            }
        }
        return Optional.empty();
    }

    private Optional<Match> resolveOnce(String address) {
        if (!properties.hasKey() || address == null || address.isBlank()) {
            return Optional.empty();
        }
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                JsonNode searchResult = callSearch(address);
                JsonNode first = firstJuso(searchResult);
                if (first == null) {
                    return Optional.empty(); // no address match — not worth retrying
                }
                String matchedAddress = first.path("roadAddr").asText(address);

                Optional<GeoPoint> direct = coordinateFrom(first);
                if (direct.isPresent()) {
                    return Optional.of(new Match(direct.get(), matchedAddress));
                }

                JsonNode coordResult = callCoord(first);
                JsonNode coordFirst = firstJuso(coordResult);
                if (coordFirst == null) {
                    return Optional.empty();
                }
                return coordinateFrom(coordFirst).map(p -> new Match(p, matchedAddress));
            } catch (RestClientException ex) {
                log.warn("Juso geocode attempt {} failed for '{}': {}", attempt, address, ex.getMessage());
                if (attempt == MAX_ATTEMPTS) {
                    return Optional.empty();
                }
                backoff(attempt);
            }
        }
        return Optional.empty();
    }

    private JsonNode callSearch(String address) {
        throttle();
        return restClient.get()
                .uri(properties.getBaseUrl()
                                + "?confmKey={key}&currentPage=1&countPerPage=1&keyword={kw}&resultType=json",
                        properties.getKey(), address)
                .retrieve()
                .body(JsonNode.class);
    }

    private JsonNode callCoord(JsonNode searchHit) {
        if (!properties.hasCoordKey()) {
            return null;
        }
        String admCd = searchHit.path("admCd").asText("");
        String rnMgtSn = searchHit.path("rnMgtSn").asText("");
        String udrtYn = searchHit.path("udrtYn").asText("0");
        String buldMnnm = searchHit.path("buldMnnm").asText("0");
        String buldSlno = searchHit.path("buldSlno").asText("0");
        if (admCd.isBlank() || rnMgtSn.isBlank()) {
            return null;
        }
        throttle();
        return restClient.get()
                .uri(properties.getCoordUrl()
                                + "?confmKey={key}&admCd={admCd}&rnMgtSn={rnMgtSn}"
                                + "&udrtYn={udrtYn}&buldMnnm={buldMnnm}&buldSlno={buldSlno}&resultType=json",
                        properties.getCoordKey(), admCd, rnMgtSn, udrtYn, buldMnnm, buldSlno)
                .retrieve()
                .body(JsonNode.class);
    }

    private JsonNode firstJuso(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode jusoArr = root.path("results").path("juso");
        if (!jusoArr.isArray() || jusoArr.isEmpty()) {
            return null;
        }
        return jusoArr.get(0);
    }

    private Optional<GeoPoint> coordinateFrom(JsonNode node) {
        double entX = node.path("entX").asDouble(0);
        double entY = node.path("entY").asDouble(0);
        if (entX == 0 || entY == 0) {
            return Optional.empty();
        }
        return Optional.of(coordinateTransformer.toWgs84(entX, entY, properties.getSourceEpsg()));
    }

    private void throttle() {
        try {
            Thread.sleep(throttleMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void backoff(int attempt) {
        try {
            Thread.sleep(500L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private record Match(GeoPoint point, String matchedAddress) {
    }

    public record GeocodeMatch(double lat, double lng, boolean exact, String matchedAddress) {
    }
}
