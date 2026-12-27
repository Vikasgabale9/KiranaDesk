# Phase 9 API examples

All requests require a signed-in user with an active shop. Staff, managers and owners can create and read sales invoices and record returns.

## Complete a fully paid or partially paid sale
`POST /api/v1/sales/invoices`
```json
{
  "invoiceDate": "2026-12-25",
  "customerId": "00000000-0000-0000-0000-000000000001",
  "idempotencyKey": "pos-terminal-1-checkout-000045",
  "notes": "Counter sale",
  "paidAmount": 300,
  "paymentMethod": "UPI",
  "paymentReference": "UPI-REF-123",
  "items": [
    {
      "skuId": "00000000-0000-0000-0000-000000000010",
      "unitCode": "PCS",
      "quantity": 2,
      "discountAmount": 5
    },
    {
      "skuId": "00000000-0000-0000-0000-000000000011",
      "unitCode": "KG",
      "quantity": 1.5,
      "discountAmount": 0
    }
  ]
}
```
When `paidAmount` is below the invoice total, the remaining balance becomes customer credit and the customer is mandatory. Reusing the same idempotency key returns the original invoice.

## Create a customer return
`POST /api/v1/sales/invoices/{invoiceId}/returns`
```json
{
  "returnDate": "2026-12-25",
  "reasonCode": "QUALITY_ISSUE",
  "reason": "Customer reported damaged packaging",
  "items": [
    {
      "salesInvoiceItemId": "00000000-0000-0000-0000-000000000020",
      "quantity": 2,
      "acceptedQuantity": 1,
      "rejectedQuantity": 1
    }
  ]
}
```
Only accepted quantity receives store credit and returns to stock. Rejected quantity is recorded but is not credited or restocked.

## Read invoice and sales history
- `GET /api/v1/sales/invoices`
- `GET /api/v1/sales/invoices/{invoiceId}`

The identifiers are placeholders. Use values returned by your own shop's catalog and invoice requests.
