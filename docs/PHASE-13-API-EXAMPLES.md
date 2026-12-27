# Phase 13 API examples

All endpoints require an authenticated OWNER or MANAGER with an active shop selected.

## Customer purchase insights

`GET /api/v1/business-insights/customers?from=2026-01-01&to=2026-01-31&limit=20`

Returns customer name, phone, invoice count, gross sales, discounts, return credits, net sales, current outstanding balance and last purchase date.

## Supplier performance

`GET /api/v1/business-insights/suppliers?from=2026-01-01&to=2026-01-31&limit=20`

Returns supplier invoice value, supplier return credits, net purchase value, payments made in the period, order count, average delivery days and accepted quantity percentage.

## Purchase planning

`GET /api/v1/business-insights/purchase-plan?salesLookbackDays=30&targetCoverageDays=14&limit=100`

Returns current quantity, recent sold quantity, average daily demand, reorder level, suggested order quantity, latest known supplier and historical landed cost per base unit.

## Validation

- Customer and supplier date ranges are required and cannot exceed three years.
- Purchase lookback must be 7–365 days.
- Target coverage must be 1–180 days.
- Result limits must be 1–100.
- All data is restricted to the active shop.
