# Phase 3 – Reliable procurement-to-inventory posting

## Scope

This phase separates physical receipt recording from inventory posting and adds durable, retryable posting workflows for goods receipts and supplier returns. Existing Flyway migrations V1–V11 are unchanged. V12 adds workflow state, attempt/failure metadata, indexes and an append-only posting-event history table.

## Workflow states

Both `goods_receipts` and `purchase_returns` now expose:

- `PENDING`: recorded but not yet successfully posted (also the state during an in-flight transaction).
- `POSTED`: all inventory ledger, batch, cost-layer and balance changes committed.
- `FAILED`: the stock-posting transaction rolled back; the failure reason is persisted separately and the same source can be retried.

`posting_attempts`, `posting_failure_reason`, `posted_at` and `updated_at` are available on each source record. `inventory_posting_events` stores status transitions and failure details. Posting state and inventory mutations are committed in one transaction. If the attempt fails, that transaction rolls back; the failure state and failure event are written after rollback so the failure is not lost.

## Goods receipt flow

1. `POST /api/v1/procurement/purchase-orders/{orderId}/receipts` records accepted/rejected quantities and a goods receipt. It does not mutate inventory.
2. `POST /api/v1/inventory/receipts/post` posts accepted quantities using batch details.
3. The posting transaction locks the receipt row, checks state, verifies matching supplier-invoice landed-cost coverage, creates batches/cost layers/stock movements, refreshes balances and writes the unique posting marker.
4. Repeating a request after success returns `POSTED` with `alreadyPosted=true` and does not create more stock movements.
5. A failed transaction rolls back every stock mutation. The receipt is marked `FAILED` with a durable reason and can be retried using the same posting endpoint and request body.

Landed unit cost is calculated as total landed cost divided by invoiced base quantity, aggregated across invoice lines linked to the purchase-order item. Recoverable tax remains excluded according to `LandedCostCalculator`. The check includes quantities already posted from earlier receipts so multiple partial receipts cannot consume the same invoiced quantity twice.

## Supplier return flow

1. `POST /api/v1/procurement/purchase-invoices/{invoiceId}/returns` records a return and supplier-credit candidate. Its posting state starts at `PENDING`; no stock is removed yet.
2. `POST /api/v1/inventory/purchase-returns/post` validates exact return-line/batch allocations, locks the return row, reduces stock, appends movements and inserts the unique posting marker in one transaction.
3. Supplier invoice credit becomes financially effective only after the physical supplier-return dispatch reaches `POSTED`. Supplier balances, invoice outstanding calculations and invoice status calculations ignore `PENDING` and `FAILED` returns.
4. Duplicate successful requests are idempotent. Failed dispatches roll back stock and retain a failure reason for retry.

## Status endpoints

- `GET /api/v1/inventory/receipts/{receiptId}/posting-status`
- `GET /api/v1/inventory/purchase-returns/{returnId}/posting-status`

Both are shop-scoped and restricted to OWNER/MANAGER roles.

## Transaction and concurrency guarantees

- `SELECT ... FOR UPDATE` serializes posting attempts for the same receipt/return.
- Existing primary keys on `inventory_receipt_postings(shop_id, goods_receipt_id)` and `inventory_purchase_return_postings(shop_id, purchase_return_id)` remain the final idempotency guard.
- The stock mutation, posting marker and `POSTED` state are in the same database transaction.
- Failure state is committed only after the posting transaction has rolled back.
- If a competing attempt commits `POSTED` before a delayed failure update, the conditional failure update cannot overwrite `POSTED` or append a contradictory FAILED event.
- Stock movement history remains append-only.

## Migration

Flyway migration `V12__reliable_procurement_inventory_posting.sql` is additive. It does not edit V1–V11. Existing posting-marker rows are backfilled as `POSTED`; all other historical receipt/return records default to `PENDING`.

## Verification matrix

| Scenario | Expected result |
|---|---|
| Receipt recorded | Receipt exists as `PENDING`; no inventory batch or movement is created by receipt recording. |
| Successful receipt posting | One posting marker, correct batch/cost layer/movement/balance, state `POSTED`. |
| Receipt posting fails after work begins | Posting transaction rolls back all stock changes; state `FAILED`; reason and event persist. |
| Retry after failure | A new attempt runs; success transitions to `POSTED`; only one set of stock rows remains. |
| Duplicate posting request | Existing `POSTED` result returned; no additional stock rows. |
| Partial receipts | Each receipt posts only its accepted quantity; cumulative posted quantity cannot exceed invoiced base quantity. |
| Partial supplier return | Only recorded return quantities are dispatched; supplier credit becomes effective after posting. |
| Duplicate return posting | Existing `POSTED` result returned; no second stock reduction. |
| Concurrent posting attempts | Row lock serializes attempts; posting marker primary key prevents duplicate commit. |

## Build and run

From the repository root:

```bash
mvn clean test
mvn spring-boot:run
```

With Docker available, run the integration suite (the existing `KiranaBackendApplicationTests` uses Testcontainers and disables itself when Docker is unavailable):

```bash
mvn -Dtest=KiranaBackendApplicationTests test
```

For an existing database, start the application with the configured datasource. Flyway applies V12 automatically. Back up the database before applying any production migration.

## Important limitation

The PostgreSQL/Testcontainers integration suite now includes an end-to-end procurement posting scenario that exercises receipt creation without stock mutation, missing-cost failure, forced mid-transaction failure with rollback assertions, retry, four concurrent attempts, duplicate posting, partial receipt, partial supplier return, failed return dispatch and retry. The execution environment used to prepare this archive has Java 21 but no Maven executable, Maven wrapper or Docker runtime. Therefore Maven compilation, Testcontainers execution, and real concurrent PostgreSQL verification could not be performed here. These tests are included but are not claimed as passed; run the commands above in the target environment.
