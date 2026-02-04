package com.factory.machineevents.controller;

import com.factory.machineevents.dto.StatsResponseDto;
import com.factory.machineevents.dto.TopDefectLineDto;
import com.factory.machineevents.service.StatsService;
import com.factory.machineevents.service.TopDefectLinesService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/stats")
public class StatsController {

    private final StatsService statsService;
    private final TopDefectLinesService topDefectLinesService;

    public StatsController(StatsService statsService, TopDefectLinesService topDefectLinesService) {
        this.statsService = statsService;
        this.topDefectLinesService = topDefectLinesService;
    }

    /**
     * GET /stats?machineId=M-001&start=...&end=...
     * start inclusive, end exclusive.
     */
    @GetMapping
    public ResponseEntity<StatsResponseDto> getStats(
        @RequestParam String machineId,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        StatsResponseDto result = statsService.getStats(machineId, start, end);
        return ResponseEntity.ok(result);
    }

    /**
     * GET /stats/top-defect-lines?factoryId=F01&from=...&to=...&limit=10
     */
    @GetMapping("/top-defect-lines")
    public ResponseEntity<List<TopDefectLineDto>> getTopDefectLines(
        @RequestParam String factoryId,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
        @RequestParam(defaultValue = "10") int limit
    ) {
        List<TopDefectLineDto> result = topDefectLinesService.getTopDefectLines(factoryId, from, to, limit);
        return ResponseEntity.ok(result);
    }
}
