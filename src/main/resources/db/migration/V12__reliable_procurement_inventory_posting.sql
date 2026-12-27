-- Phase 3: durable procurement-to-inventory posting workflow.
-- Existing migrations are intentionally immutable; this migration is additive.

ALTER TABLE goods_receipts
    ADD COLUMN posting_status VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN posting_attempts INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN posting_failure_reason VARCHAR(2000),
    ADD COLUMN posted_at TIMESTAMPTZ,
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE purchase_returns
    ADD COLUMN posting_status VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN posting_attempts INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN posting_failure_reason VARCHAR(2000),
    ADD COLUMN posted_at TIMESTAMPTZ,
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE goods_receipts
    ADD CONSTRAINT chk_goods_receipts_posting_status CHECK (posting_status IN ('PENDING','POSTED','FAILED')),
    ADD CONSTRAINT chk_goods_receipts_posting_attempts CHECK (posting_attempts >= 0);
ALTER TABLE purchase_returns
    ADD CONSTRAINT chk_purchase_returns_posting_status CHECK (posting_status IN ('PENDING','POSTED','FAILED')),
    ADD CONSTRAINT chk_purchase_returns_posting_attempts CHECK (posting_attempts >= 0);

-- Backfill the state from the authoritative idempotency records created by earlier versions.
UPDATE goods_receipts gr
SET posting_status='POSTED', posted_at=irp.posted_at, posting_attempts=1
FROM inventory_receipt_postings irp
WHERE irp.shop_id=gr.shop_id AND irp.goods_receipt_id=gr.id;

UPDATE purchase_returns pr
SET posting_status='POSTED', posted_at=ipp.posted_at, posting_attempts=1
FROM inventory_purchase_return_postings ipp
WHERE ipp.shop_id=pr.shop_id AND ipp.purchase_return_id=pr.id;

CREATE INDEX idx_goods_receipts_posting_state
    ON goods_receipts(shop_id,posting_status,received_at DESC);
CREATE INDEX idx_purchase_returns_posting_state
    ON purchase_returns(shop_id,posting_status,return_date DESC);

CREATE TABLE inventory_posting_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    source_type VARCHAR(24) NOT NULL,
    source_id UUID NOT NULL,
    from_status VARCHAR(12),
    to_status VARCHAR(12) NOT NULL,
    actor_user_id UUID REFERENCES users(id),
    detail VARCHAR(1000),
    failure_reason VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_inventory_posting_event_source CHECK (source_type IN ('GOODS_RECEIPT','SUPPLIER_RETURN')),
    CONSTRAINT chk_inventory_posting_event_to CHECK (to_status IN ('PENDING','POSTED','FAILED')),
    CONSTRAINT chk_inventory_posting_event_from CHECK (from_status IS NULL OR from_status IN ('PENDING','POSTED','FAILED'))
);
CREATE INDEX idx_inventory_posting_events_source
    ON inventory_posting_events(shop_id,source_type,source_id,created_at DESC);

-- Preserve a baseline event for previously posted source records.
INSERT INTO inventory_posting_events(shop_id,source_type,source_id,from_status,to_status,actor_user_id,detail,created_at)
SELECT shop_id,'GOODS_RECEIPT',goods_receipt_id,NULL,'POSTED',posted_by_user_id,
       'Backfilled from existing inventory receipt posting.',posted_at
FROM inventory_receipt_postings;
INSERT INTO inventory_posting_events(shop_id,source_type,source_id,from_status,to_status,actor_user_id,detail,created_at)
SELECT shop_id,'SUPPLIER_RETURN',purchase_return_id,NULL,'POSTED',posted_by_user_id,
       'Backfilled from existing inventory supplier-return posting.',posted_at
FROM inventory_purchase_return_postings;
