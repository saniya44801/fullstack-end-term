# S1 Property Marketplace

S1 adds broker property submission, admin review and approval, and investor property discovery to the existing M1 and S3 repository. It preserves the M1 entity, V1 schema, authentication, shared exception handling, and the shared query-port contract used by S3.

## Included paths

- `src/main/java/com/ps12/fractional/property/PropertyRepository.java`
- `src/main/java/com/ps12/fractional/property/PropertyService.java`
- `src/main/java/com/ps12/fractional/property/PropertyStateMachine.java`
- `src/main/java/com/ps12/fractional/property/PropertySpecifications.java`
- `src/main/java/com/ps12/fractional/property/PropertyQueryPortImpl.java`
- `src/main/java/com/ps12/fractional/property/PropertyController.java`
- `src/main/java/com/ps12/fractional/property/AdminPropertyController.java`
- `src/main/java/com/ps12/fractional/property/dto/`
- `src/main/resources/static/market/index.html`
- `src/main/resources/static/broker/index.html`
- `src/main/resources/static/admin/index.html`
- `src/test/java/com/ps12/fractional/property/`

## Database and ownership

The existing V1 migration already creates `properties` with all columns mapped by the M1 `Property` entity. S1 therefore adds no migration and does not alter the entity or `PropertyStatus`. Do not create a second properties table or replace M1 files.

The state workflow implemented here is:

`DRAFT -> PENDING_APPROVAL -> LISTED -> FUNDED -> SOLD`

A pending property can instead become `REJECTED`; a rejected property can be edited and resubmitted. `FUNDED` and `SOLD` are downstream states managed by investment and sale workflows. `SOLD` is terminal.

## API

All routes use the existing JWT authentication and shared JSON error response.

| Method | Path | Role | Purpose |
| --- | --- | --- | --- |
| GET | `/api/properties` | ADMIN, BROKER, INVESTOR | Search with `q`, `city`, `type`, `minPrice`, `maxPrice`, `page`, `size` |
| GET | `/api/properties/mine` | BROKER | List broker-owned properties |
| GET | `/api/properties/{id}` | ADMIN, BROKER, INVESTOR | Read a property visible to the caller |
| POST | `/api/properties` | BROKER | Create a draft |
| PUT | `/api/properties/{id}` | BROKER | Update an owned draft or rejected property |
| POST | `/api/properties/{id}/submit` | BROKER | Submit draft or rejected property for review |
| GET | `/api/admin/properties/pending` | ADMIN | List pending submissions |
| POST | `/api/admin/properties/{id}/approve` | ADMIN | Approve and list a pending property |
| POST | `/api/admin/properties/{id}/reject` | ADMIN | Reject a pending property with `{ "reason": "..." }` |

`PropertyRequest` requires `title`, `city`, `propertyType`, `totalValue`, `totalUnits`, and `unitPrice`. `totalValue` must equal `totalUnits * unitPrice`. `description` is optional.

Search returns a Spring `Page<PropertyResponse>`. Investor search is restricted to available `LISTED` and `FUNDED` properties. Broker search is scoped to the current broker. Admin search can see all statuses.

## S3 integration

`PropertyQueryPortImpl` implements the existing `PropertyQueryPort` without changing it. `findSummary(id)` returns the existing `PropertySummary` record with `id`, `brokerId`, `title`, `city`, `status`, `totalUnits`, `unitsSold`, `unitPrice`, and `salePrice`.

S3 performs the atomic `FUNDED -> SOLD` database update and increments the JPA version. S1 does not implement sale or funding transitions and does not write to wallet, ledger, investment, holding, payout, or sale tables.

## Frontend integration

The three pages load the existing `/js/api.js` and `/css/app.css`. They use the shared JWT session, `api.requireAuth`, `api.buildNav`, request methods, error formatter, money formatter, status badges, and toast notifications. The S1 change does not replace the shared API helper or navigation.

## Verification

Run from the repository root:

```bash
mvn -Dtest=PropertyStateMachineTest test
mvn clean verify
```

The full verification requires the repository's configured Java 17 and Maven environment. Testcontainers integration tests may require Docker.

## Merge and integration

S1 should be based on the current team integration branch containing M1 Phase 0 and the S3 source supplied in the current repository snapshot. Before opening the PR, fetch and rebase onto the latest `origin/main`, run `mvn clean verify`, and resolve any concurrent changes with the owning teammate. Do not force-push a shared branch. If a rebase rewrites your own unpublished branch history, push with `--force-with-lease`.

Use the exact S1 branch name agreed by the team: `feature/s1-property`.
