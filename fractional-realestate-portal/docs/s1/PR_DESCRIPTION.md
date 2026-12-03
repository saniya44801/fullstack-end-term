## Summary

Implements the S1 property marketplace on top of the current M1 and S3 repository.

## Changes

- Adds property repository, service, state machine, filtering specifications and shared query-port adapter.
- Adds broker property creation, editing, submission and ownership-scoped listing.
- Adds admin pending queue, approval and rejection workflow.
- Adds investor marketplace search and property details.
- Adds DTO validation and state-machine tests.
- Preserves M1 entities, V1 schema, JWT security, shared API helper and S3 sale/portfolio modules.

## Integration

- `PropertyQueryPortImpl` implements the existing `PropertyQueryPort` record contract consumed by S3.
- No new database migration is needed because V1 already creates the properties table.
- S1 does not modify wallet, ledger, investment, holding, sale, payout or portfolio code.

## Verification

- `mvn -Dtest=PropertyStateMachineTest test`
- `mvn clean verify`

Run both commands in the target repository before merging.
