# Phase 6 API Examples

All routes require a valid bearer access token and an active shop context unless otherwise noted.

## Create supplier

`POST /api/v1/procurement/suppliers`

```json
{
  "name": "Hyderabad Wholesale Traders",
  "contactPerson": "Ravi",
  "phone": "+919876543210",
  "email": "orders@example.com",
  "address": "Hyderabad, Telangana",
  "gstin": "36ABCDE1234F1Z5",
  "notes": "Weekly delivery"
}
```

## Create purchase order

`POST /api/v1/procurement/purchase-orders`

```json
{
  "supplierId": "SUPPLIER_UUID",
  "expectedDate": "2027-01-05",
  "notes": "Weekly replenishment",
  "items": [
    {
      "skuId": "SKU_UUID",
      "unitCode": "CARTON",
      "quantity": 10,
      "quotedUnitPrice": 480
    }
  ]
}
```

The server reads the active unit conversion factor from the catalog and snapshots it
on the order item. A client cannot submit its own conversion factor.

## Place purchase order

`POST /api/v1/procurement/purchase-orders/{orderId}/place`

No request body is required.

## Receive a partial delivery

`POST /api/v1/procurement/purchase-orders/{orderId}/receipts`

```json
{
  "notes": "First delivery",
  "items": [
    {
      "purchaseOrderItemId": "PURCHASE_ORDER_ITEM_UUID",
      "acceptedQuantity": 7,
      "rejectedQuantity": 1,
      "rejectionReason": "Damaged outer carton"
    }
  ]
}
```

Accepted and rejected quantities both count toward the delivered quantity for the order.
Only accepted quantity is eligible for later inventory posting.

## Record supplier invoice

`POST /api/v1/procurement/purchase-invoices`

```json
{
  "supplierId": "SUPPLIER_UUID",
  "purchaseOrderId": "PURCHASE_ORDER_UUID",
  "supplierInvoiceNumber": "INV-2026-1001",
  "invoiceDate": "2026-12-25",
  "dueDate": "2027-01-24",
  "additionalCharges": 120,
  "notes": "Freight included",
  "items": [
    {
      "skuId": "SKU_UUID",
      "unitCode": "CARTON",
      "quantity": 5,
      "unitPrice": 480,
      "discountAmount": 100,
      "taxRate": 5,
      "taxAmount": 115,
      "taxRecoverable": true
    }
  ]
}
```

Tax amount is captured from the supplier's invoice. Recoverable tax is included in
the invoice payable but excluded from the inventory landed cost.

## Record supplier payment

`POST /api/v1/procurement/suppliers/{supplierId}/payments`

```json
{
  "paymentDate": "2026-12-25",
  "paymentMethod": "UPI",
  "amount": 1500,
  "referenceNumber": "UPI-REF-123",
  "notes": "Part payment",
  "allocations": [
    {
      "purchaseInvoiceId": "PURCHASE_INVOICE_UUID",
      "amount": 1000
    }
  ]
}
```

The remaining 500 is retained as an unallocated supplier advance.

## Record supplier return

`POST /api/v1/procurement/purchase-invoices/{invoiceId}/returns`

```json
{
  "returnDate": "2026-12-26",
  "reasonCode": "DAMAGED",
  "reason": "Damaged during delivery",
  "items": [
    {
      "purchaseInvoiceItemId": "PURCHASE_INVOICE_ITEM_UUID",
      "quantity": 1
    }
  ]
}
```

The return creates supplier credit. Physical stock deduction is a Phase 7 operation.

## Supplier balance

`GET /api/v1/procurement/suppliers/{supplierId}/balance`

Returns invoiced amount, allocated payments, outstanding payable, unallocated advances
and supplier credit balance.

## Compare supplier landed cost

`GET /api/v1/procurement/price-comparison?skuId={skuId}`

Returns historical landed cost per base unit, ordered from lowest to highest.
