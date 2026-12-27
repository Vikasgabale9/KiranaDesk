-- Sales documents, payments, stock allocations and customer credits.
ALTER TABLE stock_movements DROP CONSTRAINT chk_stock_movements_type;
ALTER TABLE stock_movements ADD CONSTRAINT chk_stock_movements_type
    CHECK (movement_type IN ('OPENING','PURCHASE_RECEIPT','PURCHASE_RETURN','ADJUSTMENT_IN','ADJUSTMENT_OUT','REVERSAL','SALE','SALE_RETURN'));

CREATE TABLE sales_invoice_sequences (
    shop_id UUID NOT NULL REFERENCES shops(id),
    financial_year VARCHAR(9) NOT NULL,
    last_number BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (shop_id,financial_year),
    CONSTRAINT chk_sales_invoice_sequence CHECK (last_number >= 0)
);

CREATE TABLE sales_invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    invoice_number VARCHAR(40) NOT NULL,
    financial_year VARCHAR(9) NOT NULL,
    customer_id UUID,
    invoice_date DATE NOT NULL,
    subtotal NUMERIC(19,4) NOT NULL,
    discount_total NUMERIC(19,4) NOT NULL,
    tax_total NUMERIC(19,4) NOT NULL,
    total_amount NUMERIC(19,4) NOT NULL,
    paid_amount NUMERIC(19,4) NOT NULL DEFAULT 0,
    due_amount NUMERIC(19,4) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    notes VARCHAR(500),
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sales_invoices_customer FOREIGN KEY (shop_id,customer_id) REFERENCES customers(shop_id,id),
    CONSTRAINT chk_sales_invoice_amounts CHECK (
      subtotal >= 0 AND discount_total >= 0 AND tax_total >= 0 AND total_amount >= 0
      AND paid_amount >= 0 AND due_amount >= 0
      AND paid_amount + due_amount = total_amount
    ),
    CONSTRAINT chk_sales_invoice_status CHECK (status IN ('PAID','PARTIALLY_PAID','CREDIT','RETURNED')),
    CONSTRAINT uq_sales_invoice_shop_id UNIQUE (shop_id,id),
    CONSTRAINT uq_sales_invoice_number UNIQUE (shop_id,invoice_number),
    CONSTRAINT uq_sales_invoice_idempotency UNIQUE (shop_id,idempotency_key)
);
CREATE INDEX idx_sales_invoices_customer_date ON sales_invoices(shop_id,customer_id,invoice_date DESC);
CREATE INDEX idx_sales_invoices_date ON sales_invoices(shop_id,invoice_date DESC);

CREATE TABLE sales_invoice_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_invoice_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    sku_code_snapshot VARCHAR(64) NOT NULL,
    sku_name_snapshot VARCHAR(160) NOT NULL,
    unit_code VARCHAR(12) NOT NULL,
    conversion_to_base NUMERIC(20,6) NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    base_quantity NUMERIC(20,6) NOT NULL,
    unit_price NUMERIC(19,4) NOT NULL,
    gross_amount NUMERIC(19,4) NOT NULL,
    discount_amount NUMERIC(19,4) NOT NULL,
    tax_rate NUMERIC(5,2) NOT NULL,
    tax_amount NUMERIC(19,4) NOT NULL,
    line_total NUMERIC(19,4) NOT NULL,
    cogs_total NUMERIC(19,4) NOT NULL,
    cogs_per_base_unit NUMERIC(20,8) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sales_invoice_items_invoice FOREIGN KEY (shop_id,sales_invoice_id) REFERENCES sales_invoices(shop_id,id),
    CONSTRAINT fk_sales_invoice_items_sku FOREIGN KEY (shop_id,sku_id) REFERENCES skus(shop_id,id),
    CONSTRAINT chk_sales_invoice_items_qty CHECK (quantity > 0 AND base_quantity > 0 AND conversion_to_base > 0),
    CONSTRAINT chk_sales_invoice_items_amount CHECK (
      unit_price >= 0 AND gross_amount >= 0 AND discount_amount >= 0 AND discount_amount <= gross_amount
      AND tax_rate >= 0 AND tax_rate <= 100 AND tax_amount >= 0 AND line_total >= 0
      AND cogs_total >= 0 AND cogs_per_base_unit >= 0
    ),
    CONSTRAINT uq_sales_invoice_items_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_sales_invoice_items_sku ON sales_invoice_items(shop_id,sku_id,created_at DESC);

CREATE TABLE sale_line_batch_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_invoice_item_id UUID NOT NULL,
    batch_id UUID NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sale_batch_alloc_item FOREIGN KEY (shop_id,sales_invoice_item_id) REFERENCES sales_invoice_items(shop_id,id),
    CONSTRAINT fk_sale_batch_alloc_batch FOREIGN KEY (shop_id,batch_id) REFERENCES inventory_batches(shop_id,id),
    CONSTRAINT chk_sale_batch_alloc_qty CHECK (quantity > 0)
);
CREATE TABLE sale_line_cost_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_invoice_item_id UUID NOT NULL,
    cost_layer_id UUID NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    unit_cost NUMERIC(20,8) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sale_cost_alloc_item FOREIGN KEY (shop_id,sales_invoice_item_id) REFERENCES sales_invoice_items(shop_id,id),
    CONSTRAINT fk_sale_cost_alloc_layer FOREIGN KEY (shop_id,cost_layer_id) REFERENCES inventory_cost_layers(shop_id,id),
    CONSTRAINT chk_sale_cost_alloc_qty CHECK (quantity > 0 AND unit_cost >= 0)
);

CREATE TABLE sales_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_invoice_id UUID NOT NULL,
    payment_number VARCHAR(40) NOT NULL,
    payment_date DATE NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    reference_number VARCHAR(100),
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sales_payments_invoice FOREIGN KEY (shop_id,sales_invoice_id) REFERENCES sales_invoices(shop_id,id),
    CONSTRAINT chk_sales_payments_method CHECK (payment_method IN ('CASH','BANK','UPI','CARD','OTHER')),
    CONSTRAINT chk_sales_payments_amount CHECK (amount > 0),
    CONSTRAINT uq_sales_payments_shop_id UNIQUE (shop_id,id),
    CONSTRAINT uq_sales_payments_number UNIQUE (shop_id,payment_number)
);
CREATE INDEX idx_sales_payments_invoice ON sales_payments(shop_id,sales_invoice_id,payment_date DESC);

CREATE TABLE sales_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_invoice_id UUID NOT NULL,
    return_number VARCHAR(40) NOT NULL,
    return_date DATE NOT NULL,
    reason_code VARCHAR(24) NOT NULL,
    reason VARCHAR(500),
    credit_amount NUMERIC(19,4) NOT NULL,
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sales_returns_invoice FOREIGN KEY (shop_id,sales_invoice_id) REFERENCES sales_invoices(shop_id,id),
    CONSTRAINT chk_sales_returns_amount CHECK (credit_amount > 0),
    CONSTRAINT chk_sales_returns_reason CHECK (reason_code IN ('DAMAGED','WRONG_ITEM','QUALITY_ISSUE','CUSTOMER_CHANGED_MIND','OTHER')),
    CONSTRAINT uq_sales_returns_shop_id UNIQUE (shop_id,id),
    CONSTRAINT uq_sales_returns_number UNIQUE (shop_id,return_number)
);
CREATE TABLE sales_return_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_return_id UUID NOT NULL,
    sales_invoice_item_id UUID NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    accepted_quantity NUMERIC(20,6) NOT NULL,
    rejected_quantity NUMERIC(20,6) NOT NULL,
    credit_amount NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sales_return_items_return FOREIGN KEY (shop_id,sales_return_id) REFERENCES sales_returns(shop_id,id),
    CONSTRAINT fk_sales_return_items_invoice_item FOREIGN KEY (shop_id,sales_invoice_item_id) REFERENCES sales_invoice_items(shop_id,id),
    CONSTRAINT chk_sales_return_items_qty CHECK (quantity > 0 AND accepted_quantity >= 0 AND rejected_quantity >= 0 AND accepted_quantity + rejected_quantity = quantity),
    CONSTRAINT chk_sales_return_items_credit CHECK (credit_amount > 0),
    CONSTRAINT uq_sales_return_items_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_sales_return_items_invoice_line ON sales_return_items(shop_id,sales_invoice_item_id);

CREATE TABLE sales_return_restock_postings (
    shop_id UUID NOT NULL,
    sales_return_id UUID NOT NULL,
    posted_by_user_id UUID NOT NULL REFERENCES users(id),
    posted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (shop_id,sales_return_id),
    CONSTRAINT fk_sales_return_restock_return FOREIGN KEY (shop_id,sales_return_id) REFERENCES sales_returns(shop_id,id)
);


CREATE TABLE sales_return_batch_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sales_return_item_id UUID NOT NULL,
    source_sale_batch_id UUID NOT NULL,
    restock_batch_id UUID NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sales_return_batch_item FOREIGN KEY (shop_id,sales_return_item_id) REFERENCES sales_return_items(shop_id,id),
    CONSTRAINT fk_sales_return_batch_source FOREIGN KEY (shop_id,source_sale_batch_id) REFERENCES inventory_batches(shop_id,id),
    CONSTRAINT fk_sales_return_batch_restock FOREIGN KEY (shop_id,restock_batch_id) REFERENCES inventory_batches(shop_id,id),
    CONSTRAINT chk_sales_return_batch_qty CHECK (quantity > 0)
);


CREATE TABLE customer_charge_credits (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    customer_charge_id UUID NOT NULL,
    sales_return_id UUID NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_customer_charge_credits_charge FOREIGN KEY (shop_id,customer_charge_id)
        REFERENCES customer_charges(shop_id,id),
    CONSTRAINT fk_customer_charge_credits_return FOREIGN KEY (shop_id,sales_return_id)
        REFERENCES sales_returns(shop_id,id),
    CONSTRAINT chk_customer_charge_credits_amount CHECK (amount > 0),
    CONSTRAINT uq_customer_charge_credits_return UNIQUE (shop_id,sales_return_id)
);
CREATE INDEX idx_customer_charge_credits_charge ON customer_charge_credits(shop_id,customer_charge_id);

CREATE FUNCTION prevent_sales_document_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Completed sales documents are immutable; create a return or correction';
END;
$$ LANGUAGE plpgsql;
CREATE TRIGGER trg_sales_invoices_immutable
    BEFORE UPDATE OR DELETE ON sales_invoices
    FOR EACH ROW EXECUTE FUNCTION prevent_sales_document_mutation();
