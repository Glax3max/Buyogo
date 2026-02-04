package com.factory.machineevents.validation;

import com.factory.machineevents.dto.EventIngestDto;

/**
 * Result of validating a single event for ingest.
 */
public record ValidationResult(boolean valid, String reason, EventIngestDto dto) {

    public static ValidationResult ok(EventIngestDto dto) {
        return new ValidationResult(true, null, dto);
    }

    public static ValidationResult reject(EventIngestDto dto, String reason) {
        return new ValidationResult(false, reason, dto);
    }
}
