package com.example.waya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Ingestion ingestion = new Ingestion();

    @Getter
    @Setter
    public static class Ingestion {
        private boolean enabled = false;
        private int maxRowsPerFile = 200;
        private long throttleMs = 200;
    }
}
