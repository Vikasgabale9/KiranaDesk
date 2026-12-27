# Phase 10 verification checklist

1. Apply all migrations to a clean PostgreSQL database and confirm migration V8 succeeds.
2. Create an expense category and an expense; verify its initial state is unpaid.
3. Record a partial payment; verify paid and due amounts and partially-paid state.
4. Pay the remaining amount; verify paid state. Attempt an overpayment and confirm rejection.
5. Create sales, customer and supplier payments; verify each creates exactly one cashbook entry in the matching direction.
6. Verify expense payments create one cashbook outflow and cannot be duplicated by retrying the same database insert.
7. Transfer between two created accounts; verify equal opposite entries and unchanged combined balance.
8. Create a manual entry as owner/manager; verify reason appears in its description and audit history.
9. Attempt manual entry as staff and confirm access is denied.
10. Attempt to update/delete a cashbook entry directly; confirm the database rejects it.
11. Verify entries from one shop are not visible from another shop.
12. Confirm opening balances, statement reconciliation and reversals remain unimplemented before treating the cashbook as production-ready.
