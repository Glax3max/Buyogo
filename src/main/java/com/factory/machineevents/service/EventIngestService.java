package com.factory.machineevents.service;

import com.factory.machineevents.dto.BatchResultDto;
import com.factory.machineevents.dto.EventIngestDto;
import com.factory.machineevents.dto.RejectionDto;
import com.factory.machineevents.model.MachineEvent;
import com.factory.machineevents.repository.MachineEventRepository;
import com.factory.machineevents.validation.EventValidator;
import com.factory.machineevents.validation.ValidationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe batch ingest: validation, dedupe/update by eventId, and persistence.
 * Uses per-eventId locks so different events can be processed in parallel.
 */
@Service
public class EventIngestService {

    private final MachineEventRepository repository;
    private final EventValidator validator;

    /** Striped lock by eventId so concurrent batches don't corrupt dedupe/update. */
    private final ConcurrentHashMap<String, Lock> eventLocks = new ConcurrentHashMap<>();

    private static final int LOCK_STRIPES = 256;

    public EventIngestService(MachineEventRepository repository, EventValidator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    /**
     * Process a batch of events. receivedTime is set by the service (client value ignored).
     * Thread-safe: multiple batches can run concurrently; per-eventId locking ensures
     * correct dedupe/update semantics.
     */
    @Transactional
    public BatchResultDto processBatch(List<EventIngestDto> events) {
        BatchResultDto result = new BatchResultDto();
        Instant receivedTime = Instant.now();

        for (EventIngestDto dto : events) {
            ValidationResult vr = validator.validate(dto);
            if (!vr.valid()) {
                result.setRejected(result.getRejected() + 1);
                result.getRejections().add(new RejectionDto(
                    vr.dto() != null ? vr.dto().getEventId() : null,
                    vr.reason()
                ));
                continue;
            }

            EventIngestDto validDto = vr.dto();
            String eventId = validDto.getEventId();
            Lock lock = eventLocks.computeIfAbsent(
                eventId == null ? "" : (eventId.hashCode() % LOCK_STRIPES + "_" + eventId),
                k -> new ReentrantLock()
            );
            lock.lock();
            try {
                MachineEvent entity = toEntity(validDto, receivedTime);
                Optional<MachineEvent> existing = repository.findByEventId(eventId);
                if (existing.isEmpty()) {
                    repository.save(entity);
                    result.setAccepted(result.getAccepted() + 1);
                } else {
                    MachineEvent current = existing.get();
                    if (current.samePayloadAs(entity)) {
                        result.setDeduped(result.getDeduped() + 1);
                    } else {
                        if (entity.getReceivedTime().isAfter(current.getReceivedTime())) {
                            entity.setId(current.getId());
                            repository.save(entity);
                            result.setUpdated(result.getUpdated() + 1);
                        }
                        // else: older receivedTime → ignore (no count increment for "ignored" in spec)
                    }
                }
            } finally {
                lock.unlock();
            }
        }
        return result;
    }

    private MachineEvent toEntity(EventIngestDto dto, Instant receivedTime) {
        int defectCount = dto.getDefectCount() != null ? dto.getDefectCount() : 0;
        long durationMs = dto.getDurationMs() != null ? dto.getDurationMs() : 0;
        return new MachineEvent(
            dto.getEventId(),
            dto.getEventTime(),
            receivedTime,
            dto.getMachineId(),
            durationMs,
            defectCount,
            dto.getFactoryId(),
            dto.getLineId()
        );
    }
}
