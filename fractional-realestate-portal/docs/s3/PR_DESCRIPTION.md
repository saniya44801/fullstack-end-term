## feat(s3): sale settlement, deterministic payouts, reconciliation and portfolio

### What this adds
- `POST /api/properties/{id}/sale`: settles a FUNDED property in one transaction (idempotent, concurrency safe).
- `GET /api/properties/{id}/payouts`: payouts for the owning broker or an admin.
- `GET /api/admin/properties/{id}/reconciliation`: proves paid out equals sale price, escrow equals invested, and units add up.
- `GET /api/portfolio`: holdings, ownership %, invested amount, current value, payout received, totals.
- `static/portfolio/index.html`: investor portfolio, broker and admin settle panel, admin reconciliation view with a balanced badge.

### How it works
- `PayoutCalculator` works in cents, floors each share, hands the leftover cents to the largest fractional remainders (ties to the lower investor id). The sum always equals the sale price exactly.
- The sale is claimed with one conditional `UPDATE ... WHERE status = 'FUNDED'`, so two concurrent requests cannot both settle.
- Payouts go through `WalletLedgerPort.creditInvestorFromEscrow` with key `payout:{propertyId}:{investorId}`.
- Same `Idempotency-Key` and price returns the stored result with 200 and changes nothing. A different key on a SOLD property returns `ALREADY_SETTLED`. Same key with another price returns `IDEMPOTENCY_CONFLICT`.

### Ownership
Only S3 paths are touched: `sale/`, `payout/`, `portfolio/`, `static/portfolio/`, `V30` (indexes only), matching tests, and `docs/s3`. No change to `pom.xml`, `application*.yml`, `V1`, or `common/**`.

### Tests
- `PayoutCalculatorTest`: 100000.01 over 33/33/34, single-unit holders, three equal holders of 10.00, prime totals, ties, 1000 shuffled runs give identical output, 3000 randomised cases sum exactly.
- `SaleSettlementExecutorTest`, `SaleServiceTest`, `PortfolioServiceTest` (Mockito): LISTED cannot be sold, ownership, replay, lost claim race, zero-cent share, mismatched holdings.
- `SaleSettlementIntegrationTest` (Testcontainers, skipped without Docker): five concurrent identical requests produce one set of payouts and one balance change per investor; ledger stays balanced; reconciliation is balanced; portfolio shows the payout.

### Merge notes
Merge after S2. Integration assumptions and optional asks for M1, S1 and S2 are listed in `docs/s3/README.md` section 6.

### Checklist
- [ ] Rebased on latest `origin/main`
- [ ] `mvn clean verify` passes
- [ ] Demo: settle Property 3 for 100000.01, replay the key, reconciliation is balanced
