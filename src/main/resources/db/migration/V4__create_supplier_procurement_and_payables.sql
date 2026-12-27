-- Phase 6: supplier records, purchasing, receiving, invoices, price history and supplier payments.

CREATE TABLE suppliers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    name VARCHAR(160) NOT NULL,
    contact_person VARCHAR(120),
    phone VARCHAR(20),
    email VARCHAR(254),
    address VARCHAR(500),
    gstin VARCHAR(15),
    notes VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_suppliers_status CHECK (status IN ('ACTIVE','ARCHIVED')),
    CONSTRAINT chk_suppliers_gstin CHECK (gstin IS NULL OR gstin ~ '^[0-9A-Z]{15}$'),
    CONSTRAINT uq_suppliers_shop_id_id UNIQUE (shop_id, id)
);
CREATE INDEX idx_suppliers_shop_status_name ON suppliers(shop_id, status, lower(name));
CREATE UNIQUE INDEX uq_suppliers_active_phone
    ON suppliers(shop_id, phone) WHERE status = 'ACTIVE' AND phone IS NOT NULL;

CREATE TABLE purchase_orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    supplier_id UUID NOT NULL,
    order_number VARCHAR(40) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    ordered_at TIMESTAMPTZ,
    expected_date DATE,
    notes VARCHAR(1000),
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_purchase_orders_supplier FOREIGN KEY (shop_id, supplier_id)
        REFERENCES suppliers(shop_id, id),
    CONSTRAINT chk_purchase_orders_status CHECK
        (status IN ('DRAFT','ORDERED','PARTIALLY_RECEIVED','RECEIVED','CANCELLED')),
    CONSTRAINT uq_purchase_orders_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT uq_purchase_orders_shop_number UNIQUE (shop_id, order_number)
);
CREATE INDEX idx_purchase_orders_shop_supplier_date
    ON purchase_orders(shop_id, supplier_id, created_at DESC);

CREATE TABLE purchase_order_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    purchase_order_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    sku_code_snapshot VARCHAR(64) NOT NULL,
    sku_name_snapshot VARCHAR(160) NOT NULL,
    unit_code VARCHAR(12) NOT NULL,
    conversion_to_base NUMERIC(20,6) NOT NULL,
    ordered_quantity NUMERIC(20,6) NOT NULL,
    accepted_quantity NUMERIC(20,6) NOT NULL DEFAULT 0,
    rejected_quantity NUMERIC(20,6) NOT NULL DEFAULT 0,
    quoted_unit_price NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_po_items_order FOREIGN KEY (shop_id, purchase_order_id)
        REFERENCES purchase_orders(shop_id, id),
    CONSTRAINT fk_po_items_sku FOREIGN KEY (shop_id, sku_id)
        REFERENCES skus(shop_id, id),
    CONSTRAINT chk_po_items_conversion CHECK (conversion_to_base > 0),
    CONSTRAINT chk_po_items_ordered_qty CHECK (ordered_quantity > 0),
    CONSTRAINT chk_po_items_accepted_qty CHECK (accepted_quantity >= 0 AND accepted_quantity <= ordered_quantity),
    CONSTRAINT chk_po_items_rejected_qty CHECK (rejected_quantity >= 0),
    CONSTRAINT chk_po_items_price CHECK (quoted_unit_price >= 0),
    CONSTRAINT uq_po_items_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT uq_po_items_order_sku UNIQUE (shop_id, purchase_order_id, sku_id)
);
CREATE INDEX idx_po_items_order ON purchase_order_items(shop_id, purchase_order_id);
CREATE INDEX idx_po_items_sku ON purchase_order_items(shop_id, sku_id);

CREATE TABLE goods_receipts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    purchase_order_id UUID NOT NULL,
    receipt_number VARCHAR(40) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    notes VARCHAR(1000),
    received_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_goods_receipts_order FOREIGN KEY (shop_id, purchase_order_id)
        REFERENCES purchase_orders(shop_id, id),
    CONSTRAINT uq_goods_receipts_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT uq_goods_receipts_shop_number UNIQUE (shop_id, receipt_number)
);
CREATE INDEX idx_goods_receipts_order_date
    ON goods_receipts(shop_id, purchase_order_id, received_at DESC);

CREATE TABLE goods_receipt_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    goods_receipt_id UUID NOT NULL,
    purchase_order_item_id UUID NOT NULL,
    accepted_quantity NUMERIC(20,6) NOT NULL,
    rejected_quantity NUMERIC(20,6) NOT NULL DEFAULT 0,
    rejection_reason VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_receipt_items_receipt FOREIGN KEY (shop_id, goods_receipt_id)
        REFERENCES goods_receipts(shop_id, id),
    CONSTRAINT fk_receipt_items_order_item FOREIGN KEY (shop_id, purchase_order_item_id)
        REFERENCES purchase_order_items(shop_id, id),
    CONSTRAINT chk_receipt_items_accepted CHECK (accepted_quantity >= 0),
    CONSTRAINT chk_receipt_items_rejected CHECK (rejected_quantity >= 0),
    CONSTRAINT chk_receipt_items_nonempty CHECK (accepted_quantity + rejected_quantity > 0),
    CONSTRAINT uq_receipt_items_line UNIQUE (goods_receipt_id, purchase_order_item_id)
);
CREATE INDEX idx_receipt_items_order_item ON goods_receipt_items(shop_id, purchase_order_item_id);

CREATE TABLE purchase_invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    supplier_id UUID NOT NULL,
    purchase_order_id UUID,
    supplier_invoice_number VARCHAR(80),
    invoice_date DATE NOT NULL,
    due_date DATE,
    subtotal NUMERIC(19,4) NOT NULL,
    discount_total NUMERIC(19,4) NOT NULL,
    additional_charges NUMERIC(19,4) NOT NULL,
    tax_total NUMERIC(19,4) NOT NULL,
    total_amount NUMERIC(19,4) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    notes VARCHAR(1000),
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_purchase_invoices_supplier FOREIGN KEY (shop_id, supplier_id)
        REFERENCES suppliers(shop_id, id),
    CONSTRAINT fk_purchase_invoices_order FOREIGN KEY (shop_id, purchase_order_id)
        REFERENCES purchase_orders(shop_id, id),
    CONSTRAINT chk_purchase_invoices_amounts CHECK (
        subtotal >= 0 AND discount_total >= 0 AND additional_charges >= 0
        AND tax_total >= 0 AND total_amount >= 0
    ),
    CONSTRAINT chk_purchase_invoices_status CHECK
        (status IN ('UNPAID','PARTIALLY_PAID','PAID')),
    CONSTRAINT uq_purchase_invoices_shop_id_id UNIQUE (shop_id, id)
);
CREATE UNIQUE INDEX uq_purchase_invoice_supplier_number
    ON purchase_invoices(shop_id, supplier_id, lower(supplier_invoice_number))
    WHERE supplier_invoice_number IS NOT NULL;
CREATE INDEX idx_purchase_invoices_shop_supplier_date
    ON purchase_invoices(shop_id, supplier_id, invoice_date DESC);

CREATE TABLE purchase_invoice_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    purchase_invoice_id UUID NOT NULL,
    purchase_order_item_id UUID,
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
    tax_recoverable BOOLEAN NOT NULL,
    allocated_additional_charge NUMERIC(19,4) NOT NULL,
    landed_cost_total NUMERIC(19,4) NOT NULL,
    landed_cost_per_base_unit NUMERIC(20,8) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_purchase_invoice_items_invoice FOREIGN KEY (shop_id, purchase_invoice_id)
        REFERENCES purchase_invoices(shop_id, id),
    CONSTRAINT fk_purchase_invoice_items_sku FOREIGN KEY (shop_id, sku_id)
        REFERENCES skus(shop_id, id),
    CONSTRAINT fk_purchase_invoice_items_order_item FOREIGN KEY (shop_id,purchase_order_item_id)
        REFERENCES purchase_order_items(shop_id,id),
    CONSTRAINT chk_purchase_invoice_item_qty CHECK (quantity > 0 AND base_quantity > 0),
    CONSTRAINT chk_purchase_invoice_item_conversion CHECK (conversion_to_base > 0),
    CONSTRAINT chk_purchase_invoice_item_amounts CHECK (
        unit_price >= 0 AND gross_amount >= 0 AND discount_amount >= 0
        AND discount_amount <= gross_amount AND tax_rate >= 0 AND tax_rate <= 100
        AND tax_amount >= 0 AND allocated_additional_charge >= 0
        AND landed_cost_total >= 0 AND landed_cost_per_base_unit >= 0
    ),
    CONSTRAINT uq_purchase_invoice_items_shop_id_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_purchase_invoice_items_sku
    ON purchase_invoice_items(shop_id, sku_id, created_at DESC);

CREATE TABLE supplier_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    supplier_id UUID NOT NULL,
    payment_number VARCHAR(40) NOT NULL,
    payment_date DATE NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    reference_number VARCHAR(100),
    notes VARCHAR(500),
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_supplier_payments_supplier FOREIGN KEY (shop_id, supplier_id)
        REFERENCES suppliers(shop_id, id),
    CONSTRAINT chk_supplier_payments_method CHECK
        (payment_method IN ('CASH','BANK','UPI','CHEQUE','OTHER')),
    CONSTRAINT chk_supplier_payments_amount CHECK (amount > 0),
    CONSTRAINT uq_supplier_payments_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT uq_supplier_payments_shop_number UNIQUE (shop_id, payment_number)
);
CREATE INDEX idx_supplier_payments_supplier_date
    ON supplier_payments(shop_id, supplier_id, payment_date DESC);

CREATE TABLE supplier_payment_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    supplier_payment_id UUID NOT NULL,
    purchase_invoice_id UUID NOT NULL,
    allocated_amount NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_supplier_payment_allocations_payment FOREIGN KEY (shop_id, supplier_payment_id)
        REFERENCES supplier_payments(shop_id, id),
    CONSTRAINT fk_supplier_payment_allocations_invoice FOREIGN KEY (shop_id, purchase_invoice_id)
        REFERENCES purchase_invoices(shop_id, id),
    CONSTRAINT chk_supplier_payment_allocations_amount CHECK (allocated_amount > 0),
    CONSTRAINT uq_supplier_payment_invoice_allocation UNIQUE (supplier_payment_id, purchase_invoice_id)
);
CREATE INDEX idx_supplier_payment_allocations_invoice
    ON supplier_payment_allocations(shop_id, purchase_invoice_id);


-- Supplier purchase returns create auditable supplier credits.
-- Physical stock reduction is deliberately posted by the inventory phase.
CREATE TABLE purchase_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    supplier_id UUID NOT NULL,
    purchase_invoice_id UUID NOT NULL,
    return_number VARCHAR(40) NOT NULL,
    return_date DATE NOT NULL,
    reason_code VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    credit_amount NUMERIC(19,4) NOT NULL,
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_purchase_returns_supplier FOREIGN KEY (shop_id,supplier_id)
        REFERENCES suppliers(shop_id,id),
    CONSTRAINT fk_purchase_returns_invoice FOREIGN KEY (shop_id,purchase_invoice_id)
        REFERENCES purchase_invoices(shop_id,id),
    CONSTRAINT chk_purchase_returns_credit CHECK (credit_amount > 0),
    CONSTRAINT chk_purchase_returns_reason_code CHECK (reason_code IN ('DAMAGED','EXPIRED','WRONG_ITEM','QUALITY_ISSUE','OTHER')),
    CONSTRAINT uq_purchase_returns_shop_id_id UNIQUE (shop_id,id),
    CONSTRAINT uq_purchase_returns_shop_number UNIQUE (shop_id,return_number)
);
CREATE INDEX idx_purchase_returns_invoice
    ON purchase_returns(shop_id,purchase_invoice_id,return_date DESC);

CREATE TABLE purchase_return_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    purchase_return_id UUID NOT NULL,
    purchase_invoice_item_id UUID NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    unit_code VARCHAR(12) NOT NULL,
    base_quantity NUMERIC(20,6) NOT NULL,
    credit_amount NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_purchase_return_items_return FOREIGN KEY (shop_id,purchase_return_id)
        REFERENCES purchase_returns(shop_id,id),
    CONSTRAINT fk_purchase_return_items_invoice_line FOREIGN KEY (shop_id,purchase_invoice_item_id)
        REFERENCES purchase_invoice_items(shop_id,id),
    CONSTRAINT chk_purchase_return_items_qty CHECK (quantity > 0 AND base_quantity > 0),
    CONSTRAINT chk_purchase_return_items_credit CHECK (credit_amount > 0),
    CONSTRAINT uq_purchase_return_items_line UNIQUE (purchase_return_id, purchase_invoice_item_id)
);
CREATE INDEX idx_purchase_return_items_invoice_line
    ON purchase_return_items(shop_id,purchase_invoice_item_id);
