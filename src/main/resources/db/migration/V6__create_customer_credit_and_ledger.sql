CREATE TABLE customers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    name VARCHAR(160) NOT NULL,
    phone VARCHAR(20),
    email VARCHAR(254),
    address VARCHAR(500),
    notes VARCHAR(1000),
    credit_limit NUMERIC(19,4),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_customers_credit_limit CHECK (credit_limit IS NULL OR credit_limit >= 0),
    CONSTRAINT chk_customers_status CHECK (status IN ('ACTIVE','ARCHIVED')),
    CONSTRAINT uq_customers_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_customers_shop_status_name ON customers(shop_id,status,lower(name));
CREATE UNIQUE INDEX uq_customers_active_phone ON customers(shop_id,phone)
    WHERE phone IS NOT NULL AND status='ACTIVE';

CREATE TABLE customer_charges (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    charge_number VARCHAR(40) NOT NULL,
    charge_date DATE NOT NULL,
    description VARCHAR(300) NOT NULL,
    reference_type VARCHAR(24) NOT NULL DEFAULT 'MANUAL_CREDIT',
    reference_id UUID,
    amount NUMERIC(19,4) NOT NULL,
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_customer_charges_customer FOREIGN KEY (shop_id,customer_id) REFERENCES customers(shop_id,id),
    CONSTRAINT chk_customer_charges_amount CHECK (amount > 0),
    CONSTRAINT chk_customer_charges_reference CHECK (reference_type IN ('MANUAL_CREDIT','SALE','ADJUSTMENT')),
    CONSTRAINT uq_customer_charges_shop_id UNIQUE (shop_id,id),
    CONSTRAINT uq_customer_charges_number UNIQUE (shop_id,charge_number)
);
CREATE INDEX idx_customer_charges_customer_date ON customer_charges(shop_id,customer_id,charge_date DESC);

CREATE TABLE customer_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    receipt_number VARCHAR(40) NOT NULL,
    payment_date DATE NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    reference_number VARCHAR(100),
    notes VARCHAR(500),
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_customer_payments_customer FOREIGN KEY (shop_id,customer_id) REFERENCES customers(shop_id,id),
    CONSTRAINT chk_customer_payments_method CHECK (payment_method IN ('CASH','BANK','UPI','CHEQUE','OTHER')),
    CONSTRAINT chk_customer_payments_amount CHECK (amount > 0),
    CONSTRAINT uq_customer_payments_shop_id UNIQUE (shop_id,id),
    CONSTRAINT uq_customer_payments_receipt UNIQUE (shop_id,receipt_number)
);
CREATE INDEX idx_customer_payments_customer_date ON customer_payments(shop_id,customer_id,payment_date DESC);

CREATE TABLE customer_payment_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    customer_payment_id UUID NOT NULL,
    customer_charge_id UUID NOT NULL,
    allocated_amount NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_customer_payment_allocations_payment FOREIGN KEY (shop_id,customer_payment_id)
        REFERENCES customer_payments(shop_id,id),
    CONSTRAINT fk_customer_payment_allocations_charge FOREIGN KEY (shop_id,customer_charge_id)
        REFERENCES customer_charges(shop_id,id),
    CONSTRAINT chk_customer_payment_allocations_amount CHECK (allocated_amount > 0),
    CONSTRAINT uq_customer_payment_charge_allocation UNIQUE (customer_payment_id,customer_charge_id)
);
CREATE INDEX idx_customer_payment_allocations_charge ON customer_payment_allocations(shop_id,customer_charge_id);

CREATE TABLE customer_ledger_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    entry_type VARCHAR(24) NOT NULL,
    debit_amount NUMERIC(19,4) NOT NULL DEFAULT 0,
    credit_amount NUMERIC(19,4) NOT NULL DEFAULT 0,
    reference_type VARCHAR(24) NOT NULL,
    reference_id UUID,
    description VARCHAR(500) NOT NULL,
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_customer_ledger_customer FOREIGN KEY (shop_id,customer_id) REFERENCES customers(shop_id,id),
    CONSTRAINT chk_customer_ledger_amounts CHECK (
      debit_amount >= 0 AND credit_amount >= 0 AND
      ((debit_amount > 0 AND credit_amount = 0) OR (credit_amount > 0 AND debit_amount = 0))
    ),
    CONSTRAINT chk_customer_ledger_type CHECK (entry_type IN ('CHARGE','PAYMENT','ADJUSTMENT_DEBIT','ADJUSTMENT_CREDIT')),
    CONSTRAINT uq_customer_ledger_shop_id UNIQUE (shop_id,id)
);
CREATE INDEX idx_customer_ledger_customer_date ON customer_ledger_entries(shop_id,customer_id,created_at DESC);

CREATE FUNCTION prevent_customer_ledger_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Customer ledger is append-only; post a correcting entry instead';
END;
$$ LANGUAGE plpgsql;
CREATE TRIGGER trg_customer_ledger_immutable
    BEFORE UPDATE OR DELETE ON customer_ledger_entries
    FOR EACH ROW EXECUTE FUNCTION prevent_customer_ledger_mutation();
