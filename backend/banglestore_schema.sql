-- ============================================================================
-- Bangle Store - PostgreSQL schema (VARCHAR primary keys)
-- Target: PostgreSQL 17+
-- Architecture: single-seller modular monolith
--
-- ID STRATEGY
--   All primary keys are VARCHAR(50). Business-table IDs are supplied by
--   Spring Boot; audit IDs are generated internally by a PostgreSQL sequence.
--   Suggested readable formats:
--     ADM-000001, CUS-000001, OTP-000001, PRD-000001,
--     CRT-000001, CIT-000001, ORD-000001, OIT-000001,
--     PAY-000001, RSV-000001, IDE-000001, AUD-000001
--   These are examples, not database-generated sequences (except audit IDs).
--   Generate business IDs safely in the backend. Do not use names,
--   phone numbers, email addresses, or other personal data in IDs.
--
-- APPLICATION CONTRACTS
-- 1. Set actor context inside every write transaction:
--      SET LOCAL app.actor_type = 'ADMIN' | 'CUSTOMER' | 'SYSTEM';
--      SET LOCAL app.actor_id   = '<varchar-id>';
--    For SYSTEM, actor_id may be empty / NULL.
-- 2. Use parameterized SQL / Spring Data JPA parameters only.
-- 3. products.stock_quantity means AVAILABLE-TO-SELL stock. A reservation
--    decrements it atomically; a released/expired reservation restores it.
-- 4. Never physically delete business records in normal application flows.
--    Use status='DELETED'. Audit triggers still capture direct SQL deletes.
-- 5. Never store plaintext passwords, OTPs, guest cart tokens or payment secrets.
-- 6. Audit snapshots exclude credential/token/payment payload fields.
-- 7. Audit actor IDs and audit record IDs are VARCHAR(50), but are deliberately
--    not foreign keys because they can refer to different tables.
-- ============================================================================

BEGIN;
CREATE SCHEMA IF NOT EXISTS banglestore;
SET search_path TO banglestore, public;

-- ---------------------------------------------------------------------------
-- 1. ADMINS - provisioned directly; no public admin registration endpoint.
-- ---------------------------------------------------------------------------
CREATE TABLE admins (
    id                  VARCHAR(50) PRIMARY KEY,
    name                VARCHAR(120) NOT NULL,
    email               VARCHAR(254) NOT NULL,
    password_hash       TEXT NOT NULL,
    email_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'DELETED', 'LOCKED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT uq_admins_email UNIQUE (email)
);
CREATE INDEX idx_admins_status ON admins(status);

-- ---------------------------------------------------------------------------
-- 2. CUSTOMERS - one primary delivery address kept in this table.
-- Address is snapshotted into orders so profile edits do not alter old orders.
-- ---------------------------------------------------------------------------
CREATE TABLE customers (
    id                  VARCHAR(50) PRIMARY KEY,
    name                VARCHAR(120) NOT NULL,
    email               VARCHAR(254) NOT NULL,
    phone               VARCHAR(20) NOT NULL,
    password_hash       TEXT NOT NULL,
    phone_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    address_line        VARCHAR(300) NOT NULL,
    address_line_2      VARCHAR(300),
    city                VARCHAR(100) NOT NULL,
    state               VARCHAR(100) NOT NULL,
    postal_code         VARCHAR(12) NOT NULL,
    country_code        CHAR(2) NOT NULL DEFAULT 'IN',
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'DELETED', 'LOCKED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT uq_customers_email UNIQUE (email),
    CONSTRAINT uq_customers_phone UNIQUE (phone)
);
CREATE INDEX idx_customers_status ON customers(status);

-- ---------------------------------------------------------------------------
-- 3. OTP_VERIFICATIONS - separate because OTPs have their own lifecycle.
-- customer_id is nullable to support verification before account creation.
-- ---------------------------------------------------------------------------
CREATE TABLE otp_verifications (
    id                  VARCHAR(50) PRIMARY KEY,
    customer_id         VARCHAR(50) REFERENCES customers(id) ON DELETE RESTRICT,
    phone               VARCHAR(20) NOT NULL,
    purpose             VARCHAR(24) NOT NULL
                        CHECK (purpose IN ('CUSTOMER_REGISTRATION', 'PHONE_CHANGE')),
    otp_hash            TEXT NOT NULL,
    expires_at          TIMESTAMPTZ NOT NULL,
    attempts            SMALLINT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    max_attempts        SMALLINT NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    verified_at         TIMESTAMPTZ,
    status              VARCHAR(16) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'VERIFIED', 'EXPIRED', 'LOCKED', 'DELETED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT ck_otp_expiry CHECK (expires_at > created_at),
    CONSTRAINT ck_otp_verified_timestamp CHECK
        ((status = 'VERIFIED' AND verified_at IS NOT NULL) OR status <> 'VERIFIED')
);
CREATE INDEX idx_otp_phone_purpose_created ON otp_verifications(phone, purpose, created_at DESC);
CREATE INDEX idx_otp_customer ON otp_verifications(customer_id);

-- ---------------------------------------------------------------------------
-- 4. PRODUCTS - image filenames stored in one TEXT[] column.
-- Actual image files remain in the server's storage directory.
-- ---------------------------------------------------------------------------
CREATE TABLE products (
    id                  VARCHAR(50) PRIMARY KEY,
    name                VARCHAR(180) NOT NULL,
    description         TEXT,
    category            VARCHAR(24) NOT NULL
                        CHECK (category IN ('REGULAR', 'PREMIUM', 'THREAD_ART')),
    price               NUMERIC(12,2) NOT NULL CHECK (price >= 0),
    stock_quantity      INTEGER NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    images              TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    version             BIGINT NOT NULL DEFAULT 0,
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'DELETED', 'DRAFT')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50)
);
CREATE INDEX idx_products_status_category ON products(status, category);
CREATE INDEX idx_products_name ON products(name);

-- ---------------------------------------------------------------------------
-- 5. CARTS - persistent carts for guests and registered customers.
-- Exactly one owner type must be present. Store only a hash of guest token.
-- ---------------------------------------------------------------------------
CREATE TABLE carts (
    id                  VARCHAR(50) PRIMARY KEY,
    customer_id         VARCHAR(50) REFERENCES customers(id) ON DELETE RESTRICT,
    guest_token_hash    TEXT,
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'CONVERTED', 'EXPIRED', 'DELETED')),
    expires_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT ck_cart_owner CHECK (
        (customer_id IS NOT NULL AND guest_token_hash IS NULL) OR
        (customer_id IS NULL AND guest_token_hash IS NOT NULL)
    )
);
CREATE UNIQUE INDEX uq_active_customer_cart ON carts(customer_id)
    WHERE customer_id IS NOT NULL AND status = 'ACTIVE';
CREATE UNIQUE INDEX uq_guest_cart_token_hash ON carts(guest_token_hash)
    WHERE guest_token_hash IS NOT NULL;
CREATE INDEX idx_carts_status_expiry ON carts(status, expires_at);

-- ---------------------------------------------------------------------------
-- 6. CART_ITEMS - one product per cart line.
-- ---------------------------------------------------------------------------
CREATE TABLE cart_items (
    id                  VARCHAR(50) PRIMARY KEY,
    cart_id             VARCHAR(50) NOT NULL REFERENCES carts(id) ON DELETE RESTRICT,
    product_id          VARCHAR(50) NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity            INTEGER NOT NULL CHECK (quantity > 0),
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'DELETED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT uq_cart_product UNIQUE (cart_id, product_id)
);
CREATE INDEX idx_cart_items_cart_status ON cart_items(cart_id, status);
CREATE INDEX idx_cart_items_product ON cart_items(product_id);

-- ---------------------------------------------------------------------------
-- 7. ORDERS - delivery details and totals are purchase-time snapshots.
-- ---------------------------------------------------------------------------
CREATE TABLE orders (
    id                    VARCHAR(50) PRIMARY KEY,
    order_number          VARCHAR(32) NOT NULL UNIQUE,
    customer_id           VARCHAR(50) NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    cart_id               VARCHAR(50) REFERENCES carts(id) ON DELETE RESTRICT,
    subtotal              NUMERIC(12,2) NOT NULL CHECK (subtotal >= 0),
    delivery_fee          NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (delivery_fee >= 0),
    discount_amount       NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    total_amount          NUMERIC(12,2) NOT NULL CHECK (total_amount >= 0),
    delivery_name         VARCHAR(120) NOT NULL,
    delivery_phone        VARCHAR(20) NOT NULL,
    delivery_address_line VARCHAR(300) NOT NULL,
    delivery_address_line_2 VARCHAR(300),
    delivery_city         VARCHAR(100) NOT NULL,
    delivery_state        VARCHAR(100) NOT NULL,
    delivery_postal_code  VARCHAR(12) NOT NULL,
    delivery_country_code CHAR(2) NOT NULL DEFAULT 'IN',
    status                VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT'
                          CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'PROCESSING', 'PACKED',
                                            'SHIPPED', 'DELIVERED', 'CANCELLED', 'PAYMENT_FAILED',
                                            'REFUND_PENDING', 'REFUNDED', 'EXPIRED')),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type       VARCHAR(16) NOT NULL DEFAULT 'CUSTOMER'
                          CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id         VARCHAR(50),
    changed_by_type       VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                          CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id         VARCHAR(50),
    CONSTRAINT ck_order_total CHECK (total_amount = subtotal + delivery_fee - discount_amount)
);
CREATE INDEX idx_orders_customer_created ON orders(customer_id, created_at DESC);
CREATE INDEX idx_orders_status_created ON orders(status, created_at DESC);

-- ---------------------------------------------------------------------------
-- 8. ORDER_ITEMS - purchase-time product/price snapshots.
-- ---------------------------------------------------------------------------
CREATE TABLE order_items (
    id                  VARCHAR(50) PRIMARY KEY,
    order_id            VARCHAR(50) NOT NULL REFERENCES orders(id) ON DELETE RESTRICT,
    product_id          VARCHAR(50) NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    product_name        VARCHAR(180) NOT NULL,
    unit_price          NUMERIC(12,2) NOT NULL CHECK (unit_price >= 0),
    quantity            INTEGER NOT NULL CHECK (quantity > 0),
    line_total          NUMERIC(12,2) GENERATED ALWAYS AS (unit_price * quantity) STORED,
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'DELETED', 'RETURNED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50)
);
CREATE INDEX idx_order_items_order ON order_items(order_id);
CREATE INDEX idx_order_items_product ON order_items(product_id);

-- ---------------------------------------------------------------------------
-- 9. PAYMENTS - one order may have multiple payment attempts.
-- ---------------------------------------------------------------------------
CREATE TABLE payments (
    id                  VARCHAR(50) PRIMARY KEY,
    order_id            VARCHAR(50) NOT NULL REFERENCES orders(id) ON DELETE RESTRICT,
    provider            VARCHAR(40) NOT NULL,
    provider_order_id   VARCHAR(160),
    provider_payment_id VARCHAR(160),
    amount              NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    currency            CHAR(3) NOT NULL DEFAULT 'INR',
    qr_payload          TEXT,
    status              VARCHAR(20) NOT NULL DEFAULT 'CREATED'
                        CHECK (status IN ('CREATED', 'PENDING', 'SUCCESS', 'FAILED',
                                          'EXPIRED', 'REFUND_PENDING', 'REFUNDED', 'REVIEW_REQUIRED')),
    provider_response   JSONB,
    paid_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT uq_payment_provider_order UNIQUE (provider, provider_order_id),
    CONSTRAINT uq_payment_provider_payment UNIQUE (provider, provider_payment_id)
);
CREATE INDEX idx_payments_order_status ON payments(order_id, status);

-- ---------------------------------------------------------------------------
-- 10. INVENTORY_RESERVATIONS - five-minute stock hold after Pay is clicked.
-- Stock is decremented atomically when reservation is created.
-- ---------------------------------------------------------------------------
CREATE TABLE inventory_reservations (
    id                  VARCHAR(50) PRIMARY KEY,
    order_id            VARCHAR(50) NOT NULL REFERENCES orders(id) ON DELETE RESTRICT,
    product_id          VARCHAR(50) NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity            INTEGER NOT NULL CHECK (quantity > 0),
    expires_at          TIMESTAMPTZ NOT NULL,
    resolved_at         TIMESTAMPTZ,
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'CONFIRMED', 'RELEASED', 'EXPIRED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50),
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    CONSTRAINT uq_order_product_reservation UNIQUE (order_id, product_id)
);
CREATE INDEX idx_reservations_expiry ON inventory_reservations(expires_at)
    WHERE status = 'ACTIVE';
CREATE INDEX idx_reservations_product_status ON inventory_reservations(product_id, status);

-- ---------------------------------------------------------------------------
-- 11. IDEMPOTENCY_KEYS - prevents duplicate checkout/payment processing.
-- Store a hash of the client key, not the raw key.
-- ---------------------------------------------------------------------------
CREATE TABLE idempotency_keys (
    id                    VARCHAR(50) PRIMARY KEY,
    customer_id           VARCHAR(50) NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    operation_scope       VARCHAR(60) NOT NULL,
    idempotency_key_hash  CHAR(64) NOT NULL,
    request_hash          CHAR(64) NOT NULL,
    order_id              VARCHAR(50) REFERENCES orders(id) ON DELETE RESTRICT,
    response_snapshot     JSONB,
    status                VARCHAR(16) NOT NULL DEFAULT 'PROCESSING'
                          CHECK (status IN ('PROCESSING', 'COMPLETED', 'FAILED', 'EXPIRED')),
    expires_at            TIMESTAMPTZ NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type       VARCHAR(16) NOT NULL DEFAULT 'CUSTOMER'
                          CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id         VARCHAR(50),
    changed_by_type       VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                          CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id         VARCHAR(50),
    CONSTRAINT uq_idempotency_customer_scope_key
        UNIQUE (customer_id, operation_scope, idempotency_key_hash)
);
CREATE INDEX idx_idempotency_expiry ON idempotency_keys(expires_at);
CREATE INDEX idx_idempotency_order ON idempotency_keys(order_id);

-- ---------------------------------------------------------------------------
-- 12. AUDIT_LOGS - append-only change history.
-- table_name + record_id is a polymorphic reference, not a normal FK.
-- ---------------------------------------------------------------------------
CREATE TABLE audit_logs (
    id                  VARCHAR(50) PRIMARY KEY,
    table_name          VARCHAR(100) NOT NULL,
    record_id           VARCHAR(50) NOT NULL,
    action              VARCHAR(12) NOT NULL CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
    old_values          JSONB,
    new_values          JSONB,
    changed_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (changed_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    changed_by_id       VARCHAR(50),
    changed_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_type     VARCHAR(16) NOT NULL DEFAULT 'SYSTEM'
                        CHECK (created_by_type IN ('ADMIN', 'CUSTOMER', 'SYSTEM')),
    created_by_id       VARCHAR(50)
);
CREATE INDEX idx_audit_entity ON audit_logs(table_name, record_id, changed_at DESC);
CREATE INDEX idx_audit_actor ON audit_logs(changed_by_type, changed_by_id, changed_at DESC);
CREATE INDEX idx_audit_changed_at ON audit_logs(changed_at DESC);

-- ---------------------------------------------------------------------------
-- COMMON METADATA + AUDIT TRIGGERS
-- The application sets app.actor_type and app.actor_id transaction-locally.
-- audit_logs is excluded to avoid recursive audit entries.
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_row_metadata()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_actor_type VARCHAR(16);
    v_actor_id VARCHAR(50);
BEGIN
    v_actor_type := COALESCE(NULLIF(current_setting('app.actor_type', TRUE), ''), 'SYSTEM');
    v_actor_id := NULLIF(current_setting('app.actor_id', TRUE), '');

    NEW.updated_at := NOW();
    NEW.changed_by_type := v_actor_type;
    NEW.changed_by_id := v_actor_id;

    IF TG_OP = 'INSERT' THEN
        NEW.created_at := COALESCE(NEW.created_at, NOW());
        NEW.created_by_type := v_actor_type;
        NEW.created_by_id := v_actor_id;
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION write_audit_log()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_old JSONB;
    v_new JSONB;
    v_record_id VARCHAR(50);
    v_actor_type VARCHAR(16);
    v_actor_id VARCHAR(50);
    v_action VARCHAR(12);
    v_audit_id VARCHAR(50);
BEGIN
    v_actor_type := COALESCE(NULLIF(current_setting('app.actor_type', TRUE), ''), 'SYSTEM');
    v_actor_id := NULLIF(current_setting('app.actor_id', TRUE), '');

    IF TG_OP = 'INSERT' THEN
        v_new := to_jsonb(NEW);
        v_record_id := v_new ->> 'id';
        v_action := 'INSERT';
    ELSIF TG_OP = 'UPDATE' THEN
        v_old := to_jsonb(OLD);
        v_new := to_jsonb(NEW);
        v_record_id := v_new ->> 'id';
        v_action := 'UPDATE';
    ELSE
        v_old := to_jsonb(OLD);
        v_record_id := v_old ->> 'id';
        v_action := 'DELETE';
    END IF;

    -- Never copy credential, OTP, guest-token, idempotency or payment payloads
    -- into audit JSON. This also avoids retaining provider secrets in logs.
    IF v_old IS NOT NULL THEN
        v_old := v_old - ARRAY['password_hash', 'otp_hash', 'guest_token_hash',
                               'idempotency_key_hash', 'qr_payload',
                               'provider_response', 'response_snapshot'];
    END IF;
    IF v_new IS NOT NULL THEN
        v_new := v_new - ARRAY['password_hash', 'otp_hash', 'guest_token_hash',
                               'idempotency_key_hash', 'qr_payload',
                               'provider_response', 'response_snapshot'];
    END IF;

    -- Audit IDs are generated by the DB from a sequence-backed text value.
    -- This is an internal audit key; business-table IDs remain app-generated.
    v_audit_id := 'AUD-' || nextval('audit_log_id_seq')::TEXT;

    INSERT INTO audit_logs (
        id, table_name, record_id, action, old_values, new_values,
        changed_by_type, changed_by_id, created_by_type, created_by_id
    ) VALUES (
        v_audit_id, TG_TABLE_NAME, v_record_id, v_action, v_old, v_new,
        v_actor_type, v_actor_id, v_actor_type, v_actor_id
    );

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE SEQUENCE audit_log_id_seq START 1;

DO $$
DECLARE
    t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY[
        'admins', 'customers', 'otp_verifications', 'products', 'carts',
        'cart_items', 'orders', 'order_items', 'payments',
        'inventory_reservations', 'idempotency_keys'
    ] LOOP
        EXECUTE format(
            'CREATE TRIGGER trg_%I_metadata BEFORE INSERT OR UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION set_row_metadata()',
            t, t
        );
        EXECUTE format(
            'CREATE TRIGGER trg_%I_audit AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION write_audit_log()',
            t, t
        );
    END LOOP;
END;
$$;

-- Prevent application-level UPDATE/DELETE of audit_logs through permissions
-- when creating the production database role. Do not expose these endpoints.

COMMIT;

-- ============================================================================
-- RELATIONSHIP SUMMARY
-- admins: independent
-- customers: independent
-- otp_verifications.customer_id -> customers.id (nullable before registration)
-- carts.customer_id -> customers.id (nullable for guest carts)
-- cart_items.cart_id -> carts.id
-- cart_items.product_id -> products.id
-- orders.customer_id -> customers.id
-- orders.cart_id -> carts.id (optional source cart)
-- order_items.order_id -> orders.id
-- order_items.product_id -> products.id
-- payments.order_id -> orders.id
-- inventory_reservations.order_id -> orders.id
-- inventory_reservations.product_id -> products.id
-- idempotency_keys.customer_id -> customers.id
-- idempotency_keys.order_id -> orders.id (nullable while processing)
-- audit_logs.table_name + record_id -> polymorphic reference to a business row
-- ============================================================================
