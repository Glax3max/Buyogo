package com.factory.machineevents.service;

import com.factory.machineevents.dto.StatsResponseDto;
import com.factory.machineevents.model.MachineEvent;
import com.factory.machineevents.repository.MachineEventRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Stats for a machine in [start, end): start inclusive, end exclusive.
 * defectCount = -1 is ignored in defect totals.
 */
@Service
public class StatsService {

    private static final double HEALTHY_THRESHOLD = 2.0;

    private final MachineEventRepository repository;

    public StatsService(MachineEventRepository repository) {
        this.repository = repository;
    }

    public StatsResponseDto getStats(String machineId, Instant start, Instant end) {
        List<MachineEvent> events = repository.findByMachineIdAndEventTimeBetween(machineId, start, end);
        long eventsCount = events.size();
        long defectsCount = events.stream()
            .filter(MachineEvent::countsTowardDefects)
            .mapToLong(MachineEvent::getDefectCount)
            .sum();
        double windowSeconds = end.getEpochSecond() - start.getEpochSecond();
        double windowHours = windowSeconds / 3600.0;
        double avgDefectRate = windowHours > 0 ? (double) defectsCount / windowHours : 0.0;
        String status = avgDefectRate < HEALTHY_THRESHOLD ? "Healthy" : "Warning";

        StatsResponseDto dto = new StatsResponseDto();
        dto.setMachineId(machineId);
        dto.setStart(start);
        dto.setEnd(end);
        dto.setEventsCount(eventsCount);
        dto.setDefectsCount(defectsCount);
        dto.setAvgDefectRate(Math.round(avgDefectRate * 100.0) / 100.0);
        dto.setStatus(status);
        return dto;
    }
}
