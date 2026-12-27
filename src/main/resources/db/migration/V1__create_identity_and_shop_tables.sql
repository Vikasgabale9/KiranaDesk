CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(255),
    phone VARCHAR(15),
    password_hash VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_user_login_identifier
        CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT chk_user_status
        CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE UNIQUE INDEX uq_users_email_normalized
    ON users (lower(email))
    WHERE email IS NOT NULL;

CREATE UNIQUE INDEX uq_users_phone
    ON users (phone)
    WHERE phone IS NOT NULL;

CREATE TABLE shops (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(150) NOT NULL,
    phone VARCHAR(15),
    address TEXT,
    gstin VARCHAR(15),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Kolkata',
    financial_year_start_month SMALLINT NOT NULL DEFAULT 4,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_shop_currency
        CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT chk_shop_financial_year_month
        CHECK (financial_year_start_month BETWEEN 1 AND 12),
    CONSTRAINT chk_shop_status
        CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE TABLE shop_users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    user_id UUID NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_shop_users_shop_user UNIQUE (shop_id, user_id),
    CONSTRAINT fk_shop_users_shop FOREIGN KEY (shop_id) REFERENCES shops(id),
    CONSTRAINT fk_shop_users_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT chk_shop_users_role
        CHECK (role IN ('OWNER', 'MANAGER', 'STAFF')),
    CONSTRAINT chk_shop_users_status
        CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE INDEX idx_shop_users_user_status
    ON shop_users (user_id, status);
