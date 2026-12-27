-- Phase 5: shop-scoped catalog, sellable SKUs, barcodes, unit conversions and price history.

CREATE TABLE product_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_product_categories_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT uq_product_categories_shop_id_id UNIQUE (shop_id, id)
);

CREATE UNIQUE INDEX uq_product_categories_active_name
    ON product_categories (shop_id, lower(name))
    WHERE status = 'ACTIVE';

CREATE INDEX idx_product_categories_shop_status_name
    ON product_categories (shop_id, status, name);

CREATE TABLE products (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    category_id UUID,
    name VARCHAR(160) NOT NULL,
    brand VARCHAR(120),
    description VARCHAR(1000),
    image_url VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_products_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT uq_products_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT fk_products_shop_category
        FOREIGN KEY (shop_id, category_id)
        REFERENCES product_categories (shop_id, id)
);

CREATE INDEX idx_products_shop_status_name
    ON products (shop_id, status, name);
CREATE INDEX idx_products_shop_category
    ON products (shop_id, category_id);

CREATE TABLE skus (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    product_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(160) NOT NULL,
    base_unit_code VARCHAR(12) NOT NULL,
    default_unit_code VARCHAR(12) NOT NULL,
    purchase_price NUMERIC(19,4),
    selling_price NUMERIC(19,4) NOT NULL,
    minimum_selling_price NUMERIC(19,4),
    hsn_code VARCHAR(8),
    gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0,
    tax_inclusive BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_skus_shop_product
        FOREIGN KEY (shop_id, product_id)
        REFERENCES products (shop_id, id),
    CONSTRAINT chk_skus_purchase_price CHECK (purchase_price IS NULL OR purchase_price >= 0),
    CONSTRAINT chk_skus_selling_price CHECK (selling_price >= 0),
    CONSTRAINT chk_skus_minimum_selling_price
        CHECK (minimum_selling_price IS NULL OR minimum_selling_price >= 0),
    CONSTRAINT chk_skus_minimum_not_above_selling
        CHECK (minimum_selling_price IS NULL OR minimum_selling_price <= selling_price),
    CONSTRAINT chk_skus_gst_rate CHECK (gst_rate >= 0 AND gst_rate <= 100),
    CONSTRAINT chk_skus_hsn_code
        CHECK (hsn_code IS NULL OR hsn_code ~ '^[0-9]{4}([0-9]{2})?([0-9]{2})?$'),
    CONSTRAINT chk_skus_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT chk_skus_unit_codes
        CHECK (base_unit_code ~ '^[A-Z][A-Z0-9_-]{0,11}$'
           AND default_unit_code ~ '^[A-Z][A-Z0-9_-]{0,11}$'),
    CONSTRAINT uq_skus_shop_id_id UNIQUE (shop_id, id),
    CONSTRAINT uq_skus_shop_code UNIQUE (shop_id, sku_code)
);

CREATE INDEX idx_skus_shop_product_status
    ON skus (shop_id, product_id, status);
CREATE INDEX idx_skus_shop_status_code
    ON skus (shop_id, status, sku_code);

CREATE TABLE sku_barcodes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    barcode VARCHAR(64) NOT NULL,
    barcode_type VARCHAR(20) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sku_barcodes_shop_sku
        FOREIGN KEY (shop_id, sku_id) REFERENCES skus (shop_id, id),
    CONSTRAINT chk_sku_barcodes_type
        CHECK (barcode_type IN ('EAN_13', 'UPC_A', 'INTERNAL', 'OTHER'))
);

CREATE UNIQUE INDEX uq_sku_barcodes_shop_barcode_active
    ON sku_barcodes (shop_id, barcode)
    WHERE active = TRUE;
CREATE UNIQUE INDEX uq_sku_barcodes_one_primary_active
    ON sku_barcodes (shop_id, sku_id)
    WHERE active = TRUE AND is_primary = TRUE;
CREATE INDEX idx_sku_barcodes_shop_sku_active
    ON sku_barcodes (shop_id, sku_id, active);

CREATE TABLE sku_unit_conversions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    unit_code VARCHAR(12) NOT NULL,
    to_base_factor NUMERIC(20,6) NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sku_unit_conversions_shop_sku
        FOREIGN KEY (shop_id, sku_id) REFERENCES skus (shop_id, id),
    CONSTRAINT chk_sku_unit_conversion_factor CHECK (to_base_factor > 0),
    CONSTRAINT chk_sku_unit_conversion_code CHECK (unit_code ~ '^[A-Z][A-Z0-9_-]{0,11}$')
);

CREATE UNIQUE INDEX uq_sku_unit_conversion_active_code
    ON sku_unit_conversions (shop_id, sku_id, unit_code)
    WHERE active = TRUE;
CREATE UNIQUE INDEX uq_sku_unit_conversion_default
    ON sku_unit_conversions (shop_id, sku_id)
    WHERE active = TRUE AND is_default = TRUE;
CREATE INDEX idx_sku_unit_conversions_shop_sku_active
    ON sku_unit_conversions (shop_id, sku_id, active);

CREATE TABLE sku_price_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    sku_id UUID NOT NULL,
    price_type VARCHAR(24) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    changed_by_user_id UUID NOT NULL REFERENCES users(id),
    effective_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_sku_price_history_shop_sku
        FOREIGN KEY (shop_id, sku_id) REFERENCES skus (shop_id, id),
    CONSTRAINT chk_sku_price_history_type
        CHECK (price_type IN ('PURCHASE', 'SELLING', 'MINIMUM_SELLING')),
    CONSTRAINT chk_sku_price_history_amount CHECK (amount >= 0)
);

CREATE INDEX idx_sku_price_history_shop_sku_effective
    ON sku_price_history (shop_id, sku_id, effective_at DESC);
