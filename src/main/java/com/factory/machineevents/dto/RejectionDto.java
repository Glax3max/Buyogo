package com.factory.machineevents.dto;

public class RejectionDto {
    private String eventId;
    private String reason;

    public RejectionDto() {}

    public RejectionDto(String eventId, String reason) {
        this.eventId = eventId;
        this.reason = reason;
    }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
