# Phase 12 verification checklist

Run against a disposable PostgreSQL-backed test environment after applying all migrations.

1. Register or sign in as a shop owner and create an active SKU with opening stock.
2. Set its reorder level above the current on-hand quantity; verify it appears in `/api/v1/inventory/insights/low-stock`.
3. Set the reorder level to zero; verify the low-stock alert disappears.
4. Create a batch with an expiry date in the past and positive remaining quantity; verify it appears with `EXPIRED`.
5. Create a batch expiring within the requested window; verify it appears with `EXPIRING_SOON` and correct days remaining.
6. Consume or otherwise reduce a batch to zero; verify it no longer appears in expiry alerts.
7. Create an SKU with positive stock and no sales; verify it appears as `NEVER_SOLD`.
8. Create a sale within the inactivity window and one outside it; verify only the SKU outside the window appears as `SLOW_MOVING`.
9. Repeat all requests after switching to another shop; verify no records from the first shop are visible.
10. Sign in as a STAFF member; verify all insight endpoints and reorder configuration are forbidden.
11. Verify expiry window bounds (1–365) and inactivity bounds (1–730) reject invalid values.
12. Verify a reorder level cannot be negative and an SKU from another shop cannot be configured.

No test results are implied by this checklist. It is a plan for runtime verification.
