-- Reporting access paths; indexes are shop-scoped to preserve tenant isolation and reduce scan cost.
CREATE INDEX idx_sales_returns_shop_date ON sales_returns(shop_id, return_date DESC);
CREATE INDEX idx_sales_items_shop_invoice ON sales_invoice_items(shop_id, sales_invoice_id);
CREATE INDEX idx_expenses_shop_category_date ON expenses(shop_id, category_id, expense_date DESC);
CREATE INDEX idx_cashbook_shop_date_account ON cashbook_entries(shop_id, entry_date DESC, account_id);
CREATE INDEX idx_inventory_balances_shop_value ON inventory_balances(shop_id, inventory_value DESC);
