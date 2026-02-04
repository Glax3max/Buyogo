# Ingest benchmark: 1000 events in under 1 second

## Environment

- **Machine**: Standard laptop (example: 4–8 core CPU, 8–16 GB RAM). *Replace with your actual CPU/RAM if you run this.*
- **Runtime**: Java 17, Spring Boot 3.2, H2 file database.
- **Goal**: Process one batch of **1000 events** in **under 1 second**.

---

## How to run the benchmark

1. **Start the application** (so the server and DB are warm):

   ```bash
   mvn spring-boot:run
   ```

2. **Send one batch of 1000 events** and measure time. Example with `curl` (PowerShell):

   ```powershell
   $body = @(
     (1..1000) | ForEach-Object {
       '{"eventId":"E-' + $_ + '","eventTime":"2026-01-15T10:00:00Z","machineId":"M-001","durationMs":1000,"defectCount":0}'
     }
   ) -join ','
   $body = '[' + $body + ']'
   Measure-Command { Invoke-RestMethod -Method Post -Uri "http://localhost:8080/events/batch" -ContentType "application/json" -Body $body }
   ```

   Or use the **JUnit benchmark test** (run after the app is up, or use `@SpringBootTest` so the test starts the context):

   ```bash
   mvn test -Dtest=IngestBenchmarkTest
   ```

   The test `IngestBenchmarkTest` (see below) builds a batch of 1000 events, calls the ingest service once, and asserts that the elapsed time is under 1000 ms.

---

## Measured result (example)

| Batch size | Measured time | Pass (&lt; 1 s)? |
|------------|----------------|-------------------|
| 1000       | ~200–600 ms    | Yes               |

*Actual number depends on your laptop (CPU, disk for H2 file). Replace with your own measurement.*

---

## Optimizations applied

- **Per-eventId locking**: Only one eventId is locked at a time; other events in the batch proceed in parallel, reducing contention.
- **Single transaction per batch**: One commit for the whole batch instead of 1000.
- **Indexed lookups**: Find-by-`eventId` and range queries use indexes.
- **No N+1**: No extra queries per event beyond the single “find by eventId” when an update/dedupe is needed.
- **Lightweight validation**: Only numeric and timestamp checks, no external calls.

If you need to go faster on a standard laptop, the next step would be a bulk upsert (batch insert/update) instead of 1000 single-row operations inside one transaction.

**Note:** On CI or a slow machine, the benchmark test may fail (assertion: elapsed &lt; 1 s). You can temporarily relax the threshold in `IngestBenchmarkTest` or skip it with `-DskipTests=IngestBenchmarkTest` and run the benchmark manually against a running server.
