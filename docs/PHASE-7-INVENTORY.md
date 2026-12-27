# Phase 7 — Inventory and Stock Management

## Delivered behavior
- Auditable opening stock creates a physical batch, FIFO cost layer, movement, and refreshed balance.
- Accepted goods receipts can be posted once. A matching purchase invoice line is required to provide landed cost.
- Each accepted receipt line requires an explicit batch date/expiry detail. Expiry is optional.
- Stock increases and decreases are append-only movements. A database trigger blocks update/delete of movement history.
- Stock reductions select physical batches FEFO (earliest expiry first, non-expiring batches last).
- Cost consumption is independent and selects accounting layers FIFO.
- Manual stock increases create a new batch and cost layer. Manual reductions cannot exceed available stock.
- Supplier return stock reduction happens only when the supplier dispatch is posted, not when the credit note is merely recorded.
- Balance, batch, movement, and reconciliation reads are shop-scoped.

## Important separation
FEFO determines which physical batch is picked. FIFO determines the accounting cost assigned to the quantity consumed. They are intentionally separate.

## API
- `POST /api/v1/inventory/opening-stock`
- `POST /api/v1/inventory/adjustments`
- `POST /api/v1/inventory/receipts/post`
- `POST /api/v1/inventory/purchase-returns/post`
- `GET /api/v1/inventory/balances`
- `GET /api/v1/inventory/skus/{skuId}/batches`
- `GET /api/v1/inventory/movements?skuId=...`
- `GET /api/v1/inventory/reconciliation`

## Posting rules
1. Create and accept a supplier goods receipt using the procurement workflow.
2. Create a supplier invoice linked to that purchase order. Each accepted SKU needs a linked invoice line with landed cost.
3. Post the goods receipt once, providing a received date and optional expiry/batch number for each accepted purchase-order line.
4. To dispatch a supplier return, provide the exact base quantity and batch from which the goods are leaving.
5. Review reconciliation. Balance quantity, physical batch quantity, and FIFO cost-layer quantity must match.

## Known boundary
This phase does not implement sales consumption, sale returns, stock reservation, barcode scanning, or a UI. Those depend on later sales and frontend phases. Return-restocking after customer inspection is also not implemented here.
