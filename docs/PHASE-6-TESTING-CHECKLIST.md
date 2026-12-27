# Phase 6 Testing Checklist

## Supplier directory
- [ ] Create a supplier.
- [ ] Reject blank supplier name.
- [ ] Reject malformed email and GSTIN.
- [ ] Reject duplicate active supplier phone within one shop.
- [ ] Update supplier.
- [ ] Archive supplier with no open commitments.
- [ ] Prevent archive with outstanding payable, advance or open order.
- [ ] Confirm another shop cannot read the supplier.

## Purchase orders
- [ ] Create draft purchase order.
- [ ] Reject inactive or foreign-shop SKU.
- [ ] Reject unsupported unit code.
- [ ] Confirm conversion factor is snapshotted.
- [ ] Place draft order.
- [ ] Reject receiving before placement.
- [ ] Cancel an order.
- [ ] Prevent cancellation of fully received order.
- [ ] Confirm purchase order creation does not change inventory.

## Goods receiving
- [ ] Receive a full delivery.
- [ ] Receive partial deliveries.
- [ ] Record accepted and rejected quantities.
- [ ] Require rejection reason for rejected goods.
- [ ] Reject a receipt line whose accepted plus rejected quantity exceeds the current outstanding quantity; verify rejected quantities do not reduce the accepted-quantity shortfall.
- [ ] Reject an item from another purchase order.
- [ ] Verify status transitions to PARTIALLY_RECEIVED and RECEIVED.
- [ ] Verify simultaneous receipts cannot over-receive.
- [ ] Confirm no inventory quantity is changed in Phase 6.

## Purchase invoices
- [ ] Record invoice without supplier invoice number.
- [ ] Reject duplicate supplier invoice number when provided.
- [ ] Link invoice to matching supplier purchase order.
- [ ] Reject supplier mismatch.
- [ ] Reject SKU not present on linked order.
- [ ] Validate invoice and due dates.
- [ ] Verify discounts cannot exceed line gross amount.
- [ ] Verify additional charges allocate to line values and sum exactly.
- [ ] Verify recoverable tax is excluded from landed cost.
- [ ] Verify non-recoverable tax is included in landed cost.
- [ ] Verify base-unit landed cost is normalized correctly.

## Supplier payments
- [ ] Record payment with no allocations.
- [ ] Record partial invoice payment.
- [ ] Allocate one payment across multiple invoices.
- [ ] Reject allocation to another supplier's invoice.
- [ ] Reject allocation above outstanding payable.
- [ ] Verify overpayment remains an unallocated advance.
- [ ] Verify invoice payment status transitions.

## Supplier returns
- [ ] Record return against original invoice line.
- [ ] Reject return quantity above unreturned invoice quantity.
- [ ] Reject invoice line belonging to another invoice.
- [ ] Verify return credit reduces payable.
- [ ] Verify excess supplier credit is visible.
- [ ] Verify invoice settlement status reflects payments plus credits.
- [ ] Confirm physical stock is not changed in Phase 6.

## Security
- [ ] Staff can read supplier directory.
- [ ] Staff cannot create or modify suppliers.
- [ ] Staff cannot read purchase orders or financial procurement data.
- [ ] Owner/manager can perform allowed operations.
- [ ] All endpoints enforce active shop isolation.

## Runtime verification
- [ ] Apply all Flyway migrations to a clean database.
- [ ] Start application and verify health.
- [ ] Run unit tests.
- [ ] Run integration tests with PostgreSQL.
- [ ] Review logs for SQL and transaction errors.
