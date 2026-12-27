# Phase 11 API examples

Use the active-shop access token in the `Authorization: Bearer <token>` header.

## Dashboard

`GET /api/v1/reports/dashboard?from=2026-12-01&to=2026-12-31`

Returns period sales and expense metrics, cashbook inflows/outflows, and current inventory value and units.

## Profit and loss

`GET /api/v1/reports/profit-and-loss?from=2026-12-01&to=2026-12-31`

Returns sales before returns, returns, discounts, net tax, net sales, COGS, gross profit, operating expenses and net operating result.

## Daily trend

`GET /api/v1/reports/sales-daily?from=2026-12-01&to=2026-12-07`

Returns one row per calendar date, including dates with no transactions.

## Top products

`GET /api/v1/reports/top-products?from=2026-12-01&to=2026-12-31&limit=10`

The limit must be between 1 and 100. Returned sales and COGS are adjusted for accepted returns in the selected return period.

## Expense breakdown

`GET /api/v1/reports/expense-breakdown?from=2026-12-01&to=2026-12-31`

Returns recorded expense totals by category, including categories with no expenses in the selected period.
