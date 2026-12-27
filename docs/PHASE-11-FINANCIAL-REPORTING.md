# Phase 11 — Financial reporting

## Included

- Owner/manager-only, active-shop-scoped financial dashboard.
- Profit and loss summary for a requested date range.
- Daily sales and expense trend.
- Top products by net sales, with return credits and returned cost deducted.
- Expense-category breakdown.
- Current inventory quantity and valuation snapshot.
- Cashbook inflows, outflows and net movement for the requested period.
- Reporting indexes for shop/date and common report joins.

## API

All endpoints require an authenticated owner or manager and an active shop context.

- `GET /api/v1/reports/dashboard?from=2026-12-01&to=2026-12-31`
- `GET /api/v1/reports/profit-and-loss?from=2026-12-01&to=2026-12-31`
- `GET /api/v1/reports/sales-daily?from=2026-12-01&to=2026-12-31`
- `GET /api/v1/reports/top-products?from=2026-12-01&to=2026-12-31&limit=10`
- `GET /api/v1/reports/expense-breakdown?from=2026-12-01&to=2026-12-31`

Date ranges are inclusive, required, limited to five years, and cannot end in the future.

## Calculation policy and limitations

- Sales are grouped by invoice date; returns are grouped by return date.
- Expenses are grouped by expense date, not payment date. This is an expense-recognition view, not a cash-basis expense report.
- Sales revenue excludes net tax collected. Sales returns reduce revenue and reverse the associated tax proportionally using accepted returned quantity.
- COGS is derived from the original invoice line snapshots and reduced by the original cost basis of accepted returns.
- Gross profit is net sales less COGS. Net operating result is gross profit less recorded expenses.
- Cash movement is separately derived from cashbook entries. It is not profit.
- Inventory valuation is the current inventory balance snapshot, not historical valuation as of the report end date.
- Supplier purchases, supplier payables, customer receivables, depreciation, owner drawings, income tax and statutory GST returns are not included in this simplified P&L.
- A return posted in the selected period can relate to an invoice from an earlier period. This is intentionally reflected in the return period, while original sales remain in their invoice period.

These reports are operational management summaries, not statutory accounts or tax filings. Reconcile them with a qualified accountant before using them for formal financial statements.
