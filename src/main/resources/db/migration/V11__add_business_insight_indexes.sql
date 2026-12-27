-- Phase 13: indexes supporting customer, supplier and purchase-planning insights.
CREATE INDEX IF NOT EXISTS idx_sales_invoices_shop_customer_date_status
    ON sales_invoices(shop_id, customer_id, invoice_date DESC, status);
CREATE INDEX IF NOT EXISTS idx_sales_returns_shop_date_invoice
    ON sales_returns(shop_id, return_date DESC, sales_invoice_id);
CREATE INDEX IF NOT EXISTS idx_customer_ledger_shop_customer
    ON customer_ledger_entries(shop_id, customer_id);
CREATE INDEX IF NOT EXISTS idx_purchase_invoices_shop_date_supplier
    ON purchase_invoices(shop_id, invoice_date DESC, supplier_id);
CREATE INDEX IF NOT EXISTS idx_purchase_returns_shop_date_supplier
    ON purchase_returns(shop_id, return_date DESC, supplier_id);
CREATE INDEX IF NOT EXISTS idx_supplier_payments_shop_date_supplier
    ON supplier_payments(shop_id, payment_date DESC, supplier_id);
CREATE INDEX IF NOT EXISTS idx_purchase_orders_shop_created_supplier
    ON purchase_orders(shop_id, created_at DESC, supplier_id);
CREATE INDEX IF NOT EXISTS idx_goods_receipts_shop_order_received
    ON goods_receipts(shop_id, purchase_order_id, received_at DESC);
CREATE INDEX IF NOT EXISTS idx_sales_items_shop_invoice_sku
    ON sales_invoice_items(shop_id, sales_invoice_id, sku_id);
