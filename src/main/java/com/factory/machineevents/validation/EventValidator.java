package com.factory.machineevents.validation;

import com.factory.machineevents.dto.EventIngestDto;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Validates events for ingest.
 * - durationMs in [0, 6 hours]
 * - eventTime not more than 15 minutes in the future
 */
@Component
public class EventValidator {

    private static final long MAX_DURATION_MS = 6L * 60 * 60 * 1000; // 6 hours
    private static final int MAX_FUTURE_MINUTES = 15;

    public static final String REASON_INVALID_DURATION = "INVALID_DURATION";
    public static final String REASON_FUTURE_EVENT_TIME = "FUTURE_EVENT_TIME";

    public ValidationResult validate(EventIngestDto dto) {
        if (dto == null) {
            return ValidationResult.reject(null, "Event is null");
        }
        if (dto.getDurationMs() == null) {
            return ValidationResult.reject(dto, REASON_INVALID_DURATION);
        }
        long durationMs = dto.getDurationMs();
        if (durationMs < 0 || durationMs > MAX_DURATION_MS) {
            return ValidationResult.reject(dto, REASON_INVALID_DURATION);
        }
        if (dto.getEventTime() == null) {
            return ValidationResult.reject(dto, "eventTime is required");
        }
        Instant now = Instant.now();
        Instant maxEventTime = now.plus(MAX_FUTURE_MINUTES, ChronoUnit.MINUTES);
        if (dto.getEventTime().isAfter(maxEventTime)) {
            return ValidationResult.reject(dto, REASON_FUTURE_EVENT_TIME);
        }
        return ValidationResult.ok(dto);
    }
}
