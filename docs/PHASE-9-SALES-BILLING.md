# Phase 9 — Sales billing, payments and returns

## Included behavior
- Complete a sale against active shop SKUs with a stable idempotency key.
- Generate a sequential invoice number per shop and financial year.
- Snapshot item name/code, selling unit, conversion factor, price, discount, tax and FIFO cost of goods sold.
- Calculate inclusive and exclusive tax using each SKU's configured tax rate and tax-inclusive setting.
- Enforce the SKU's minimum selling price after line discount.
- Support full payment, partial payment and customer credit.
- Require a customer for any unpaid invoice balance and enforce the customer's configured credit limit.
- Record cash, bank, UPI, card and other payments.
- Deduct physical stock using FEFO batch selection and cost layers using FIFO costing.
- Preserve separate physical batch allocations and accounting cost allocations for each invoice line.
- Return customer goods through an inspection decision. Accepted quantity is restored to stock with the original batch expiry and original sale COGS basis; rejected quantity is not restocked or credited.
- Apply accepted return credit to the original sale charge where one exists. Any excess remains customer store credit in the customer ledger.
- Reflect later customer repayments and return credits in the invoice's current due amount.
- Scope every read and mutation to the authenticated active shop.

## Billing rules
- A duplicate idempotency key with the same request fingerprint returns the already-created invoice rather than deducting stock twice. Reusing the key with a different payload is rejected.
- A SKU can appear only once on a single invoice.
- Negative stock is blocked.
- Invoice completion is transactional: invoice, lines, stock, payment and customer charge either all commit or all roll back.
- A sale with a balance due must have a customer selected.
- A sale return requires a customer-linked invoice because this phase issues store credit rather than cash refunds.
- Return credit is calculated only for accepted quantity. Rejected quantity receives no credit.
- The invoice's original commercial details are immutable. Current outstanding is calculated from linked customer repayments and accepted return credits.

## API
- `POST /api/v1/sales/invoices`
- `GET /api/v1/sales/invoices?from=2026-12-01&to=2026-12-31`
- `GET /api/v1/sales/invoices/{invoiceId}`
- `POST /api/v1/sales/invoices/{invoiceId}/returns`

## Tax behavior
For tax-inclusive prices, tax is extracted from the discounted amount. For tax-exclusive prices, tax is added to the discounted amount. This is a simple billing calculation, not a complete statutory GST return or e-invoicing implementation. Confirm tax setup with an accountant before using the output for statutory filings.

## Returns and store credit
This phase records customer return credit, not a cash refund. If a return credit offsets an existing sale charge, the charge outstanding is reduced. Excess credit remains on the customer's account as store credit. Accepted goods are restored in a new traceable batch with the original expiry date and cost basis.

## Known boundary
This phase does not include printed invoice/PDF generation, barcode scanning UI, cash drawer integration, payment gateway settlement, statutory GST reporting, or cash refunds. It also does not provide a cashier frontend. Those are separate deliverables.
