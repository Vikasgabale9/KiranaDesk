# Phase 13 verification checklist

1. Create two shops with separate customers, suppliers, SKUs and transactions. Confirm each report only returns the active shop's records.
2. Create customer invoices and a customer return in the requested date window. Confirm net sales subtract return credits and current outstanding reflects the customer ledger.
3. Create purchase invoices, supplier returns and supplier payments. Confirm the supplier summary reports each category independently.
4. Create purchase orders with multiple goods receipts. Confirm order quantities are not duplicated by receipt joins and delivery duration uses the latest receipt date.
5. Record sales and accepted returns for a SKU. Confirm demand is reduced by accepted returned quantity.
6. Configure a reorder level and set stock below the target coverage requirement. Confirm the recommendation is the greater of coverage demand and reorder level, less current stock.
7. Confirm a SKU with no sales and no reorder level is not recommended.
8. Confirm STAFF cannot access any business-insight endpoint.
9. Confirm date ranges, limits and planning windows outside allowed bounds are rejected.
10. Run the full application build and PostgreSQL-backed integration suite against a clean database. This checklist is not evidence that those steps have already passed.
