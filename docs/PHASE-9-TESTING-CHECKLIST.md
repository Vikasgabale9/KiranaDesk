# Phase 9 verification checklist

1. Create a customer and ensure at least one SKU has stock, a configured selling unit, selling price, tax rate and tax-inclusive setting.
2. Complete a fully paid sale. Confirm an invoice number is generated, stock decreases, and a payment is recorded.
3. Repeat the same request with the same idempotency key. Confirm the same invoice is returned and stock is not deducted twice.
4. Complete a partially paid sale for a customer. Confirm the unpaid balance creates a customer charge.
5. Try an unpaid sale without a customer. Confirm rejection.
6. Try to exceed the customer's credit limit. Confirm rejection and transaction rollback.
7. Try to sell more than available stock. Confirm rejection and no invoice or partial stock mutation.
8. Configure multiple batches with different expiry dates. Confirm the earliest-expiring batch is consumed first.
9. Configure multiple FIFO cost layers. Confirm COGS uses the oldest remaining cost layers, independently of physical batch selection.
10. Test tax-inclusive and tax-exclusive SKU prices and verify the invoice totals.
11. Attempt a line discount that breaches the SKU minimum selling price. Confirm rejection.
12. Create a return with accepted and rejected quantities. Confirm only accepted quantity is credited and restocked.
13. Confirm returned stock retains the original batch expiry date and original sale cost basis.
14. Try to return more than the remaining unreturned sold quantity. Confirm rejection.
15. Repay a sale's customer charge through the customer payment endpoint. Confirm invoice current due decreases.
16. Confirm store credit above the original unpaid amount remains as a customer credit balance.
17. Use another shop context and confirm invoices, payments, stock and customer balances are isolated.
18. Confirm migration validation and all integration tests pass in a disposable PostgreSQL environment.

Full application build, PostgreSQL-backed integration tests and runtime verification have not been executed in this packaging environment.
