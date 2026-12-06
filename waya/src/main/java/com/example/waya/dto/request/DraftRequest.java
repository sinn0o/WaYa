package com.example.waya.dto.request;

import java.util.List;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DraftRequest {

    private boolean forceProceed = false;

    /** 용량 초과 추천 화면에서 "선택한 장소만 데려가고 진행하기"를 고를 때 보내는 장소 id들 —
     *  TripPlace 자체를 지우지 않고, 이번 생성 한 번에서만 클러스터링/배정 대상에서 뺀다("담은
     *  장소" 목록에는 그대로 남는다). */
    private List<Long> excludedTripPlaceIds = List.of();
}
