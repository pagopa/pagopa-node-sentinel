# Tasks

## 1. Setup

- [ ] 1.1 Add `azure-messaging-eventhubs` and `azure-messaging-eventhubs-checkpointstore-blob` to `pom.xml` and the `observability.ingestion.*` properties (design D7); verify `mvn compile`
- [ ] 1.2 Add changeset `0002-re-ingestion.sql` (`projection_meta`, freshness columns, bootstrap row) and its entity; verify the migration test passes

## 2. Pure domain

- [ ] 2.1 Port `ReMessage`, `AdmissionFilter`, `EventTime` with unit tests for admission, prefixes, `stazione_recipient` parsing, DST overlap/gap and missing time; verify the tests pass
- [ ] 2.2 Port `PaymentFsm` and its legacy tests as characterization tests (all three graphs, first observation, unique, ambiguous and rejected paths); verify the tests pass

## 3. Projection writer

- [ ] 3.1 Implement the inbox claim and payment lock (design D2) with a test for duplicate redelivery and for concurrent events of one payment; verify the tests pass
- [ ] 3.2 Implement logical, attempt and recipient application (creation, inference, in-place correction of late events, dimension acquisition, revision increment, `att_`/`rcp_` ids) with Testcontainers tests for every spec scenario; verify the tests pass
- [ ] 3.3 Implement anomaly recording for all types, including the payment token; verify one test per type

## 4. Event Hubs consumer

- [ ] 4.1 Implement the consumer with checkpoint after commit, blocking retry with backoff, `MALFORMED_EVENT` handling and the enable flag (design D1); verify with a test driving the handler directly (failure then success: no skip; malformed: checkpointed)
- [ ] 4.2 Add the stuck-partition readiness indicator; verify readiness is `DOWN` after the threshold and `UP` after recovery
- [ ] 4.3 Add the `PrimitiveEventHandler` port with a no-op default; verify that REQ/RESP events reach it

## 5. Freshness

- [ ] 5.1 Implement throttled meta updates and the status computation (design D5); verify tests for `CURRENT`, `DELAYED` and `GAP`

## 6. Deployment and docs

- [ ] 6.1 Add the Event Hubs env vars and secrets to `helm/values-{dev,uat,prod}.yaml`; verify `helm template`
- [ ] 6.2 Document ingestion configuration and behaviour on failure in `README.md`

## Workflow follow-up

- Verify and archive after implementation. Release together with `primitive-monitoring`.

