package com.factory.machineevents.service;

import com.factory.machineevents.dto.TopDefectLineDto;
import com.factory.machineevents.model.MachineEvent;
import com.factory.machineevents.repository.MachineEventRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Top defect lines for a factory in [from, to).
 * defectCount = -1 is ignored. defectsPercent = defects per 100 events, 2 decimals.
 */
@Service
public class TopDefectLinesService {

    private final MachineEventRepository repository;

    public TopDefectLinesService(MachineEventRepository repository) {
        this.repository = repository;
    }

    public List<TopDefectLineDto> getTopDefectLines(String factoryId, Instant from, Instant to, int limit) {
        List<MachineEvent> events = repository.findByFactoryIdAndEventTimeBetween(factoryId, from, to);
        Map<String, List<MachineEvent>> byLine = events.stream()
            .filter(e -> e.getLineId() != null && !e.getLineId().isBlank())
            .collect(Collectors.groupingBy(MachineEvent::getLineId));

        return byLine.entrySet().stream()
            .map(entry -> {
                String lineId = entry.getKey();
                List<MachineEvent> lineEvents = entry.getValue();
                long eventCount = lineEvents.size();
                long totalDefects = lineEvents.stream()
                    .filter(MachineEvent::countsTowardDefects)
                    .mapToLong(MachineEvent::getDefectCount)
                    .sum();
                double defectsPercent = eventCount > 0
                    ? Math.round((100.0 * totalDefects / eventCount) * 100.0) / 100.0
                    : 0.0;
                return new TopDefectLineDto(lineId, totalDefects, eventCount, defectsPercent);
            })
            .sorted(Comparator.comparingLong(TopDefectLineDto::getTotalDefects).reversed())
            .limit(limit > 0 ? limit : 10)
            .toList();
    }
}
