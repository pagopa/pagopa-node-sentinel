# Tasks

## 1. Setup

- [ ] 1.1 Add `azure-messaging-eventhubs`, `azure-messaging-eventhubs-checkpointstore-blob` and `azure-identity` to `pom.xml` and the `sentinel.ingestion.*` properties (design D7); verify `mvn compile`
- [ ] 1.2 Add changeset `0002-re-ingestion.sql` (`ingestion_partition`) and its entity; verify the migration test passes

## 2. Pure domain

- [ ] 2.1 Port `ReMessage`, `AdmissionFilter`, `EventTime` with unit tests for admission, prefixes, `stazione_recipient` parsing, DST overlap/gap and missing time; verify the tests pass
- [ ] 2.2 Port `PaymentFsm` and its legacy tests as characterization tests (all three graphs, first observation, unique, ambiguous and rejected paths); verify the tests pass

## 3. Projection writer

- [ ] 3.1 Implement the batch transaction (native `unnest` inbox claim and payment creation, ordered payment locks, design D1/D8) with tests for duplicate redelivery, concurrent batches touching the same payments and no deadlock; verify they pass
- [ ] 3.2 Implement logical, attempt and recipient application (creation, inference, in-place correction of late events, dimension acquisition, revision increment, `att_`/`rcp_` ids, `recorded_at`) with Testcontainers tests for every spec scenario; verify the tests pass
- [ ] 3.3 Implement anomaly recording for all types, including the payment token; verify one test per type

## 4. Event Hubs consumer

- [ ] 4.1 Implement the batch consumer with checkpoint after commit, retry with backoff, isolation of the failing event, `MALFORMED_EVENT` handling and the enable flag (design D1–D2); verify with tests driving the handler directly (failure then success: no skip; one failing event: earlier events committed; malformed: checkpointed)
- [ ] 4.2 Add the stuck-partition readiness indicator; verify readiness is `DOWN` after the threshold and `UP` after recovery
- [ ] 4.3 Add the `PrimitiveEventHandler` port with a no-op default; verify that REQ/RESP events reach it

## 5. Freshness

- [ ] 5.1 Implement throttled `ingestion_partition` updates and the status computation (design D5); verify tests for `CURRENT`, `DELAYED`, `GAP` and a stuck partition owned by another instance

## 6. Performance, deployment and docs

- [ ] 6.1 Add a k6/Event Hubs load scenario in `performance-test/` (3.5k ev/s sustained, 5k ev/s catch-up, ingestion lag < 60 s); verify it runs and record the chosen batch size
- [ ] 6.2 Add the Event Hubs and checkpoint env vars to `helm/values-{dev,uat,prod}.yaml` (no secrets, workload identity per design D7); record the hub partition count and request the consumer group `nodo-sentinel` and the identity role assignments; verify `helm template` and a dev start that claims partitions
- [ ] 6.3 Document ingestion configuration and behaviour on failure in `README.md`

## Workflow follow-up

- Verify and archive after implementation. Release together with `primitive-monitoring`.

