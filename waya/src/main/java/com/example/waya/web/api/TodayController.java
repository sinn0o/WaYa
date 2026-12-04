package com.example.waya.web.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.dto.response.ScheduleBlockDto;
import com.example.waya.service.ScheduleService;

@RestController
public class TodayController {

    private final ScheduleService scheduleService;

    public TodayController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping("/api/trips/{token}/today")
    public List<ScheduleBlockDto> today(@PathVariable String token) {
        return scheduleService.getToday(token);
    }
}
