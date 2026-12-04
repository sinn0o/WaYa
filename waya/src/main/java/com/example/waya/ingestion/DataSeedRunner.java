package com.example.waya.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.example.waya.ingestion.csv.LicenseDataCsvIngestionService;
import com.example.waya.ingestion.tourapi.TourApiIngestionService;

/**
 * One-time dev-seeding entry point, gated behind app.ingestion.enabled=true.
 * Not a repeating batch — a real recurring 폐업 status refresh is future work.
 */
@Component
@ConditionalOnProperty(name = "app.ingestion.enabled", havingValue = "true")
public class DataSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeedRunner.class);

    private final TourApiIngestionService tourApiIngestionService;
    private final LicenseDataCsvIngestionService licenseDataCsvIngestionService;

    public DataSeedRunner(TourApiIngestionService tourApiIngestionService,
                           LicenseDataCsvIngestionService licenseDataCsvIngestionService) {
        this.tourApiIngestionService = tourApiIngestionService;
        this.licenseDataCsvIngestionService = licenseDataCsvIngestionService;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Starting place data seeding...");

        // A data-seeding hiccup (bad key, flaky external API) must never take the whole
        // server down — each source is isolated so one failing doesn't block the other.
        try {
            IngestionResult tourResult = tourApiIngestionService.ingest();
            log.info("TourAPI ingestion result: {}", tourResult);
        } catch (Exception ex) {
            log.error("TourAPI ingestion failed, continuing without it: {}", ex.getMessage(), ex);
        }

        try {
            IngestionResult licenseResult = licenseDataCsvIngestionService.ingest();
            log.info("License CSV ingestion result: {}", licenseResult);
        } catch (Exception ex) {
            log.error("License CSV ingestion failed, continuing without it: {}", ex.getMessage(), ex);
        }

        log.info("Place data seeding finished.");
    }
}
