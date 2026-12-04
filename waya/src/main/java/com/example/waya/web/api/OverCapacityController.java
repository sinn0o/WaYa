package com.example.waya.web.api;

import java.util.List;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.waya.draft.model.OverCapacitySuggestion;
import com.example.waya.dto.request.OverCapacityApplyRequest;
import com.example.waya.dto.response.ScheduleBlockDto;
import com.example.waya.service.ScheduleService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/trips/{editToken}/days/{dayIndex}/overcapacity-suggestions")
public class OverCapacityController {

    private final ScheduleService scheduleService;

    public OverCapacityController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    public List<OverCapacitySuggestion> suggestions(@PathVariable String editToken, @PathVariable int dayIndex) {
        return scheduleService.getOverCapacitySuggestions(editToken, dayIndex);
    }

    @PostMapping("/apply")
    public List<ScheduleBlockDto> apply(@PathVariable String editToken, @PathVariable int dayIndex,
                                         @Valid @RequestBody OverCapacityApplyRequest request) {
        return scheduleService.applyOverCapacity(editToken, dayIndex, request);
    }
}
