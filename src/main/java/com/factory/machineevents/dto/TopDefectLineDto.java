package com.factory.machineevents.dto;

public class TopDefectLineDto {
    private String lineId;
    private long totalDefects;
    private long eventCount;
    private double defectsPercent;

    public TopDefectLineDto() {}

    public TopDefectLineDto(String lineId, long totalDefects, long eventCount, double defectsPercent) {
        this.lineId = lineId;
        this.totalDefects = totalDefects;
        this.eventCount = eventCount;
        this.defectsPercent = defectsPercent;
    }

    public String getLineId() { return lineId; }
    public void setLineId(String lineId) { this.lineId = lineId; }
    public long getTotalDefects() { return totalDefects; }
    public void setTotalDefects(long totalDefects) { this.totalDefects = totalDefects; }
    public long getEventCount() { return eventCount; }
    public void setEventCount(long eventCount) { this.eventCount = eventCount; }
    public double getDefectsPercent() { return defectsPercent; }
    public void setDefectsPercent(double defectsPercent) { this.defectsPercent = defectsPercent; }
}
