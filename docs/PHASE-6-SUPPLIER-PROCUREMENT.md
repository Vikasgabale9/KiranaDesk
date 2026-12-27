# Phase 6 — Supplier and Procurement Management

## Scope

This phase implements supplier directory records, purchase orders, partial receiving,
supplier invoices, supplier payments, supplier returns, supplier balances and supplier
price comparison.

## Business lifecycle

1. Create or select an active supplier.
2. Create a draft purchase order with active SKUs and valid active unit conversions.
3. Place the purchase order.
4. Receive goods in one or more partial receipts.
5. Record accepted and rejected quantities separately.
6. Record the supplier invoice independently, optionally linking it to the purchase order.
7. Allocate supplier payments to one or more invoices.
8. Keep unallocated payment amounts as supplier advances.
9. Record supplier returns against original invoice lines and create supplier credits.
10. Compare supplier prices using landed cost per SKU base unit.

## Purchase order statuses

- `DRAFT`: created but not yet sent/placed.
- `ORDERED`: placed and awaiting receipt.
- `PARTIALLY_RECEIVED`: at least one receipt recorded, with remaining quantity.
- `RECEIVED`: accepted quantity fulfills the ordered quantity. Rejected quantity remains separately visible and does not fulfill the order.
- `CANCELLED`: remaining order quantity will not be received.

A purchase order does not create inventory. The order item stores the conversion factor
at order time. Receipt quantity is entered in the same unit as the order line.

## Goods receiving

Each receipt line stores accepted quantity, rejected quantity and rejection reason.
Only accepted quantity reduces the remaining order quantity. Rejected goods remain outstanding for replacement. The total physically delivered in one receipt line (accepted plus rejected) cannot exceed the current accepted-quantity shortfall; rejected quantities are tracked independently and do not fulfill the order.
The purchase order row and affected order item rows are locked during receipt posting to
prevent concurrent over-receiving.

Accepted receipt quantities are staged for Phase 7 inventory posting. This phase does not
increase stock on hand.

## Supplier invoices

Supplier invoice numbers are optional. If supplied, they are unique per supplier and shop.
Invoice lines snapshot SKU code/name, linked purchase-order line when present, purchase unit, conversion factor, quantities, unit
price, discounts, tax and tax recoverability.

Invoice total:
`subtotal - discounts + additional charges + tax`

Landed cost:
`gross - discount + allocated additional charges + non-recoverable tax`

Recoverable tax remains part of the supplier payable but is excluded from landed cost.
Additional charges are allocated proportionally by discounted line amount. Exact rounding
remainder is assigned to the last positive-weight line.

## Payments and advances

A supplier payment has a positive amount and method (`CASH`, `BANK`, `UPI`, `CHEQUE`,
`OTHER`). Allocations are stored in a separate table. A payment may be allocated across
multiple invoices. Allocations must belong to the selected supplier and cannot exceed
each invoice's remaining payable after previous payments and supplier returns.

Unallocated payment amount is retained as a supplier advance.

## Supplier returns and credits

A return must reference an invoice and its invoice lines. The cumulative returned quantity
cannot exceed the original invoice quantity. The return credit is calculated proportionally
from original line gross amount, discount and tax. Additional invoice freight is not
automatically credited. Supplier credits reduce outstanding payable; any excess is shown
as supplier credit balance.

This phase records supplier return and credit. Physical inventory deduction is performed
in Phase 7.

## Access control

Owner and manager can create and modify purchasing and financial procurement records.
Staff can read supplier directory records only. Purchase prices, invoice amounts, supplier
payments, balances and supplier landed-cost comparisons are restricted to owner/manager.

## Data integrity

- All records carry `shop_id`.
- Foreign keys enforce shop-consistent supplier, SKU, purchase order, receipt, invoice,
  payment and return references.
- Database numeric types are used for quantities and money.
- Purchase order receiving is transactionally locked.
- Payment allocations lock invoices before checking outstanding amounts.
- Returns lock the invoice and invoice line before checking cumulative returned quantity.
- Important changes are recorded in the audit log.
- No procurement operation mutates inventory in this phase.

## Deliberate exclusions

No stock ledger posting, stock valuation, supplier bank reconciliation, GST filing,
purchase invoice OCR, supplier email integration or automatic supplier ordering.
