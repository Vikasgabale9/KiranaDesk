# Phase 8 API examples

## Create a customer
`POST /api/v1/customers`
```json
{
  "name": "Ramesh Patil",
  "phone": "+919876543210",
  "email": "ramesh@example.com",
  "address": "Hyderabad",
  "notes": "Regular customer",
  "creditLimit": 5000
}
```

## Record a credit transaction
`POST /api/v1/customers/{customerId}/charges`
```json
{
  "chargeDate": "2026-12-25",
  "description": "Customer credit purchase reference",
  "amount": 1250,
  "referenceType": "MANUAL_CREDIT",
  "referenceId": null
}
```

## Receive a partial repayment and allocate across two charges
`POST /api/v1/customers/{customerId}/payments`
```json
{
  "paymentDate": "2026-12-25",
  "paymentMethod": "UPI",
  "amount": 1000,
  "referenceNumber": "UPI-REFERENCE-123",
  "notes": "Part payment",
  "allocations": [
    {
      "chargeId": "00000000-0000-0000-0000-000000000001",
      "amount": 600
    },
    {
      "chargeId": "00000000-0000-0000-0000-000000000002",
      "amount": 250
    }
  ]
}
```
The remaining 150 stays as unallocated customer credit.

## Review customer account
- `GET /api/v1/customers/{customerId}/balance`
- `GET /api/v1/customers/{customerId}/ledger`
- `GET /api/v1/customers/{customerId}/charges`
- `GET /api/v1/customers/{customerId}/payments`

The identifiers above are examples only. Use IDs returned by your own requests.
