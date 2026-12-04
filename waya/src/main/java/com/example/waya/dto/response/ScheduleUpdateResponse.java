package com.example.waya.dto.response;

import java.util.List;

public record ScheduleUpdateResponse(Long version, List<ScheduleBlockDto> blocks) {
}
