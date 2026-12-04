package com.example.waya.entity.vo;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The only Kakao-derived data ever persisted (PRD section 8 data policy):
 * an id + link-back URL, never Kakao's name/address/coordinates/category.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class KakaoPlaceRef {

    private String kakaoPlaceId;
    private String kakaoPlaceUrl;
}
