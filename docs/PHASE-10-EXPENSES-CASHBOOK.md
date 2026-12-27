# Phase 10 — Expenses and cashbook

## Delivered
- Shop-scoped expense categories and expense records.
- Unpaid, partially paid and paid expense states; payment totals cannot exceed the expense amount.
- Separate expense payments with cash, bank, UPI, card, cheque and other payment channels.
- Cashbook accounts created on demand by payment channel.
- Cashbook receipt entries for sales and customer payments; cashbook payment entries for supplier and expense payments.
- Existing sales, customer and supplier payments are backfilled during migration.
- Transfers post equal outflow and inflow entries under one transfer group; they are not revenue or expenses.
- Owner/manager-only manual cashbook entries require a reason and are audited.
- Cashbook entries are append-only; source uniqueness prevents duplicate posting.

## API
- `GET /api/v1/expenses/categories`
- `POST /api/v1/expenses/categories`
- `POST /api/v1/expenses`
- `GET /api/v1/expenses?from=YYYY-MM-DD&to=YYYY-MM-DD`
- `GET /api/v1/expenses/{id}`
- `POST /api/v1/expenses/{id}/payments`
- `GET /api/v1/cashbook/accounts`
- `GET /api/v1/cashbook/entries?from=YYYY-MM-DD&to=YYYY-MM-DD&accountId=UUID`
- `POST /api/v1/cashbook/manual-entries`
- `POST /api/v1/cashbook/transfers`

## Important boundaries
- Opening balances and reconciliation workflows are not yet exposed as user-facing endpoints.
- Payment channels create dedicated accounts automatically; account setup and bank statement import are not included.
- A manual cashbook entry is an audited adjustment, not a substitute for recording the underlying sale, repayment, supplier payment or expense.
- Cashbook and expense flows require PostgreSQL migration and integration verification before production use.
