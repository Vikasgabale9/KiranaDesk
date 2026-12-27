CREATE TABLE inventory_batches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    batch_number VARCHAR(60) NOT NULL,
    expiry_date DATE,
    received_date DATE NOT NULL,
    initial_quantity NUMERIC(20,6) NOT NULL,
    remaining_quantity NUMERIC(20,6) NOT NULL,
    source_type VARCHAR(24) NOT NULL,
    source_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_inventory_batches_sku FOREIGN KEY (shop_id,sku_id) REFERENCES skus(shop_id,id),
    CONSTRAINT chk_inventory_batches_qty CHECK (initial_quantity > 0 AND remaining_quantity >= 0 AND remaining_quantity <= initial_quantity),
    CONSTRAINT chk_inventory_batches_source CHECK (source_type IN ('OPENING','PURCHASE_RECEIPT','RETURN_ACCEPTED','ADJUSTMENT')),
    CONSTRAINT uq_inventory_batches_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_inventory_batches_fefo ON inventory_batches(shop_id,sku_id,expiry_date,received_date,id)
    WHERE remaining_quantity > 0;

CREATE TABLE inventory_cost_layers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    source_type VARCHAR(24) NOT NULL,
    source_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    original_quantity NUMERIC(20,6) NOT NULL,
    remaining_quantity NUMERIC(20,6) NOT NULL,
    unit_cost NUMERIC(20,8) NOT NULL,
    CONSTRAINT fk_inventory_cost_layers_sku FOREIGN KEY (shop_id,sku_id) REFERENCES skus(shop_id,id),
    CONSTRAINT chk_inventory_cost_layers_qty CHECK (original_quantity > 0 AND remaining_quantity >= 0 AND remaining_quantity <= original_quantity),
    CONSTRAINT chk_inventory_cost_layers_cost CHECK (unit_cost >= 0),
    CONSTRAINT chk_inventory_cost_layers_source CHECK (source_type IN ('OPENING','PURCHASE_RECEIPT','RETURN_RESTOCK','ADJUSTMENT')),
    CONSTRAINT uq_inventory_cost_layers_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_inventory_cost_layers_fifo ON inventory_cost_layers(shop_id,sku_id,created_at,id)
    WHERE remaining_quantity > 0;

CREATE TABLE inventory_balances (
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    quantity_on_hand NUMERIC(20,6) NOT NULL DEFAULT 0,
    inventory_value NUMERIC(19,4) NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (shop_id,sku_id),
    CONSTRAINT fk_inventory_balances_sku FOREIGN KEY (shop_id,sku_id) REFERENCES skus(shop_id,id),
    CONSTRAINT chk_inventory_balances_nonnegative CHECK (quantity_on_hand >= 0 AND inventory_value >= 0)
);

CREATE TABLE stock_movements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    batch_id UUID,
    movement_type VARCHAR(32) NOT NULL,
    direction VARCHAR(8) NOT NULL,
    quantity NUMERIC(20,6) NOT NULL,
    unit_cost NUMERIC(20,8) NOT NULL,
    total_cost NUMERIC(19,4) NOT NULL,
    reference_type VARCHAR(32) NOT NULL,
    reference_id UUID,
    reason VARCHAR(500),
    reverses_movement_id UUID,
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_stock_movements_sku FOREIGN KEY (shop_id,sku_id) REFERENCES skus(shop_id,id),
    CONSTRAINT fk_stock_movements_batch FOREIGN KEY (shop_id,batch_id) REFERENCES inventory_batches(shop_id,id),
    CONSTRAINT fk_stock_movements_reversal FOREIGN KEY (reverses_movement_id) REFERENCES stock_movements(id),
    CONSTRAINT chk_stock_movements_direction CHECK (direction IN ('IN','OUT')),
    CONSTRAINT chk_stock_movements_qty CHECK (quantity > 0 AND unit_cost >= 0 AND total_cost >= 0),
    CONSTRAINT chk_stock_movements_type CHECK (movement_type IN ('OPENING','PURCHASE_RECEIPT','PURCHASE_RETURN','ADJUSTMENT_IN','ADJUSTMENT_OUT','REVERSAL')),
    CONSTRAINT uq_stock_movements_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_stock_movements_history ON stock_movements(shop_id,sku_id,created_at DESC);
CREATE UNIQUE INDEX uq_stock_movements_reversal_once ON stock_movements(reverses_movement_id)
    WHERE reverses_movement_id IS NOT NULL;

CREATE TABLE inventory_receipt_postings (
    shop_id UUID NOT NULL,
    goods_receipt_id UUID NOT NULL,
    posted_by_user_id UUID NOT NULL REFERENCES users(id),
    posted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (shop_id,goods_receipt_id),
    CONSTRAINT fk_inventory_receipt_posting_receipt FOREIGN KEY (shop_id,goods_receipt_id)
        REFERENCES goods_receipts(shop_id,id)
);

CREATE TABLE inventory_purchase_return_postings (
    shop_id UUID NOT NULL,
    purchase_return_id UUID NOT NULL,
    posted_by_user_id UUID NOT NULL REFERENCES users(id),
    posted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (shop_id,purchase_return_id),
    CONSTRAINT fk_inventory_return_posting_return FOREIGN KEY (shop_id,purchase_return_id)
        REFERENCES purchase_returns(shop_id,id)
);

CREATE FUNCTION prevent_stock_movement_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Stock movement ledger is append-only; create a reversal instead';
END;
$$ LANGUAGE plpgsql;
CREATE TRIGGER trg_stock_movements_immutable
    BEFORE UPDATE OR DELETE ON stock_movements
    FOR EACH ROW EXECUTE FUNCTION prevent_stock_movement_mutation();
