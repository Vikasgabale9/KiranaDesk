-- Phase 10: expenses and an append-only cashbook fed by completed financial transactions.
CREATE TABLE expense_categories (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), shop_id UUID NOT NULL REFERENCES shops(id),
 name VARCHAR(100) NOT NULL, description VARCHAR(300), status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
 created_by_user_id UUID NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CONSTRAINT chk_expense_category_status CHECK(status IN ('ACTIVE','ARCHIVED')),
 CONSTRAINT uq_expense_category_shop_id UNIQUE(shop_id,id), CONSTRAINT uq_expense_category_name UNIQUE(shop_id,name)
);
CREATE TABLE expenses (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), shop_id UUID NOT NULL, category_id UUID NOT NULL,
 expense_number VARCHAR(40) NOT NULL, expense_date DATE NOT NULL, description VARCHAR(300) NOT NULL,
 payee VARCHAR(160), amount NUMERIC(19,4) NOT NULL, due_date DATE, status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
 notes VARCHAR(500), created_by_user_id UUID NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CONSTRAINT fk_expense_category FOREIGN KEY(shop_id,category_id) REFERENCES expense_categories(shop_id,id),
 CONSTRAINT chk_expense_amount CHECK(amount > 0), CONSTRAINT chk_expense_status CHECK(status IN ('UNPAID','PARTIALLY_PAID','PAID')),
 CONSTRAINT uq_expense_shop_id UNIQUE(shop_id,id), CONSTRAINT uq_expense_number UNIQUE(shop_id,expense_number)
);
CREATE INDEX idx_expenses_shop_date ON expenses(shop_id,expense_date DESC);
CREATE TABLE expense_payments (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), shop_id UUID NOT NULL, expense_id UUID NOT NULL,
 payment_number VARCHAR(40) NOT NULL, payment_date DATE NOT NULL, payment_method VARCHAR(20) NOT NULL,
 amount NUMERIC(19,4) NOT NULL, reference_number VARCHAR(100), notes VARCHAR(500),
 created_by_user_id UUID NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CONSTRAINT fk_expense_payment_expense FOREIGN KEY(shop_id,expense_id) REFERENCES expenses(shop_id,id),
 CONSTRAINT chk_expense_payment_method CHECK(payment_method IN ('CASH','BANK','UPI','CARD','CHEQUE','OTHER')),
 CONSTRAINT chk_expense_payment_amount CHECK(amount > 0), CONSTRAINT uq_expense_payment_shop_id UNIQUE(shop_id,id),
 CONSTRAINT uq_expense_payment_number UNIQUE(shop_id,payment_number)
);
CREATE TABLE cashbook_accounts (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), shop_id UUID NOT NULL REFERENCES shops(id),
 account_code VARCHAR(20) NOT NULL, name VARCHAR(80) NOT NULL, account_type VARCHAR(16) NOT NULL,
 opening_balance NUMERIC(19,4) NOT NULL DEFAULT 0, active BOOLEAN NOT NULL DEFAULT TRUE,
 created_by_user_id UUID NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CONSTRAINT chk_cashbook_account_type CHECK(account_type IN ('CASH','BANK','UPI','CARD','CHEQUE','OTHER')),
 CONSTRAINT uq_cashbook_account_shop_id UNIQUE(shop_id,id), CONSTRAINT uq_cashbook_account_code UNIQUE(shop_id,account_code)
);
CREATE TABLE cashbook_entries (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), shop_id UUID NOT NULL, account_id UUID NOT NULL,
 entry_date DATE NOT NULL, direction VARCHAR(8) NOT NULL, amount NUMERIC(19,4) NOT NULL,
 source_type VARCHAR(32) NOT NULL, source_id UUID NOT NULL, description VARCHAR(300) NOT NULL,
 transfer_group_id UUID, reversal_of_entry_id UUID, created_by_user_id UUID REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CONSTRAINT fk_cashbook_entry_account FOREIGN KEY(shop_id,account_id) REFERENCES cashbook_accounts(shop_id,id),
 CONSTRAINT chk_cashbook_direction CHECK(direction IN ('IN','OUT')),
 CONSTRAINT chk_cashbook_amount CHECK(amount > 0),
 CONSTRAINT uq_cashbook_entry_shop_id UNIQUE(shop_id,id),
 CONSTRAINT uq_cashbook_source UNIQUE(shop_id,source_type,source_id,account_id),
 CONSTRAINT fk_cashbook_reversal FOREIGN KEY(shop_id,reversal_of_entry_id) REFERENCES cashbook_entries(shop_id,id)
);
CREATE INDEX idx_cashbook_entries_date ON cashbook_entries(shop_id,entry_date DESC,created_at DESC);

-- Create a dedicated account per payment channel on demand, then post each existing/future receipt/payment once.
CREATE FUNCTION cashbook_account_for(p_shop UUID,p_method TEXT,p_actor UUID) RETURNS UUID AS $$
DECLARE v_id UUID; v_name TEXT;
BEGIN
 v_name := CASE p_method WHEN 'CASH' THEN 'Cash' WHEN 'BANK' THEN 'Bank' WHEN 'UPI' THEN 'UPI'
 WHEN 'CARD' THEN 'Card settlement' WHEN 'CHEQUE' THEN 'Cheque' ELSE 'Other' END;
 INSERT INTO cashbook_accounts(shop_id,account_code,name,account_type,created_by_user_id)
 VALUES(p_shop,p_method,v_name,p_method,p_actor) ON CONFLICT(shop_id,account_code) DO UPDATE SET active=TRUE
 RETURNING id INTO v_id;
 RETURN v_id;
END; $$ LANGUAGE plpgsql;

CREATE FUNCTION post_cashbook_source() RETURNS trigger AS $$
DECLARE v_account UUID; v_direction TEXT; v_type TEXT; v_description TEXT; v_date DATE;
BEGIN
 v_account := cashbook_account_for(NEW.shop_id,NEW.payment_method,NEW.created_by_user_id);
 v_direction := CASE WHEN TG_TABLE_NAME IN ('sales_payments','customer_payments') THEN 'IN' ELSE 'OUT' END;
 v_type := CASE TG_TABLE_NAME WHEN 'sales_payments' THEN 'SALE_PAYMENT' WHEN 'customer_payments' THEN 'CUSTOMER_PAYMENT'
 WHEN 'supplier_payments' THEN 'SUPPLIER_PAYMENT' ELSE 'EXPENSE_PAYMENT' END;
 v_description := v_type || ' ' || COALESCE(to_jsonb(NEW)->>'payment_number',to_jsonb(NEW)->>'receipt_number','');
 v_date := NEW.payment_date;
 INSERT INTO cashbook_entries(shop_id,account_id,entry_date,direction,amount,source_type,source_id,description,created_by_user_id)
 VALUES(NEW.shop_id,v_account,v_date,v_direction,NEW.amount,v_type,NEW.id,v_description,NEW.created_by_user_id)
 ON CONFLICT(shop_id,source_type,source_id,account_id) DO NOTHING;
 RETURN NEW;
END; $$ LANGUAGE plpgsql;
CREATE TRIGGER trg_cashbook_sales_payment AFTER INSERT ON sales_payments FOR EACH ROW EXECUTE FUNCTION post_cashbook_source();
CREATE TRIGGER trg_cashbook_customer_payment AFTER INSERT ON customer_payments FOR EACH ROW EXECUTE FUNCTION post_cashbook_source();
CREATE TRIGGER trg_cashbook_supplier_payment AFTER INSERT ON supplier_payments FOR EACH ROW EXECUTE FUNCTION post_cashbook_source();
CREATE TRIGGER trg_cashbook_expense_payment AFTER INSERT ON expense_payments FOR EACH ROW EXECUTE FUNCTION post_cashbook_source();

CREATE FUNCTION refresh_expense_status() RETURNS trigger AS $$
DECLARE v_total NUMERIC(19,4); v_paid NUMERIC(19,4);
BEGIN
 SELECT amount INTO v_total FROM expenses WHERE shop_id=NEW.shop_id AND id=NEW.expense_id FOR UPDATE;
 SELECT COALESCE(sum(amount),0) INTO v_paid FROM expense_payments WHERE shop_id=NEW.shop_id AND expense_id=NEW.expense_id;
 IF v_paid > v_total THEN RAISE EXCEPTION 'Expense payments cannot exceed expense amount'; END IF;
 UPDATE expenses SET status=CASE WHEN v_paid=0 THEN 'UNPAID' WHEN v_paid<v_total THEN 'PARTIALLY_PAID' ELSE 'PAID' END
 WHERE shop_id=NEW.shop_id AND id=NEW.expense_id;
 RETURN NEW;
END; $$ LANGUAGE plpgsql;
CREATE TRIGGER trg_refresh_expense_status AFTER INSERT ON expense_payments FOR EACH ROW EXECUTE FUNCTION refresh_expense_status();

CREATE FUNCTION prevent_cashbook_mutation() RETURNS trigger AS $$
BEGIN RAISE EXCEPTION 'Cashbook entries are append-only; post a reversal instead'; END; $$ LANGUAGE plpgsql;
CREATE TRIGGER trg_cashbook_entries_immutable BEFORE UPDATE OR DELETE ON cashbook_entries FOR EACH ROW EXECUTE FUNCTION prevent_cashbook_mutation();

-- Backfill transactions recorded before this migration so opening the cashbook is historically useful.
INSERT INTO cashbook_entries(shop_id,account_id,entry_date,direction,amount,source_type,source_id,description,created_by_user_id)
SELECT x.shop_id,cashbook_account_for(x.shop_id,x.payment_method,x.actor),x.payment_date,x.direction,x.amount,x.source_type,x.id,x.description,x.actor
FROM (
 SELECT shop_id,id,payment_date,payment_method,amount,created_by_user_id actor,'IN' direction,'SALE_PAYMENT' source_type,'SALE_PAYMENT '||payment_number description FROM sales_payments
 UNION ALL SELECT shop_id,id,payment_date,payment_method,amount,created_by_user_id,'IN','CUSTOMER_PAYMENT','CUSTOMER_PAYMENT '||receipt_number FROM customer_payments
 UNION ALL SELECT shop_id,id,payment_date,payment_method,amount,created_by_user_id,'OUT','SUPPLIER_PAYMENT','SUPPLIER_PAYMENT '||payment_number FROM supplier_payments
) x ON CONFLICT(shop_id,source_type,source_id,account_id) DO NOTHING;
CREATE FUNCTION prevent_expense_payment_mutation() RETURNS trigger AS $$
BEGIN RAISE EXCEPTION 'Expense payments are append-only; post a correcting transaction'; END; $$ LANGUAGE plpgsql;
CREATE TRIGGER trg_expense_payments_immutable BEFORE UPDATE OR DELETE ON expense_payments FOR EACH ROW EXECUTE FUNCTION prevent_expense_payment_mutation();
