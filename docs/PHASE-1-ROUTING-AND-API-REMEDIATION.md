# Phase 1 – Routing and API Error Remediation

## Changes in this phase

- Replaced in-memory-only page selection with URL-backed navigation using the browser History API and `popstate` handling. Sidebar and dashboard navigation now update the URL and browser Back/Forward restore the matching page.
- Added explicit frontend route paths for dashboard, products, sales, customers, suppliers, expenses, cashbook, inventory, reports, business insights, and account settings.
- Kept `/admin` as a backward-compatible dashboard alias because this codebase does not contain a separate admin page.
- Fixed rendering of the existing Account Settings page; previously the component existed but the main renderer sent it to the generic data page instead.
- Changed dashboard requests to fail independently. A failed purchase-plan or inventory-alert request no longer suppresses successful financial dashboard data.
- Fixed nullable date filtering in `SalesService.list`. SQL predicates are now added only when the corresponding date exists, and non-null dates are bound as SQL DATE values. This removes PostgreSQL's unknown-type error for `? IS NULL` parameters.

## Existing report SQL reviewed

The latest supplied archive already contains correctly ordered shop/date parameters in `FinancialReportService.profitAndLoss` and `dailyTrend`, and numeric casts around the two-argument `ROUND` expressions in `BusinessInsightsService.purchasePlan`. Those sections were not rewritten blindly. If the running server still reports the older UUID/date or `ROUND(double precision, integer)` failures, confirm that the backend process was started from this archive and rebuilt; the browser's port 5173 does not identify which backend build is running on port 8080.

## Verification limitations

- Maven is not installed in the build environment, so backend compilation and JUnit tests could not be executed here.
- Frontend dependencies could not be installed because npm registry access timed out. The Vite production build therefore could not be executed here.
- ZIP integrity and source-level changes are checked separately. Runtime behavior still needs verification on the user's Windows environment.

## Next phases

- Phase 2: Complete create/add workflows across catalog, sales, customers, suppliers/procurement, expenses, cashbook and inventory using the existing backend contracts.
- Phase 3: End-to-end regression, role/validation review, API contract verification, responsive UI checks, documentation and release packaging.
