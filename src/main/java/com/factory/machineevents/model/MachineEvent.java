package com.factory.machineevents.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/**
 * Stored machine event. receivedTime is set by the service on ingest.
 */
@Entity
@Table(name = "machine_events", indexes = {
    @Index(name = "idx_event_id", columnList = "eventId", unique = true),
    @Index(name = "idx_machine_time", columnList = "machineId, eventTime"),
    @Index(name = "idx_factory_line_time", columnList = "factoryId, lineId, eventTime")
})
public class MachineEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String eventId;

    @Column(nullable = false)
    private Instant eventTime;

    @Column(nullable = false)
    private Instant receivedTime;

    @Column(nullable = false)
    private String machineId;

    @Column(nullable = false)
    private long durationMs;

    @Column(nullable = false)
    private int defectCount;

    /** Factory id for grouping (e.g. F01). Used by top-defect-lines. */
    private String factoryId;

    /** Line id within factory (e.g. L01). Used by top-defect-lines. */
    private String lineId;

    public MachineEvent() {}

    public MachineEvent(String eventId, Instant eventTime, Instant receivedTime,
                        String machineId, long durationMs, int defectCount,
                        String factoryId, String lineId) {
        this.eventId = eventId;
        this.eventTime = eventTime;
        this.receivedTime = receivedTime;
        this.machineId = machineId;
        this.durationMs = durationMs;
        this.defectCount = defectCount;
        this.factoryId = factoryId;
        this.lineId = lineId;
    }

    /** Payload equality for dedupe: same eventId + same business fields (excluding receivedTime). */
    public boolean samePayloadAs(MachineEvent other) {
        if (other == null) return false;
        return Objects.equals(eventId, other.eventId)
            && Objects.equals(eventTime, other.eventTime)
            && Objects.equals(machineId, other.machineId)
            && durationMs == other.durationMs
            && defectCount == other.defectCount
            && Objects.equals(factoryId, other.factoryId)
            && Objects.equals(lineId, other.lineId);
    }

    /** True if this event contributes to defect totals (defectCount != -1). */
    public boolean countsTowardDefects() {
        return defectCount != -1;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public Instant getEventTime() { return eventTime; }
    public void setEventTime(Instant eventTime) { this.eventTime = eventTime; }
    public Instant getReceivedTime() { return receivedTime; }
    public void setReceivedTime(Instant receivedTime) { this.receivedTime = receivedTime; }
    public String getMachineId() { return machineId; }
    public void setMachineId(String machineId) { this.machineId = machineId; }
    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
    public int getDefectCount() { return defectCount; }
    public void setDefectCount(int defectCount) { this.defectCount = defectCount; }
    public String getFactoryId() { return factoryId; }
    public void setFactoryId(String factoryId) { this.factoryId = factoryId; }
    public String getLineId() { return lineId; }
    public void setLineId(String lineId) { this.lineId = lineId; }
}
