package com.factory.machineevents.controller;

import com.factory.machineevents.dto.BatchResultDto;
import com.factory.machineevents.dto.EventIngestDto;
import com.factory.machineevents.service.EventIngestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/events")
public class EventsController {

    private final EventIngestService ingestService;

    public EventsController(EventIngestService ingestService) {
        this.ingestService = ingestService;
    }

    @PostMapping("/batch")
    public ResponseEntity<BatchResultDto> ingestBatch(@RequestBody @Valid List<EventIngestDto> events) {
        BatchResultDto result = ingestService.processBatch(events);
        return ResponseEntity.ok(result);
    }
}
