# Phase 12 — Inventory insights and alerts

## Included behavior

- Shop-scoped reorder levels can be configured for active SKUs.
- Low-stock alerts list SKUs whose on-hand quantity is at or below their configured reorder level.
- Expiry alerts include expired batches and batches expiring within a configurable window. Only positive remaining quantities are reported.
- Slow-moving insights list active SKUs with positive stock and no sale, or no sale within the selected inactivity window.
- Summary endpoint returns counts for low stock, expiring/expired batches and slow-moving SKUs.
- All insight endpoints require OWNER or MANAGER access and an active shop context.

## API

- `GET /api/v1/inventory/insights/summary?expiryDays=30&inactiveDays=60`
- `GET /api/v1/inventory/insights/low-stock`
- `GET /api/v1/inventory/insights/expiry?days=30`
- `GET /api/v1/inventory/insights/slow-moving?inactiveDays=60`
- `PUT /api/v1/inventory/insights/sku/{skuId}/reorder-level`

Request body:

```json
{"reorderLevel": 12}
```

Reorder level zero disables the low-stock alert for that SKU. Expiry window accepts 1–365 days. Inactivity window accepts 1–730 days.

## Rules and limitations

- Alerts do not automatically create purchase orders or modify inventory.
- Reorder levels are per shop and SKU.
- Expiry is based on the physical batch expiry date and remaining quantity.
- Slow-moving is a simple last-sale rule; it does not yet account for seasonal demand, gross margin, or supplier lead time.
- Recent sold quantity is a directional indicator and uses the invoice line quantity as recorded, not a normalized cross-unit demand forecast.
- These endpoints are operational decision support, not an automated replenishment engine.

## Verification

The migration test expects schema version 10, 50 core tables and 19 selected indexes. The application build and PostgreSQL integration suite still need to be executed in the user's environment.
