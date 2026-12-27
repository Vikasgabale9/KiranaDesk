# Phase 13 — Business Insights

## Scope

This phase adds read-only customer purchase insights, supplier performance metrics and demand-based purchase recommendations. It does not create purchase orders or modify inventory.

## APIs

- `GET /api/v1/business-insights/customers?from=YYYY-MM-DD&to=YYYY-MM-DD&limit=20`
- `GET /api/v1/business-insights/suppliers?from=YYYY-MM-DD&to=YYYY-MM-DD&limit=20`
- `GET /api/v1/business-insights/purchase-plan?salesLookbackDays=30&targetCoverageDays=14&limit=100`

All endpoints require OWNER or MANAGER access and use the authenticated active shop.

## Customer insights

Ranks customers by net sales in the selected period, subtracting customer return credits. Includes invoice count, discounts, outstanding customer ledger balance and last purchase date. Outstanding balance is current, not a historical as-of balance.

## Supplier performance

Shows invoiced value, supplier return credits, net purchase value, payments, order count, average delivery duration and accepted-versus-ordered quantity percentage. Payment totals are payments made in the selected period, not necessarily allocations to invoices issued in that period.

## Purchase plan

Calculates average daily sales over a configurable lookback period and recommends enough stock for the target coverage period, but never less than the configured reorder level. It displays the latest supplier and landed cost known for each SKU. It is a planning estimate, not an automatic reorder or a guaranteed cheapest-supplier recommendation.

## Important limitations

- Forecasting is a simple historical average; seasonality, promotions and supplier lead-time variability are not modelled.
- Latest supplier cost is not a live quote and is not guaranteed to be the lowest available price.
- Purchase recommendations do not generate purchase orders.
- All values are based on recorded transactions; inaccurate source records produce inaccurate insights.
