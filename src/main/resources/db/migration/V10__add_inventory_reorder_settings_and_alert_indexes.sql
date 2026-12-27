CREATE TABLE inventory_reorder_settings (
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    reorder_level NUMERIC(20,6) NOT NULL DEFAULT 0,
    updated_by_user_id UUID NOT NULL REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_inventory_reorder_settings PRIMARY KEY (shop_id, sku_id),
    CONSTRAINT fk_inventory_reorder_settings_sku FOREIGN KEY (shop_id, sku_id)
        REFERENCES skus(shop_id, id),
    CONSTRAINT chk_inventory_reorder_level CHECK (reorder_level >= 0)
);

CREATE INDEX idx_inventory_batches_expiry_alert
    ON inventory_batches(shop_id, expiry_date, sku_id)
    WHERE remaining_quantity > 0 AND expiry_date IS NOT NULL;

CREATE INDEX idx_sales_invoices_shop_date
    ON sales_invoices(shop_id, invoice_date DESC);

CREATE INDEX idx_sales_invoice_items_shop_sku
    ON sales_invoice_items(shop_id, sku_id, sales_invoice_id);
