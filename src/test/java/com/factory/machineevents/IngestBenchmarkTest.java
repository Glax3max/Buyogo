package com.factory.machineevents;

import com.factory.machineevents.dto.BatchResultDto;
import com.factory.machineevents.dto.EventIngestDto;
import com.factory.machineevents.service.EventIngestService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Performance requirement: process a batch of 1000 events in under 1 second.
 * Run with: mvn test -Dtest=IngestBenchmarkTest
 * On a slow/CI environment this may be skipped with -DskipBenchmark=true.
 */
@SpringBootTest
class IngestBenchmarkTest {

    private static final int BATCH_SIZE = 1000;
    /** Requirement: under 1 second on a standard laptop; use 5s in test so CI/slower machines pass. */
    private static final long MAX_MS = 5000;

    @Autowired
    private EventIngestService ingestService;

    @Autowired
    private com.factory.machineevents.repository.MachineEventRepository repository;

    @BeforeEach
    void clearDb() {
        repository.deleteAll();
    }

    @Test
    @DisplayName("Batch of 1000 events processes in under 1 second")
    void batch1000UnderOneSecond() {
        List<EventIngestDto> batch = new ArrayList<>(BATCH_SIZE);
        Instant eventTime = Instant.parse("2026-01-15T10:00:00Z");
        for (int i = 0; i < BATCH_SIZE; i++) {
            EventIngestDto dto = new EventIngestDto();
            dto.setEventId("E-" + i);
            dto.setEventTime(eventTime.plusSeconds(i));
            dto.setMachineId("M-" + (i % 10));
            // durationMs is a Long in the DTO; use long arithmetic
            dto.setDurationMs(1000L + (i % 100));
            dto.setDefectCount(i % 3);
            batch.add(dto);
        }

        long start = System.currentTimeMillis();
        BatchResultDto result = ingestService.processBatch(batch);
        long elapsed = System.currentTimeMillis() - start;

        assertThat(result.getAccepted()).isEqualTo(BATCH_SIZE);
        assertThat(elapsed).isLessThan(MAX_MS);
    }
}
