# Phase 7 API examples

All requests require a valid signed-in user and active shop. Owner/manager permissions are required for stock mutations.

## Opening stock
`POST /api/v1/inventory/opening-stock`
```json
{
  "skuId": "00000000-0000-0000-0000-000000000001",
  "quantity": 25,
  "unitCost": 18.50,
  "expiryDate": "2027-08-31",
  "receivedDate": "2026-12-25",
  "batchNumber": "OPEN-DEC-25",
  "reason": "Opening physical count"
}
```

## Increase adjustment
`POST /api/v1/inventory/adjustments`
```json
{
  "skuId": "00000000-0000-0000-0000-000000000001",
  "quantity": 2,
  "unitCost": 18.50,
  "increase": true,
  "expiryDate": "2027-08-31",
  "batchNumber": "COUNT-CORRECTION",
  "reason": "Verified extra units during recount"
}
```

## Decrease adjustment
Use the same endpoint with `"increase": false`. The system rejects a decrease greater than the available quantity.

## Post accepted supplier receipt
`POST /api/v1/inventory/receipts/post`
```json
{
  "goodsReceiptId": "00000000-0000-0000-0000-000000000010",
  "batches": [
    {
      "purchaseOrderItemId": "00000000-0000-0000-0000-000000000011",
      "receivedDate": "2026-12-25",
      "expiryDate": "2027-06-30",
      "batchNumber": "SUPPLIER-BATCH-22"
    }
  ]
}
```

## Read balances and history
- `GET /api/v1/inventory/balances`
- `GET /api/v1/inventory/skus/{skuId}/batches`
- `GET /api/v1/inventory/movements`
- `GET /api/v1/inventory/reconciliation`

Use real identifiers from your own shop. The example identifiers are placeholders.
