# Machine Events Backend

Backend for a factory machine event system: ingest events from machines, store them, and answer stats and top-defect-lines queries. Built with **Java 17** and **Spring Boot 3**.

---

## 1. Architecture

- **REST API**: Three endpoints — batch ingest (`POST /events/batch`), machine stats (`GET /stats`), and top defect lines (`GET /stats/top-defect-lines`).
- **Layers**: Controllers → Services → Repository (JPA). Validation and DTOs sit between controller and service.
- **Storage**: H2 database (file-based by default so data persists locally). JPA entities map to a single `machine_events` table with indexes on `eventId`, `(machineId, eventTime)`, and `(factoryId, lineId, eventTime)` for fast lookups and range queries.
- **Concurrency**: Batch ingest is thread-safe via per-`eventId` locking (see below). Stats and top-defect-lines are read-only and use the repository’s query methods.

---

## 2. Dedupe / update logic

- **Key**: Each event is identified by `eventId`. We compare “payload” (all business fields except `receivedTime`): `eventTime`, `machineId`, `durationMs`, `defectCount`, `factoryId`, `lineId`. `receivedTime` is always set by the service and ignored from the client.
- **Identical payload**: If an event with the same `eventId` already exists and the new payload is identical → **dedupe** (no write, count as “deduped”).
- **Different payload**: Treated as an **update**. We only apply it if the **new** event’s `receivedTime` (the one we assign when we process the batch) is **after** the stored event’s `receivedTime`. So “newer receivedTime wins.” If the incoming event would get an older `receivedTime` (e.g. delayed or out-of-order batch), we **ignore** it (no write, no extra counter in the response).
- **Implementation**: For each valid event we resolve a lock by `eventId`, then inside the lock we load existing by `eventId`, compare with `samePayloadAs()`, and either insert, skip (dedupe), or overwrite (update) using the entity’s id so we don’t create duplicates.

---

## 3. Thread-safety

- **Problem**: Multiple sensors (or clients) can push batches at the same time. We must not corrupt counts or apply updates in the wrong order.
- **Approach**: **Per-`eventId` locks** held only for the duration of “find by eventId + decide + save” for that event. Different `eventId`s can be processed in parallel; only the same `eventId` is serialized. Locks are stored in a `ConcurrentHashMap<String, Lock>` keyed by a composite of eventId (with a simple stripe to avoid unbounded growth). The rest of the batch processing (validation, building entities) is lock-free.
- **Transaction**: The whole batch runs in a single `@Transactional` so the repository sees a consistent view and all-or-nothing commit for the batch. The lock only orders concurrent updates for the same `eventId`; the DB transaction ensures durability and consistency.

---

## 4. Data model

**Table: `machine_events`**

| Column        | Type        | Notes                          |
|---------------|-------------|--------------------------------|
| id            | BIGINT (PK) | Auto-generated                 |
| eventId       | VARCHAR     | Unique, indexed                |
| eventTime     | TIMESTAMP   | Used for query windows         |
| receivedTime  | TIMESTAMP   | Set by service on ingest       |
| machineId     | VARCHAR     | Required                       |
| durationMs    | BIGINT      | 0 ≤ value ≤ 6 hours            |
| defectCount   | INT         | -1 = “unknown” (excluded from defect stats) |
| factoryId     | VARCHAR     | Optional, for top-defect-lines |
| lineId        | VARCHAR     | Optional, for top-defect-lines |

Indexes: `eventId` (unique), `(machineId, eventTime)`, `(factoryId, lineId, eventTime)`.

---

## 5. Performance strategy (1000 events &lt; 1 s)

- **Validation**: In-memory checks only (duration range, eventTime not too far in future).
- **Lock scope**: Lock per event and only around the read-modify-write for that `eventId`, so different events in the batch don’t block each other.
- **DB**: Single row read by `eventId` and single insert/update per event; indexes avoid full scans. Batch runs in one transaction to reduce commit overhead.
- **No N+1**: We don’t load relations; we only load one existing row per event when needed.
- **H2**: File-based H2 is fast for local runs; for higher throughput you’d switch to a production DB and consider batching inserts/updates (e.g. bulk upsert) if the spec allowed.

---

## 6. Edge cases and assumptions

- **receivedTime**: Always set by the service; any value in the request body is ignored.
- **defectCount = -1**: Stored as-is but excluded from defect aggregates (eventsCount still includes the event).
- **Query window**: `start` is **inclusive**, `end` is **exclusive** for both `/stats` and `/stats/top-defect-lines`.
- **Top defect lines**: Only events with non-blank `factoryId` and `lineId` are grouped. If no such events exist for the factory/window, the list is empty.
- **Validation**: Reject if `durationMs` &lt; 0 or &gt; 6 hours; reject if `eventTime` is more than 15 minutes in the future (using server time at request time).
- **Empty batch**: Accepted; response counts are zero.
- **Update “ignored”**: When payload differs but new `receivedTime` is not after the stored one, we don’t update and don’t add a separate “ignored” count in the response (only accepted/deduped/updated/rejected).

---

## 7. Setup and run

**Prerequisites:** Java 17+, Maven 3.6+.

```bash
# Clone or open the project
cd <project-dir>

# Run tests
mvn test

# Start the app (H2 file DB will be created under ./data if needed)
mvn spring-boot:run
```

Server runs at `http://localhost:8080`.

**Examples:**

```bash
# Ingest a batch
curl -X POST http://localhost:8080/events/batch \
  -H "Content-Type: application/json" \
  -d '[{"eventId":"E-1","eventTime":"2026-01-15T10:00:00Z","machineId":"M-001","durationMs":1000,"defectCount":0}]'

# Stats for a machine and window (start inclusive, end exclusive)
curl "http://localhost:8080/stats?machineId=M-001&start=2026-01-15T00:00:00Z&end=2026-01-15T23:59:59Z"

# Top defect lines for a factory
curl "http://localhost:8080/stats/top-defect-lines?factoryId=F01&from=2026-01-15T00:00:00Z&to=2026-01-15T23:59:59Z&limit=10"
```

H2 console (optional): `http://localhost:8080/h2-console` — JDBC URL `jdbc:h2:file:./data/machine_events`, user `sa`, password empty.

---

## 8. With more time I would…

- Add **bulk upsert** (e.g. native or JDBC batch) to reduce round-trips for very large batches.
- **Configurable** thresholds (max duration, future window, healthy defect rate) via `application.properties`.
- **Structured logging** (e.g. correlation id per request) and metrics (latency, batch sizes, rejection reasons).
- **API docs**: OpenAPI/Swagger for the three endpoints.
- **Pagination** for top-defect-lines if the result set can be large.
- **Integration tests** against a real H2 file DB and a small benchmark script (e.g. curl loop or JMeter) to record 1000-event timings in BENCHMARK.md.
