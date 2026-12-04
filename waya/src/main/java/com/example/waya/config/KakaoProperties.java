package com.example.waya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "kakao.map")
public class KakaoProperties {

    private String appkey = "";

    public boolean hasKey() {
        return appkey != null && !appkey.isBlank();
    }
}
