# Phase 8 — Customer directory, credit and repayments

## Included
- Customer creation, search, update and archive.
- Optional unique active phone number within a shop.
- Optional customer credit limit.
- Manual credit charges, which later sales invoices can reference through the charge reference fields.
- Partial customer payments.
- One payment can be allocated across multiple credit charges.
- Unallocated overpayments remain customer credit and are not discarded.
- Customer ledger records debit and credit entries and returns a running balance.
- Charge and payment histories.
- Append-only customer ledger enforced by a database trigger.
- Shop ownership is enforced for every customer, charge, payment, allocation and ledger record.
- Owner/manager permissions for customer and credit operations; owner-only archival.

## Balance rules
`Outstanding = total debit entries - total credit entries`.
Positive outstanding means the customer owes the shop. Negative outstanding means the shop holds net customer credit.
`Unallocated credit = customer payments - payment allocations`.
The configured credit limit is checked against positive outstanding before a new charge is recorded.
A customer cannot be archived while any net outstanding or unallocated payment credit remains.

## API
- `GET /api/v1/customers?q=...`
- `POST /api/v1/customers`
- `GET /api/v1/customers/{customerId}`
- `PUT /api/v1/customers/{customerId}`
- `DELETE /api/v1/customers/{customerId}`
- `POST /api/v1/customers/{customerId}/charges`
- `POST /api/v1/customers/{customerId}/payments`
- `GET /api/v1/customers/{customerId}/balance`
- `GET /api/v1/customers/{customerId}/charges`
- `GET /api/v1/customers/{customerId}/payments`
- `GET /api/v1/customers/{customerId}/ledger`

## Important boundary
The billing and sales invoice workflow has not yet been implemented. This phase provides the customer charge and repayment ledger foundation. Later sales functionality should create linked customer charges inside the same database transaction as invoice completion. Do not treat this manual charge endpoint as a completed billing workflow.
