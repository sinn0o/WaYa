package com.example.waya.web.api;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.dto.request.ConfirmRequest;
import com.example.waya.dto.request.ScheduleFixRequest;
import com.example.waya.dto.request.UpdateScheduleRequest;
import com.example.waya.dto.response.DraftGenerationResponse;
import com.example.waya.dto.response.ScheduleUpdateResponse;
import com.example.waya.service.ScheduleService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trips/{editToken}")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @PutMapping("/schedule")
    public ScheduleUpdateResponse updateSchedule(@PathVariable String editToken,
                                                  @Valid @RequestBody UpdateScheduleRequest request) {
        return scheduleService.updateSchedule(editToken, request);
    }

    @PostMapping("/schedule/fix")
    public ScheduleUpdateResponse applyFix(@PathVariable String editToken,
                                            @Valid @RequestBody ScheduleFixRequest request) {
        return scheduleService.applyFix(editToken, request);
    }

    @PostMapping("/confirm")
    public DraftGenerationResponse confirm(@PathVariable String editToken, @Valid @RequestBody ConfirmRequest request) {
        return scheduleService.setConfirmed(editToken, request.getExpectedVersion(), true);
    }

    @PostMapping("/unconfirm")
    public DraftGenerationResponse unconfirm(@PathVariable String editToken, @Valid @RequestBody ConfirmRequest request) {
        return scheduleService.setConfirmed(editToken, request.getExpectedVersion(), false);
    }
}
