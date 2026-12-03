# S3 module: sale settlement, payouts, portfolio

Owner: S3. Branch: `feature/s3-sale-portfolio`. Merge order: M1 Phase 0, S1, S2, **S3**, M1 Phase 2.

Plain-language summary: when a broker (or an admin) sells a fully funded property, this module splits the sale price between all investors by the units they hold, pays each one into their wallet, and proves with a reconciliation check that not a single paisa is missing or created. An investor can see everything they own and everything they were paid on the portfolio page.

## 1. What is in this change

Everything lives inside the S3-owned paths from the team contract. No file outside them is touched.

| Path | Purpose |
| --- | --- |
| `payout/PayoutCalculator.java` | Pure static class. Deterministic cent-exact split (floor, then largest remainder, ties to the lower investor id). No dependencies. |
| `payout/Payout.java`, `PayoutRepository.java`, `dto/PayoutResponse.java` | Entity and repository for the `payouts` table (replaces M1's Phase 0 stub), response DTO. |
| `sale/SaleController.java` | `POST /api/properties/{id}/sale`, `GET /api/properties/{id}/payouts`. |
| `sale/SaleService.java` | Input validation, idempotency-key rules, concurrent-duplicate recovery. |
| `sale/SaleSettlementExecutor.java` | The single `@Transactional` settlement. Also the read-only replay path. |
| `sale/SaleRepository.java` | JDBC: atomic `FUNDED -> SOLD` claim, sale state read, total invested from the ledger. |
| `sale/ProceedsLedgerWriter.java` | Posts the balanced `EXTERNAL:SALE_PROCEEDS -> ESCROW:{id}` ledger transaction. |
| `sale/PortAdapters.java` | The only class that talks to `common.port`. Keeps S3 independent of the exact record shapes M1 chose. |
| `sale/ReconciliationService.java`, `AdminReconciliationController.java` | `GET /api/admin/properties/{id}/reconciliation`. |
| `portfolio/*` | `GET /api/portfolio` and its DTOs. |
| `static/portfolio/index.html` | Investor portfolio, broker/admin settle panel, admin reconciliation view. |
| `db/migration/V30__payouts_investor_index.sql` | Two indexes. No schema change, so nothing for others to merge. |
| `test/.../payout`, `test/.../portfolio` | Unit tests (no Docker) and one Testcontainers integration test. |

## 2. Put it into the repo (exact commands)

Run these from the repository root after M1 announced "Phase 0 is merged" (the same applies after S2 merges, see section 8).

```bash
git checkout main
git pull origin main
git checkout -b feature/s3-sale-portfolio

unzip -o ~/Downloads/ps12-s3-sale-portfolio.zip -d .

git status

git add src/main/java/com/ps12/fractional/sale \
        src/main/java/com/ps12/fractional/payout \
        src/main/java/com/ps12/fractional/portfolio \
        src/main/resources/static/portfolio \
        src/main/resources/db/migration/V30__payouts_investor_index.sql \
        src/test/java/com/ps12/fractional/payout \
        src/test/java/com/ps12/fractional/portfolio \
        docs/s3

git commit -m "feat(s3): sale settlement, deterministic payouts, reconciliation and portfolio"

git fetch origin
git rebase origin/main
mvn clean verify
git push -u origin feature/s3-sale-portfolio
```

Then open a pull request into `main` and paste `docs/s3/PR_DESCRIPTION.md` as the description. Never use `git add .` or `git add -A`.

## 3. Run and verify

```bash
docker compose up -d
mvn -q -Dtest='PayoutCalculatorTest,SaleSettlementExecutorTest,SaleServiceTest,PortfolioServiceTest' test
mvn clean verify
mvn spring-boot:run
```

The first `mvn` line runs only the fast unit tests and needs no database. `SaleSettlementIntegrationTest` starts a PostgreSQL 15 Testcontainer; it is skipped automatically when Docker is not available. It needs S1 and S2 to be merged because it uses the real wallet and holding implementations.

Manual check with curl (the app must be running with the demo profile):

```bash
BASE=http://localhost:8080
ADMIN=$(curl -s -X POST $BASE/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@demo.com","password":"Admin@123"}' | jq -r .token)

curl -s -X POST $BASE/api/properties/3/sale \
  -H "Authorization: Bearer $ADMIN" -H 'Idempotency-Key: demo-sale-1' \
  -H 'Content-Type: application/json' -d '{"salePrice":100000.01}' | jq

curl -s -X POST $BASE/api/properties/3/sale \
  -H "Authorization: Bearer $ADMIN" -H 'Idempotency-Key: demo-sale-1' \
  -H 'Content-Type: application/json' -d '{"salePrice":100000.01}' | jq

curl -s $BASE/api/admin/properties/3/reconciliation -H "Authorization: Bearer $ADMIN" | jq
```

Expected: payouts `33000.00`, `33000.00`, `34000.01` (sum `100000.01`), the second call returns the identical body, and reconciliation shows `"balanced": true`.

## 4. API (exactly as in contract section 5)

| Method and path | Who | Notes |
| --- | --- | --- |
| `POST /api/properties/{id}/sale` | BROKER owner or ADMIN | Header `Idempotency-Key` required. Body `{"salePrice": 100000.01}`. Returns `{propertyId, status, salePrice, totalPaidOut, soldAt, payouts[]}`. |
| `GET /api/properties/{id}/payouts` | BROKER owner or ADMIN | Ordered by investor id. |
| `GET /api/admin/properties/{id}/reconciliation` | ADMIN | `{propertyId, status, totalInvested, salePrice, totalPaidOut, escrowBalance, investorUnitsSum, totalUnits, balanced}`. |
| `GET /api/portfolio` | INVESTOR | `{walletBalance, holdings[], totals}`. |

Errors use the shared body `{timestamp,status,code,message,details}`.

| Situation | Code | HTTP |
| --- | --- | --- |
| No `Idempotency-Key` | `IDEMPOTENCY_KEY_REQUIRED` | 400 |
| Key longer than 64, price missing, zero, negative, more than 2 decimals | `VALIDATION_ERROR` | 400 |
| Not the owning broker | `FORBIDDEN` | 403 |
| Unknown property | `NOT_FOUND` | 404 |
| Property not `FUNDED` (LISTED, PENDING_APPROVAL and so on) | `INVALID_STATE` | 409 |
| Already SOLD and the key is different | `ALREADY_SETTLED` | 409 |
| Same key, different price | `IDEMPOTENCY_CONFLICT` | 422 |
| Same key, same price | the original result | 200 |

## 5. How a settlement works

1. Validate key and price. Price is normalised to two decimals.
2. Load the property summary through `PropertyQueryPort`, check ownership or ADMIN.
3. Claim the sale with one conditional update: `UPDATE properties SET status='SOLD', sale_price=:p, sold_at=now(), updated_at=now(), version=version+1 WHERE id=:id AND status='FUNDED' RETURNING sold_at`. Two concurrent requests cannot both win. The loser waits on the row lock, sees zero rows, and then replays the winner's stored result (same key) or gets `ALREADY_SETTLED`.
4. Load holders through `HoldingQueryPort.holdingsForProperty`, compute payouts with `PayoutCalculator`.
5. Post the balanced ledger transaction `EXTERNAL:SALE_PROCEEDS (DEBIT) -> ESCROW:{id} (CREDIT)` for the sale price.
6. For every holder: insert the `payouts` row, then `WalletLedgerPort.creditInvestorFromEscrow(investorId, propertyId, amount, "payout:{propertyId}:{investorId}", payoutId)`.
7. Everything above is one database transaction. Any failure rolls the whole sale back, including the `SOLD` status.

Rounding (contract section 7 rule 6): work in cents, `floor(price * units / totalUnits)` for each holder, the leftover cents go one each to the holders with the largest fractional remainder, ties to the lower investor id. Sum of payouts always equals the sale price.

Reconciliation `balanced` is true when all three hold: units held equal total units; escrow balance equals total invested; total paid out equals the sale price (or is zero while the property is not sold yet).

## 6. What S3 needs from the others (check these on your side)

| From | What S3 relies on |
| --- | --- |
| M1 | `BusinessException(ErrorCode, HttpStatus, String)`, all `ErrorCode` values in contract section 6, `SecurityUtils.currentUserId()` as a static method, method security enabled, `GET /api/auth/me` returning `{role}`, JSON error handler for `MethodArgumentNotValidException`. `spring-boot-starter-jdbc` comes with data-jpa, no pom change needed. |
| M1, optional | In `api.js`, let `api.post(url, body, opts)` honour a caller supplied key (`opts.idempotencyKey` or `opts.headers['Idempotency-Key']`) instead of always generating a new one. Without it the "Send last request again" button creates a new key and the server answers `ALREADY_SETTLED` instead of replaying. The curl demo above works regardless. |
| M1, optional | Name of the nav builder function in `api.js`. The page tries `buildNav`, `renderNav`, `mountNav`, `nav` and calls it with `#nav`. If yours is named differently, change the `names` array in `mountNav()` of `static/portfolio/index.html`. |
| S1 | `PropertyQueryPort.findSummary(id)` returns `id, brokerId, title, city, status, totalUnits, unitsSold, unitPrice, salePrice`. `properties.status` is stored as the plain string (`'FUNDED'`, `'SOLD'`). `GET /api/properties/mine` returns a list or a page with `content`. |
| S2 | `HoldingQueryPort.holdingsForProperty` items expose `investorId` and `units`; `holdingsForInvestor` items expose `propertyId` and `units`. `WalletLedgerPort.escrowBalance` is `CREDIT - DEBIT` on `ESCROW:{id}` over **all** ledger rows. `creditInvestorFromEscrow` is idempotent on the key and writes type `PAYOUT`. It is never called with zero (S3 skips zero-cent shares because ledger amounts must be greater than 0). |

`sale/PortAdapters.java` reads those port results by accessor name (`investorId()`, `getInvestorId()`, either style) and also accepts an `Optional` from `findSummary`. If you prefer typed calls, replace that one class once M1's records are visible. Nothing else changes.

## 7. Decisions worth knowing

- **Proceeds ledger rows are written by S3.** The contract freezes `WalletLedgerPort` at three methods and says sale proceeds must enter escrow somehow. `ProceedsLedgerWriter` inserts two balanced rows (`type=DEPOSIT`, `ref_type=SALE`, key `sale-proceeds:{propertyId}`) with JDBC, so S3 imports no S2 class. If S2 later adds a port method for this, only `ProceedsLedgerWriter` has to change.
- **Replay rules.** Part A rule 7 says the same key with a different payload is `IDEMPOTENCY_CONFLICT` (422). Part B says a different price is `ALREADY_SETTLED`. Both are honoured: same key plus different price is 422, a different key on a SOLD property is 409.
- **Status code.** The first settlement and every replay return 200.
- **Wallet balance in the portfolio** is read with a plain `SELECT balance FROM wallets` because no port exposes it and S3 may not import S2's repository.
- **Optimistic locking.** The settlement update bumps `properties.version`, so a stale S1 edit cannot overwrite a sold property.
- **No Flyway changes** beyond `V30` (indexes only), so there is nothing to clash with other ranges.

## 8. If S2 is not merged yet

You can still push and open the PR early; mark it "do not merge before S2". Unit tests use Mockito and run today. Rebase after S2 lands:

```bash
git fetch origin
git rebase origin/main
mvn clean verify
git push --force-with-lease origin feature/s3-sale-portfolio
```

## 9. Troubleshooting

| Symptom | Likely cause and fix |
| --- | --- |
| `Port result X has no accessor for Y` | M1 or S2 named a record component differently. Fix the name in `PortAdapters`. |
| `relation "ledger_entries" does not exist` in tests | Flyway did not run; check the Testcontainer URL is used and M1's `V1__schema.sql` is on the classpath. |
| `INSUFFICIENT...` or negative escrow while settling | S2's `creditInvestorFromEscrow` refuses to take escrow below zero; confirm it computes the balance from every ledger row so the proceeds entry is counted. |
| Reconciliation `balanced: false` before any sale | The seeder's escrow ledger for Property 3 does not equal the invested amount. Ask M1 to align seed rows. |
| 403 on `/api/portfolio` | Only INVESTOR can call it, brokers and admins use the sales panel instead. |
| `@PreAuthorize` ignored | Method security is not enabled in `SecurityConfig`. Ask M1. |

## 10. Messages you can paste to the team

**To M1:** "S3 is ready on feature/s3-sale-portfolio. Two optional asks: let api.post honour opts.idempotencyKey, and tell me the nav builder function name in api.js. Please also confirm SecurityUtils.currentUserId() is static."

**To S2:** "S3 calls creditInvestorFromEscrow once per holder with key payout:{propertyId}:{investorId} and never with 0.00. S3 writes the balanced EXTERNAL:SALE_PROCEEDS -> ESCROW:{id} rows itself (type DEPOSIT, ref_type SALE). Please make escrowBalance count every ESCROW:{id} row regardless of type."

**To S1:** "S3 flips FUNDED -> SOLD with a conditional JDBC update that also bumps properties.version and updated_at. findSummary must give me status, brokerId, totalUnits and unitPrice."
