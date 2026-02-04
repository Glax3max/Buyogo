package com.factory.machineevents.repository;

import com.factory.machineevents.model.MachineEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MachineEventRepository extends JpaRepository<MachineEvent, Long> {

    Optional<MachineEvent> findByEventId(String eventId);

    /** Events in [start, end) for a machine, ordered by eventTime. */
    @Query("SELECT e FROM MachineEvent e WHERE e.machineId = :machineId " +
           "AND e.eventTime >= :start AND e.eventTime < :end ORDER BY e.eventTime")
    List<MachineEvent> findByMachineIdAndEventTimeBetween(
        @Param("machineId") String machineId,
        @Param("start") Instant start,
        @Param("end") Instant end
    );

    /** For top-defect-lines: events in [from, to) for factory, grouped by lineId. */
    @Query("SELECT e FROM MachineEvent e WHERE e.factoryId = :factoryId " +
           "AND e.eventTime >= :from AND e.eventTime < :to ORDER BY e.lineId, e.eventTime")
    List<MachineEvent> findByFactoryIdAndEventTimeBetween(
        @Param("factoryId") String factoryId,
        @Param("from") Instant from,
        @Param("to") Instant to
    );
}
