-- =============================================================================
-- NearFlow Multi-Tenant Supabase (PostgreSQL) Schema & RLS Security Lockdown
-- =============================================================================
-- Paste and execute this entire script inside Supabase Dashboard -> SQL Editor.
-- Safe to re-run (all CREATE / INDEX / RLS statements are idempotent).
--
-- Backend Ktor JDBC Connection String for Supabase:
--   Transaction Pooler (port 6543, recommended with prepareThreshold=0):
--     DATABASE_URL=jdbc:postgresql://<pooler-host>:6543/postgres?sslmode=require&prepareThreshold=0
--   Session Pooler (port 5432):
--     DATABASE_URL=jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require
--   DATABASE_USER=postgres.<project-ref>
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.shops (
    id VARCHAR(64) PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name_en VARCHAR(160) NOT NULL,
    name_ta VARCHAR(160) NOT NULL,
    area_en VARCHAR(160) NOT NULL,
    area_ta VARCHAR(160) NOT NULL,
    address TEXT NOT NULL DEFAULT '',
    phone VARCHAR(32) NOT NULL DEFAULT '',
    invite_link TEXT NOT NULL,
    subscription_plan_name VARCHAR(80) NOT NULL DEFAULT '14-Day Free Trial',
    trial_days_remaining INT NOT NULL DEFAULT 14 CHECK (trial_days_remaining >= 0),
    is_read_only BOOLEAN NOT NULL DEFAULT FALSE,
    is_demo_data_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    owner_email VARCHAR(160) NOT NULL DEFAULT '',
    is_owner_signed_up BOOLEAN NOT NULL DEFAULT FALSE,
    delivery_areas_csv TEXT NOT NULL DEFAULT '',
    order_seq INT NOT NULL DEFAULT 1001 CHECK (order_seq >= 1)
);

CREATE TABLE IF NOT EXISTS public.shop_staff (
    id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_shop_staff_shop_id ON public.shop_staff(shop_id);

CREATE TABLE IF NOT EXISTS public.shop_memberships (
    id VARCHAR(96) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id VARCHAR(64) NOT NULL,
    phone VARCHAR(32) NOT NULL,
    role VARCHAR(32) NOT NULL CHECK (role IN ('OWNER', 'STAFF', 'DELIVERY', 'CUSTOMER')),
    created_at_ms BIGINT NOT NULL,
    CONSTRAINT uq_membership_shop_phone UNIQUE (shop_id, phone)
);
CREATE INDEX IF NOT EXISTS idx_shop_memberships_shop_id ON public.shop_memberships(shop_id);
CREATE INDEX IF NOT EXISTS idx_shop_memberships_user_id ON public.shop_memberships(user_id);

CREATE TABLE IF NOT EXISTS public.categories (
    id VARCHAR(96) PRIMARY KEY,
    external_id VARCHAR(64) NOT NULL,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    name_en VARCHAR(120) NOT NULL,
    name_ta VARCHAR(120) NOT NULL,
    art_type VARCHAR(32) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_categories_shop_id ON public.categories(shop_id);

CREATE TABLE IF NOT EXISTS public.products (
    id VARCHAR(96) PRIMARY KEY,
    external_id VARCHAR(64) NOT NULL,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    category_id VARCHAR(64) NOT NULL,
    name_en VARCHAR(160) NOT NULL,
    name_ta VARCHAR(160) NOT NULL,
    unit_en VARCHAR(64) NOT NULL,
    unit_ta VARCHAR(64) NOT NULL,
    price_inr INT NOT NULL CHECK (price_inr > 0),
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    stock_count INT NOT NULL DEFAULT 0 CHECK (stock_count >= 0),
    reorder_level INT NOT NULL DEFAULT 10 CHECK (reorder_level >= 0),
    nearest_expiry_days INT NULL
);
CREATE INDEX IF NOT EXISTS idx_products_shop_id ON public.products(shop_id);

CREATE TABLE IF NOT EXISTS public.inventory_batches (
    id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    product_id VARCHAR(64) NOT NULL,
    batch_code VARCHAR(64) NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    expiry_date_label VARCHAR(64) NOT NULL,
    days_to_expiry INT NOT NULL CHECK (days_to_expiry >= 0)
);
CREATE INDEX IF NOT EXISTS idx_batches_shop_id ON public.inventory_batches(shop_id);

CREATE TABLE IF NOT EXISTS public.consumables (
    id VARCHAR(96) PRIMARY KEY,
    external_id VARCHAR(64) NOT NULL,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    name_en VARCHAR(120) NOT NULL,
    name_ta VARCHAR(120) NOT NULL,
    quantity INT NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    unit_en VARCHAR(64) NOT NULL,
    unit_ta VARCHAR(64) NOT NULL,
    reorder_level INT NOT NULL DEFAULT 50 CHECK (reorder_level >= 0)
);
CREATE INDEX IF NOT EXISTS idx_consumables_shop_id ON public.consumables(shop_id);

CREATE TABLE IF NOT EXISTS public.customers (
    id VARCHAR(96) PRIMARY KEY,
    external_id VARCHAR(64) NOT NULL,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id VARCHAR(64) NULL,
    name VARCHAR(160) NOT NULL DEFAULT '',
    phone VARCHAR(32) NOT NULL DEFAULT '',
    area_en VARCHAR(120) NOT NULL DEFAULT '',
    area_ta VARCHAR(120) NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '',
    outstanding_balance_inr INT NOT NULL DEFAULT 0,
    empty_cans_held INT NOT NULL DEFAULT 0 CHECK (empty_cans_held >= 0),
    empty_cans_returned_total INT NOT NULL DEFAULT 0 CHECK (empty_cans_returned_total >= 0),
    deposit_per_can_inr INT NOT NULL DEFAULT 150 CHECK (deposit_per_can_inr >= 0),
    cans_this_month INT NOT NULL DEFAULT 0 CHECK (cans_this_month >= 0),
    is_phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    is_inactive BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS idx_customers_shop_id ON public.customers(shop_id);
CREATE INDEX IF NOT EXISTS idx_customers_user_id ON public.customers(user_id);

CREATE TABLE IF NOT EXISTS public.orders (
    id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    order_number VARCHAR(32) NOT NULL,
    customer_id VARCHAR(64) NOT NULL,
    customer_name VARCHAR(160) NOT NULL,
    customer_phone VARCHAR(32) NOT NULL,
    area_en VARCHAR(120) NOT NULL,
    area_ta VARCHAR(120) NOT NULL,
    address TEXT NOT NULL,
    total_inr INT NOT NULL CHECK (total_inr >= 0),
    status VARCHAR(32) NOT NULL CHECK (status IN ('PLACED', 'CONFIRMED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED')),
    payment_mode VARCHAR(32) NOT NULL,
    slot_en VARCHAR(64) NOT NULL,
    slot_ta VARCHAR(64) NOT NULL,
    created_at_label VARCHAR(64) NOT NULL,
    assigned_to_name VARCHAR(120) NULL,
    empty_cans_returned INT NOT NULL DEFAULT 0 CHECK (empty_cans_returned >= 0),
    cash_collected_inr INT NOT NULL DEFAULT 0 CHECK (cash_collected_inr >= 0),
    rating INT NULL CHECK (rating IS NULL OR (rating BETWEEN 1 AND 5)),
    created_seq BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_orders_shop_seq ON public.orders(shop_id, created_seq DESC);

CREATE TABLE IF NOT EXISTS public.order_items (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL REFERENCES public.orders(id) ON DELETE CASCADE,
    product_id VARCHAR(64) NOT NULL,
    product_name_en VARCHAR(160) NOT NULL,
    product_name_ta VARCHAR(160) NOT NULL,
    unit_price_inr INT NOT NULL CHECK (unit_price_inr > 0),
    quantity INT NOT NULL CHECK (quantity > 0)
);
CREATE INDEX IF NOT EXISTS idx_order_items_order_id ON public.order_items(order_id);

CREATE TABLE IF NOT EXISTS public.recurring_plans (
    id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    customer_id VARCHAR(64) NOT NULL,
    product_id VARCHAR(64) NOT NULL,
    product_name_en VARCHAR(160) NOT NULL,
    product_name_ta VARCHAR(160) NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    day_en VARCHAR(64) NOT NULL,
    day_ta VARCHAR(64) NOT NULL,
    slot_en VARCHAR(64) NOT NULL,
    slot_ta VARCHAR(64) NOT NULL,
    schedule_en VARCHAR(160) NOT NULL,
    schedule_ta VARCHAR(160) NOT NULL,
    next_delivery_en VARCHAR(120) NOT NULL,
    next_delivery_ta VARCHAR(120) NOT NULL,
    is_paused BOOLEAN NOT NULL DEFAULT FALSE,
    paused_until_label VARCHAR(64) NULL,
    skipped_next BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS idx_recurring_plans_shop_id ON public.recurring_plans(shop_id);

CREATE TABLE IF NOT EXISTS public.ledger_entries (
    id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    customer_id VARCHAR(64) NOT NULL,
    date_label VARCHAR(64) NOT NULL,
    desc_en VARCHAR(200) NOT NULL,
    desc_ta VARCHAR(200) NOT NULL,
    amount_inr INT NOT NULL,
    entry_type VARCHAR(32) NOT NULL,
    payment_channel VARCHAR(32) NULL,
    created_seq BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ledger_shop_seq ON public.ledger_entries(shop_id, created_seq DESC);

CREATE TABLE IF NOT EXISTS public.expenses (
    id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    cat_en VARCHAR(120) NOT NULL,
    cat_ta VARCHAR(120) NOT NULL,
    amount_inr INT NOT NULL CHECK (amount_inr > 0),
    date_label VARCHAR(64) NOT NULL,
    note TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_expenses_shop_id ON public.expenses(shop_id);

CREATE TABLE IF NOT EXISTS public.onboarding_steps (
    id VARCHAR(96) PRIMARY KEY,
    external_id VARCHAR(32) NOT NULL,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    title_en VARCHAR(160) NOT NULL,
    title_ta VARCHAR(160) NOT NULL,
    is_done BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS idx_onboarding_steps_shop_id ON public.onboarding_steps(shop_id);

-- OTP Auth, Refresh Token Rotation & Session Revocation
CREATE TABLE IF NOT EXISTS public.otp_challenges (
    phone VARCHAR(32) PRIMARY KEY,
    shop_code VARCHAR(32) NOT NULL,
    otp_hash VARCHAR(64) NOT NULL,
    expires_at_ms BIGINT NOT NULL,
    wrong_attempts INT NOT NULL DEFAULT 0 CHECK (wrong_attempts >= 0)
);
CREATE INDEX IF NOT EXISTS idx_otp_expires ON public.otp_challenges(expires_at_ms);

CREATE TABLE IF NOT EXISTS public.refresh_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    family_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    shop_id VARCHAR(64) NOT NULL,
    role VARCHAR(32) NOT NULL,
    device_id VARCHAR(128) NOT NULL,
    expires_at_ms BIGINT NOT NULL,
    is_used BOOLEAN NOT NULL DEFAULT FALSE,
    is_revoked BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS idx_refresh_family ON public.refresh_tokens(family_id);
CREATE INDEX IF NOT EXISTS idx_refresh_user ON public.refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_expires ON public.refresh_tokens(expires_at_ms);

CREATE TABLE IF NOT EXISTS public.revoked_sessions (
    family_id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    revoked_at_ms BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_revoked_sessions_user_id ON public.revoked_sessions(user_id);

-- Payment Security (Razorpay Subscription Transactions, Idempotency & Webhook Deduplication)
CREATE TABLE IF NOT EXISTS public.payment_transactions (
    tx_id VARCHAR(64) PRIMARY KEY,
    shop_id VARCHAR(64) NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id VARCHAR(64) NOT NULL,
    merchant_id VARCHAR(64) NOT NULL,
    razorpay_order_id VARCHAR(80) NOT NULL UNIQUE,
    razorpay_payment_id VARCHAR(80) NULL UNIQUE,
    razorpay_signature VARCHAR(128) NULL,
    token_id VARCHAR(80) NULL,
    plan_id VARCHAR(32) NOT NULL,
    is_annual BOOLEAN NOT NULL DEFAULT FALSE,
    expected_amount_paise BIGINT NOT NULL CHECK (expected_amount_paise > 0),
    currency VARCHAR(8) NOT NULL DEFAULT 'INR',
    status VARCHAR(24) NOT NULL DEFAULT 'CREATED' CHECK (status IN ('CREATED', 'CAPTURED', 'REFUNDED', 'FAILED')),
    idempotency_key VARCHAR(128) NOT NULL,
    created_at_ms BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_payment_tx_shop_id ON public.payment_transactions(shop_id);

CREATE TABLE IF NOT EXISTS public.payment_idempotency_keys (
    idempotency_key VARCHAR(128) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    endpoint VARCHAR(96) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INT NOT NULL,
    response_body TEXT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    expires_at_ms BIGINT NOT NULL,
    PRIMARY KEY (idempotency_key, user_id, endpoint)
);
CREATE INDEX IF NOT EXISTS idx_payment_idempotency_expires ON public.payment_idempotency_keys(expires_at_ms);

CREATE TABLE IF NOT EXISTS public.processed_webhook_events (
    event_id VARCHAR(128) PRIMARY KEY,
    event_type VARCHAR(64) NOT NULL,
    processed_at_ms BIGINT NOT NULL
);

-- =============================================================================
-- Supabase PostgREST Lockdown: Enable RLS & Revoke anon / authenticated Access
-- NearFlow backend accesses PostgreSQL directly with server credentials; the
-- Supabase public REST API (anon/authenticated) must have zero table exposure.
-- =============================================================================

DO $$
DECLARE
    tbl TEXT;
    all_tables TEXT[] := ARRAY[
        'shops',
        'shop_staff',
        'shop_memberships',
        'categories',
        'products',
        'inventory_batches',
        'consumables',
        'customers',
        'orders',
        'order_items',
        'recurring_plans',
        'ledger_entries',
        'expenses',
        'onboarding_steps',
        'otp_challenges',
        'refresh_tokens',
        'revoked_sessions',
        'payment_transactions',
        'payment_idempotency_keys',
        'processed_webhook_events'
    ];
BEGIN
    FOREACH tbl IN ARRAY all_tables LOOP
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', tbl);
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
            EXECUTE format('DROP POLICY IF EXISTS nearflow_service_role_all ON public.%I', tbl);
            EXECUTE format(
                'CREATE POLICY nearflow_service_role_all ON public.%I FOR ALL TO service_role USING (true) WITH CHECK (true)',
                tbl
            );
        END IF;
    END LOOP;

    EXECUTE 'REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM PUBLIC';
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        EXECUTE 'REVOKE ALL ON ALL TABLES IN SCHEMA public FROM anon';
        EXECUTE 'REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM anon';
        EXECUTE 'REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM anon';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM anon';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM anon';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM anon';
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        EXECUTE 'REVOKE ALL ON ALL TABLES IN SCHEMA public FROM authenticated';
        EXECUTE 'REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM authenticated';
        EXECUTE 'REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM authenticated';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM authenticated';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM authenticated';
        EXECUTE 'ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM authenticated';
    END IF;
END $$;
