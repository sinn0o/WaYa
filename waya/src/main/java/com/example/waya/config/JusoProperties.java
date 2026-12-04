package com.example.waya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "juso.api")
public class JusoProperties {

    /** Approval key for the 도로명주소 검색 API (addrLinkApi.do) — Juso issues a SEPARATE key per API type. */
    private String key = "";
    /** Approval key for the 좌표제공 API (addrCoordApi.do) — distinct from `key` above. */
    private String coordKey = "";
    private String baseUrl;
    private String coordUrl;
    /** EPSG code of the entX/entY coordinates Juso returns — verify against a live response. */
    private String sourceEpsg = "EPSG:5179";

    public boolean hasKey() {
        return key != null && !key.isBlank();
    }

    public boolean hasCoordKey() {
        return coordKey != null && !coordKey.isBlank();
    }
}
