package com.example.waya.web.page;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.example.waya.config.KakaoProperties;

@ControllerAdvice(annotations = org.springframework.stereotype.Controller.class)
public class GlobalModelAdvice {

    private final KakaoProperties kakaoProperties;

    public GlobalModelAdvice(KakaoProperties kakaoProperties) {
        this.kakaoProperties = kakaoProperties;
    }

    @ModelAttribute("kakaoAppKey")
    public String kakaoAppKey() {
        return kakaoProperties.getAppkey();
    }
}
