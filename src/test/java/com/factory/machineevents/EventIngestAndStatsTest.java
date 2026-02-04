package com.factory.machineevents;

import com.factory.machineevents.dto.BatchResultDto;
import com.factory.machineevents.dto.EventIngestDto;
import com.factory.machineevents.model.MachineEvent;
import com.factory.machineevents.repository.MachineEventRepository;
import com.factory.machineevents.service.EventIngestService;
import com.factory.machineevents.service.StatsService;
import com.factory.machineevents.service.TopDefectLinesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EventIngestAndStatsTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EventIngestService ingestService;

    @Autowired
    private StatsService statsService;

    @Autowired
    private MachineEventRepository repository;

    @Autowired
    private TopDefectLinesService topDefectLinesService;

    private static final String MACHINE_ID = "M-001";
    private static final Instant PAST = Instant.parse("2026-01-15T10:00:00Z");

    @BeforeEach
    void clearDb() {
        repository.deleteAll();
    }

    private static EventIngestDto event(String eventId, Instant eventTime, String machineId, long durationMs, int defectCount) {
        return event(eventId, eventTime, machineId, durationMs, defectCount, null, null);
    }

    private static EventIngestDto event(String eventId, Instant eventTime, String machineId, long durationMs, int defectCount,
                                       String factoryId, String lineId) {
        EventIngestDto dto = new EventIngestDto();
        dto.setEventId(eventId);
        dto.setEventTime(eventTime);
        dto.setMachineId(machineId);
        dto.setDurationMs(durationMs);
        dto.setDefectCount(defectCount);
        dto.setFactoryId(factoryId);
        dto.setLineId(lineId);
        return dto;
    }

    // --- 1. Identical duplicate eventId → deduped
    @Test
    @DisplayName("1. Identical duplicate eventId is deduped")
    void identicalDuplicateIsDeduped() throws Exception {
        EventIngestDto e = event("E-1", PAST, MACHINE_ID, 1000, 0);
        List<EventIngestDto> first = List.of(e);
        List<EventIngestDto> second = List.of(e);

        BatchResultDto r1 = ingestService.processBatch(first);
        assertThat(r1.getAccepted()).isEqualTo(1);
        assertThat(r1.getDeduped()).isEqualTo(0);

        BatchResultDto r2 = ingestService.processBatch(second);
        assertThat(r2.getAccepted()).isEqualTo(0);
        assertThat(r2.getDeduped()).isEqualTo(1);
    }

    // --- 2. Different payload + newer receivedTime → update happens
    @Test
    @DisplayName("2. Different payload with newer receivedTime causes update")
    void differentPayloadNewerReceivedTimeUpdates() throws Exception {
        EventIngestDto e1 = event("E-1", PAST, MACHINE_ID, 1000L, 0);
        ingestService.processBatch(List.of(e1));
        // Ensure second batch gets a strictly newer receivedTime (same millisecond would skip update)
        Thread.sleep(5);

        EventIngestDto e2 = event("E-1", PAST, MACHINE_ID, 2000L, 2);
        BatchResultDto r2 = ingestService.processBatch(List.of(e2));
        assertThat(r2.getUpdated()).isEqualTo(1);

        var stats = statsService.getStats(MACHINE_ID, PAST.minusSeconds(1), PAST.plusSeconds(1));
        assertThat(stats.getEventsCount()).isEqualTo(1);
        assertThat(stats.getDefectsCount()).isEqualTo(2);
    }

    // --- 3. Different payload + older receivedTime → ignored
    @Test
    @DisplayName("3. Different payload with older receivedTime is ignored")
    void differentPayloadOlderReceivedTimeIgnored() {
        MachineEvent existing = new MachineEvent(
            "E-1", PAST, Instant.now().plus(1, ChronoUnit.HOURS),
            MACHINE_ID, 1000, 0, null, null
        );
        repository.save(existing);

        EventIngestDto incoming = event("E-1", PAST, MACHINE_ID, 2000, 5);
        BatchResultDto r = ingestService.processBatch(List.of(incoming));
        assertThat(r.getUpdated()).isEqualTo(0);
        assertThat(r.getAccepted()).isEqualTo(0);
        assertThat(r.getDeduped()).isEqualTo(0);

        MachineEvent still = repository.findByEventId("E-1").orElseThrow();
        assertThat(still.getDurationMs()).isEqualTo(1000);
        assertThat(still.getDefectCount()).isEqualTo(0);
    }

    // --- 4. Invalid duration rejected
    @Test
    @DisplayName("4. Invalid duration is rejected")
    void invalidDurationRejected() throws Exception {
        EventIngestDto negative = event("E-1", PAST, MACHINE_ID, -1, 0);
        BatchResultDto r1 = ingestService.processBatch(List.of(negative));
        assertThat(r1.getRejected()).isEqualTo(1);
        assertThat(r1.getRejections().get(0).getReason()).isEqualTo("INVALID_DURATION");

        long sixHoursPlusOne = 6L * 3600 * 1000 + 1;
        EventIngestDto tooLong = event("E-2", PAST, MACHINE_ID, sixHoursPlusOne, 0);
        BatchResultDto r2 = ingestService.processBatch(List.of(tooLong));
        assertThat(r2.getRejected()).isEqualTo(1);
        assertThat(r2.getRejections().get(0).getReason()).isEqualTo("INVALID_DURATION");
    }

    // --- 5. Future eventTime rejected
    @Test
    @DisplayName("5. Future eventTime is rejected")
    void futureEventTimeRejected() {
        Instant future = Instant.now().plus(20, ChronoUnit.MINUTES);
        EventIngestDto e = event("E-1", future, MACHINE_ID, 1000, 0);
        BatchResultDto r = ingestService.processBatch(List.of(e));
        assertThat(r.getRejected()).isEqualTo(1);
        assertThat(r.getRejections().get(0).getReason()).isEqualTo("FUTURE_EVENT_TIME");
    }

    // --- 6. DefectCount = -1 ignored in defect totals
    @Test
    @DisplayName("6. defectCount -1 is ignored in defect totals")
    void defectCountMinusOneIgnoredInTotals() throws Exception {
        EventIngestDto unknown = event("E-1", PAST, MACHINE_ID, 1000, -1);
        EventIngestDto withDefects = event("E-2", PAST, MACHINE_ID, 1000, 3);
        ingestService.processBatch(List.of(unknown, withDefects));

        Instant start = PAST.minusSeconds(1);
        Instant end = PAST.plusSeconds(1);
        var stats = statsService.getStats(MACHINE_ID, start, end);
        assertThat(stats.getEventsCount()).isEqualTo(2);
        assertThat(stats.getDefectsCount()).isEqualTo(3);
        assertThat(stats.getAvgDefectRate()).isGreaterThanOrEqualTo(0);
    }

    // --- 7. start/end boundary correctness (inclusive/exclusive)
    @Test
    @DisplayName("7. start inclusive, end exclusive for stats window")
    void startInclusiveEndExclusive() {
        Instant t1 = Instant.parse("2026-01-15T00:00:00Z");
        Instant t2 = Instant.parse("2026-01-15T01:00:00Z");
        Instant t3 = Instant.parse("2026-01-15T02:00:00Z");
        ingestService.processBatch(List.of(
            event("E-1", t1, MACHINE_ID, 1000, 0),
            event("E-2", t2, MACHINE_ID, 1000, 0),
            event("E-3", t3, MACHINE_ID, 1000, 0)
        ));

        // [t1, t2) = start inclusive, end exclusive → only event at t1
        var statsStartInclusive = statsService.getStats(MACHINE_ID, t1, t2);
        assertThat(statsStartInclusive.getEventsCount()).isEqualTo(1);

        // [t2, t3) → only event at t2
        var statsEndExclusive = statsService.getStats(MACHINE_ID, t2, t3);
        assertThat(statsEndExclusive.getEventsCount()).isEqualTo(1);

        // [t1, t3) → t1 and t2 (end exclusive so t3 not included)
        var statsRange = statsService.getStats(MACHINE_ID, t1, t3);
        assertThat(statsRange.getEventsCount()).isEqualTo(2);
    }

    // --- 8. Thread-safety: concurrent ingestion
    @Test
    @DisplayName("8. Concurrent ingestion does not corrupt counts")
    void concurrentIngestionThreadSafe() throws InterruptedException {
        int numThreads = 10;
        int eventsPerThread = 50;
        ExecutorService executor = Executors.newFixedThreadPool(numThreads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger acceptedTotal = new AtomicInteger(0);
        AtomicInteger dedupedTotal = new AtomicInteger(0);

        for (int t = 0; t < numThreads; t++) {
            final int threadId = t;
            executor.submit(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                List<EventIngestDto> batch = new ArrayList<>();
                for (int i = 0; i < eventsPerThread; i++) {
                    String eventId = "E-" + threadId + "-" + i;
                    batch.add(event(eventId, PAST.plusSeconds(threadId), "M-" + (i % 3), 1000 + i, i % 2));
                }
                BatchResultDto r = ingestService.processBatch(batch);
                acceptedTotal.addAndGet(r.getAccepted());
                dedupedTotal.addAndGet(r.getDeduped());
            });
        }
        start.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        int totalProcessed = numThreads * eventsPerThread;
        assertThat(acceptedTotal.get() + dedupedTotal.get()).isEqualTo(totalProcessed);
        assertThat(acceptedTotal.get()).isEqualTo(totalProcessed);
        assertThat(dedupedTotal.get()).isEqualTo(0);

        long countInDb = repository.count();
        assertThat(countInDb).isEqualTo(totalProcessed);
    }

    @Test
    @DisplayName("GET /stats returns correct shape and status")
    void getStatsEndpoint() throws Exception {
        ingestService.processBatch(List.of(
            event("E-1", PAST, MACHINE_ID, 1000, 1),
            event("E-2", PAST.plusSeconds(1), MACHINE_ID, 1000, 0)
        ));
        Instant start = PAST.minusSeconds(1);
        Instant end = PAST.plusSeconds(5);

        MvcResult result = mvc.perform(get("/stats")
                .param("machineId", MACHINE_ID)
                .param("start", start.toString())
                .param("end", end.toString()))
            .andExpect(status().isOk())
            .andReturn();
        String json = result.getResponse().getContentAsString();
        assertThat(json).contains("\"machineId\":\"M-001\"");
        assertThat(json).contains("\"eventsCount\":2");
        assertThat(json).contains("\"defectsCount\":1");
        assertThat(json).contains("\"status\":");
    }

    @Test
    @DisplayName("POST /events/batch returns accepted/deduped/updated/rejected")
    void postBatchEndpoint() throws Exception {
        String body = "[{\"eventId\":\"E-1\",\"eventTime\":\"2026-01-15T10:00:00Z\",\"machineId\":\"M-001\",\"durationMs\":1000,\"defectCount\":0}]";
        mvc.perform(post("/events/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk());
        MvcResult r2 = mvc.perform(post("/events/batch").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andReturn();
        String json = r2.getResponse().getContentAsString();
        assertThat(json).contains("\"deduped\":1");
    }

    @Test
    @DisplayName("GET /stats/top-defect-lines returns lines by defect count")
    void getTopDefectLinesEndpoint() throws Exception {
        String factoryId = "F01";
        Instant from = Instant.parse("2026-01-15T00:00:00Z");
        Instant to = Instant.parse("2026-01-15T12:00:00Z");
        ingestService.processBatch(List.of(
            event("E-1", from.plusSeconds(1), "M-1", 1000, 2, factoryId, "L01"),
            event("E-2", from.plusSeconds(2), "M-1", 1000, 1, factoryId, "L01"),
            event("E-3", from.plusSeconds(3), "M-2", 1000, 5, factoryId, "L02")
        ));
        var top = topDefectLinesService.getTopDefectLines(factoryId, from, to, 10);
        assertThat(top).hasSize(2);
        assertThat(top.get(0).getLineId()).isEqualTo("L02");
        assertThat(top.get(0).getTotalDefects()).isEqualTo(5);
        assertThat(top.get(1).getLineId()).isEqualTo("L01");
        assertThat(top.get(1).getTotalDefects()).isEqualTo(3);
    }
}
