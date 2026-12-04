package com.example.waya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "tourapi")
public class TourApiProperties {

    private Service service = new Service();
    private String baseUrl;
    private String areaCode = "5";

    public boolean hasKey() {
        return service.key != null && !service.key.isBlank();
    }

    @Getter
    @Setter
    public static class Service {
        private String key = "";
    }
}
