# Phase 8 verification checklist

1. Create a customer and confirm it appears in customer search.
2. Attempt to create another active customer with the same normalized phone in the same shop. Confirm rejection.
3. Create a customer charge and confirm outstanding increases.
4. Set a credit limit and attempt a charge above the remaining limit. Confirm rejection without a ledger entry.
5. Record a partial payment allocated to one charge. Confirm the charge outstanding decreases.
6. Record one payment allocated across multiple charges. Confirm each charge is reduced by its allocation.
7. Record a payment with no allocations. Confirm the full amount appears as unallocated customer credit.
8. Attempt an allocation greater than the charge outstanding or payment amount. Confirm rejection and transaction rollback.
9. Confirm the ledger running balance equals total debit less total credit.
10. Attempt to archive a customer with outstanding or unallocated credit. Confirm rejection.
11. Confirm another shop cannot read or mutate this customer's records.
12. Confirm database update/delete of customer ledger rows is rejected by the immutability trigger.

Run the complete application and PostgreSQL-backed test suite in a development environment before production use.
