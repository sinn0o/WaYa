package com.example.waya.ingestion.csv;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.Optional;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import com.example.waya.config.AppProperties;
import com.example.waya.entity.Place;
import com.example.waya.entity.enums.Category;
import com.example.waya.entity.enums.PlaceSource;
import com.example.waya.entity.enums.PlaceStatus;
import com.example.waya.geo.CoordinateTransformer.GeoPoint;
import com.example.waya.ingestion.IngestionResult;
import com.example.waya.ingestion.PlaceIngestionService;
import com.example.waya.ingestion.client.JusoGeocodingClient;
import com.example.waya.repository.PlaceRepository;

/**
 * Ingests the 6 restaurant CSVs (CP949-encoded, differing column names per file).
 * None have coordinates, so every row is geocoded via {@link JusoGeocodingClient}.
 * None have a 폐업(closed) status column either — every row is imported as ACTIVE
 * (PRD's "exclude closed businesses" criterion is unmet by this source data; documented
 * as a known gap, not silently worked around).
 */
@Service
public class LicenseDataCsvIngestionService implements PlaceIngestionService {

    private static final Logger log = LoggerFactory.getLogger(LicenseDataCsvIngestionService.class);
    private static final Charset CP949 = Charset.forName("CP949");

    private final PlaceRepository placeRepository;
    private final JusoGeocodingClient jusoGeocodingClient;
    private final int maxRowsPerFile;

    public LicenseDataCsvIngestionService(PlaceRepository placeRepository,
                                           JusoGeocodingClient jusoGeocodingClient,
                                           AppProperties appProperties) {
        this.placeRepository = placeRepository;
        this.jusoGeocodingClient = jusoGeocodingClient;
        this.maxRowsPerFile = appProperties.getIngestion().getMaxRowsPerFile();
    }

    @Override
    public IngestionResult ingest() {
        IngestionResult total = new IngestionResult();
        for (LicenseCsvMapping mapping : LicenseCsvMapping.ALL) {
            total.merge(ingestFile(mapping));
        }
        return total;
    }

    private IngestionResult ingestFile(LicenseCsvMapping mapping) {
        IngestionResult result = new IngestionResult();
        ClassPathResource resource = new ClassPathResource(mapping.classpathResource());
        if (!resource.exists()) {
            result.failed("Missing CSV resource: " + mapping.classpathResource());
            return result;
        }

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .setIgnoreEmptyLines(true)
                .build();

        try (Reader reader = new InputStreamReader(resource.getInputStream(), CP949);
             CSVParser parser = format.parse(reader)) {

            int rowCount = 0;
            for (CSVRecord record : parser) {
                if (rowCount >= maxRowsPerFile) {
                    break;
                }
                rowCount++;
                ingestRow(record, mapping, result);
            }
        } catch (Exception ex) {
            log.error("Failed to read CSV {}: {}", mapping.classpathResource(), ex.getMessage());
            result.failed("CSV read error for " + mapping.classpathResource() + ": " + ex.getMessage());
        }
        return result;
    }

    private void ingestRow(CSVRecord record, LicenseCsvMapping mapping, IngestionResult result) {
        String name = safeGet(record, mapping.nameColumn());
        String roadAddress = safeGet(record, mapping.roadAddressColumn());
        String lotAddress = mapping.lotAddressColumn() != null ? safeGet(record, mapping.lotAddressColumn()) : null;
        String address = (roadAddress != null && !roadAddress.isBlank()) ? roadAddress : lotAddress;

        if (name == null || name.isBlank() || isLikelyCorruptName(name) || address == null || address.isBlank()) {
            result.skipped();
            return;
        }

        String sourceId = sha256(mapping.district() + "|" + name + "|" + address);
        if (placeRepository.existsBySourceAndSourceId(PlaceSource.LICENSE, sourceId)) {
            result.skipped();
            return;
        }

        Optional<GeoPoint> geo = jusoGeocodingClient.geocode(address);
        if (geo.isEmpty()) {
            result.skipped();
            return;
        }

        Place place = new Place();
        place.setSource(PlaceSource.LICENSE);
        place.setSourceId(sourceId);
        place.setName(name);
        place.setCategory(Category.RESTAURANT);
        place.setLat(geo.get().lat());
        place.setLng(geo.get().lng());
        place.setAddress(address);
        place.setDistrict(mapping.district());
        place.setStatus(PlaceStatus.ACTIVE);
        place.setSourceUpdatedAt(LocalDate.now());
        placeRepository.save(place);
        result.imported();
    }

    /** 북구 파일에서 업소명에 연도 같은 숫자 값이 들어있는 오염 행이 관찰됨 — 방어적으로 skip. */
    private boolean isLikelyCorruptName(String name) {
        return name.matches("\\d+");
    }

    private String safeGet(CSVRecord record, String column) {
        if (column == null || !record.isSet(column)) {
            return null;
        }
        String value = record.get(column);
        return value == null ? null : value.trim();
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(Charset.forName("UTF-8")));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
