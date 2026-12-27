ALTER TABLE users
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN last_login_at TIMESTAMPTZ,
    ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0 CHECK (token_version >= 0);

ALTER TABLE shops
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE shops
    ALTER COLUMN currency TYPE VARCHAR(3);

ALTER TABLE shop_users
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN disabled_at TIMESTAMPTZ,
    ADD COLUMN created_by_user_id UUID REFERENCES users(id);

CREATE INDEX idx_shop_users_shop_status_role
    ON shop_users (shop_id, status, role);

CREATE INDEX idx_shops_status_created
    ON shops (status, created_at);

CREATE TABLE audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID REFERENCES shops(id),
    actor_user_id UUID NOT NULL REFERENCES users(id),
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    entity_id UUID,
    details VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_events_shop_created
    ON audit_events (shop_id, created_at DESC);

CREATE INDEX idx_audit_events_actor_created
    ON audit_events (actor_user_id, created_at DESC);


CREATE TABLE shop_invitations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES shops(id),
    invited_by_user_id UUID NOT NULL REFERENCES users(id),
    email VARCHAR(255),
    phone VARCHAR(15),
    role VARCHAR(20) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    expires_at TIMESTAMPTZ NOT NULL,
    accepted_by_user_id UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_shop_invitation_identifier CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT chk_shop_invitation_role CHECK (role IN ('MANAGER', 'STAFF')),
    CONSTRAINT chk_shop_invitation_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED'))
);

CREATE INDEX idx_shop_invitations_shop_status_created
    ON shop_invitations (shop_id, status, created_at DESC);
CREATE INDEX idx_shop_invitations_expiry
    ON shop_invitations (expires_at) WHERE status = 'PENDING';

CREATE UNIQUE INDEX uq_shop_invitation_pending_email
    ON shop_invitations (shop_id, lower(email)) WHERE status = 'PENDING' AND email IS NOT NULL;
CREATE UNIQUE INDEX uq_shop_invitation_pending_phone
    ON shop_invitations (shop_id, phone) WHERE status = 'PENDING' AND phone IS NOT NULL;
