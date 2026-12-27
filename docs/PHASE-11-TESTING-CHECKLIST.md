# Phase 11 verification checklist

1. Start the application against a clean PostgreSQL database and confirm all nine migrations complete.
2. Register or sign in as a shop owner and open the active shop.
3. Create a completed sale with tax and discount, then record a customer-linked accepted return.
4. Record an expense with an expense date in the report period and a payment on a different date.
5. Open the dashboard for that date range. Confirm sales/return values, expense-date reporting, cashbook movement and current stock valuation appear separately.
6. Open the profit-and-loss report. Confirm discounts, net tax, accepted return credits, COGS, operating expenses and net operating result are present.
7. Open the daily trend and confirm days without transactions still appear with zero values.
8. Open top products and confirm accepted returns reduce net sales and returned COGS.
9. Open expense breakdown and confirm categories with zero spending remain visible.
10. Sign in as staff and confirm report endpoints are denied. Switch to another shop and confirm no data from the first shop appears.
11. Try a reversed date range, a range longer than five years, and a future end date; each must be rejected.

The integration test suite checks the migration version, table baseline and reporting indexes. The checklist above requires a real PostgreSQL-backed runtime test; it has not been executed in this generation environment.
