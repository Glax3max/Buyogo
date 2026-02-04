package com.factory.machineevents.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/**
 * Incoming event from client. receivedTime is ignored and set by the service.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class EventIngestDto {

    @NotBlank(message = "eventId is required")
    private String eventId;

    @NotNull(message = "eventTime is required")
    private Instant eventTime;

    /** Ignored on ingest; service sets this. */
    private Instant receivedTime;

    @NotBlank(message = "machineId is required")
    private String machineId;

    @NotNull(message = "durationMs is required")
    private Long durationMs;

    @NotNull(message = "defectCount is required")
    private Integer defectCount;

    /** Optional: for top-defect-lines (e.g. F01). */
    private String factoryId;

    /** Optional: for top-defect-lines (e.g. L01). */
    private String lineId;

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public Instant getEventTime() { return eventTime; }
    public void setEventTime(Instant eventTime) { this.eventTime = eventTime; }
    public Instant getReceivedTime() { return receivedTime; }
    public void setReceivedTime(Instant receivedTime) { this.receivedTime = receivedTime; }
    public String getMachineId() { return machineId; }
    public void setMachineId(String machineId) { this.machineId = machineId; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public Integer getDefectCount() { return defectCount; }
    public void setDefectCount(Integer defectCount) { this.defectCount = defectCount; }
    public String getFactoryId() { return factoryId; }
    public void setFactoryId(String factoryId) { this.factoryId = factoryId; }
    public String getLineId() { return lineId; }
    public void setLineId(String lineId) { this.lineId = lineId; }
}
