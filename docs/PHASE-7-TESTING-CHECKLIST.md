# Phase 7 verification checklist

1. Apply the new database migration in a disposable development database.
2. Add opening stock for one active SKU. Confirm one batch, one FIFO cost layer, one IN movement, and a matching balance.
3. Add a second batch with an earlier expiry. Confirm batch listing sorts it first.
4. Make an outbound adjustment. Confirm physical stock is consumed FEFO while the cost is calculated FIFO.
5. Attempt to remove more than available stock. Confirm the operation fails and no ledger/balance mutation remains.
6. Receive accepted supplier goods and create a linked supplier invoice line. Post the receipt. Confirm posting is one-time and uses landed cost per base unit.
7. Attempt to post the same receipt again. Confirm conflict.
8. Record a supplier credit/return, then dispatch it. Confirm stock is reduced only at dispatch.
9. Confirm reconciliation reports equal balance, batch and cost-layer quantities.
10. Attempt direct update/delete of a stock movement in a test database. Confirm the database rejects it.
11. Use a different shop context and confirm no inventory data is visible or mutable across shops.

Full PostgreSQL-backed tests and runtime checks still need to be run in the user's environment before production use.
