-- Core tenancy and authentication
CREATE TABLE projects (
    id uuid PRIMARY KEY,
    name varchar(120) NOT NULL UNIQUE,
    legal_entity_country varchar(2) NOT NULL DEFAULT 'US',
    currency varchar(3) NOT NULL DEFAULT 'USD',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auth_tokens (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    name varchar(100) NOT NULL,
    token_value varchar(255) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_auth_tokens_project UNIQUE (project_id),
    CONSTRAINT uk_auth_tokens_value UNIQUE (token_value),
    CONSTRAINT fk_auth_tokens_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

-- Application users authenticated with JWT access tokens
CREATE TABLE users (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    email varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    full_name varchar(120) NOT NULL,
    role varchar(30) NOT NULL DEFAULT 'OWNER',
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

CREATE INDEX idx_users_project ON users (project_id);

CREATE TABLE app_settings (
    setting_key varchar(100) PRIMARY KEY,
    setting_value varchar(500) NOT NULL,
    description varchar(255),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- Billable metrics and charging
CREATE TABLE billable_metrics (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    name varchar(120) NOT NULL,
    code varchar(80) NOT NULL,
    invoiceable boolean NOT NULL DEFAULT true,
    aggregation_property varchar(120),
    reset_on_renewal boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_billable_metrics_project_code UNIQUE (project_id, code),
    CONSTRAINT fk_billable_metrics_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

CREATE TABLE plans (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    name varchar(120) NOT NULL,
    code varchar(80) NOT NULL,
    currency varchar(3) NOT NULL,
    fixed_cost numeric(19, 2) NOT NULL DEFAULT 0,
    payment_mode varchar(20) NOT NULL DEFAULT 'RECURRING',
    interval_type varchar(20),
    interval_count integer NOT NULL DEFAULT 1,
    trial_days integer,
    due_days integer NOT NULL DEFAULT 0,
    success_redirect_url varchar(512),
    is_default boolean NOT NULL DEFAULT false,
    sort_order integer NOT NULL DEFAULT 0,
    plan_kind varchar(20) NOT NULL DEFAULT 'MEMBERSHIP',
    entries_per_purchase integer NOT NULL DEFAULT 0,
    meta jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_plans_project_code UNIQUE (project_id, code),
    CONSTRAINT fk_plans_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_plans_fixed_cost_non_negative CHECK (fixed_cost >= 0),
    CONSTRAINT ck_plans_interval_count_positive CHECK (interval_count >= 1)
);

CREATE TABLE charges (
    id uuid PRIMARY KEY,
    plan_id uuid NOT NULL,
    billable_metric_id uuid NOT NULL,
    charge_model varchar(30) NOT NULL,
    properties jsonb NOT NULL DEFAULT '{}'::jsonb,
    grace_percentage numeric(5, 2) NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_charges_plan_metric UNIQUE (plan_id, billable_metric_id),
    CONSTRAINT fk_charges_plan FOREIGN KEY (plan_id) REFERENCES plans (id) ON DELETE CASCADE,
    CONSTRAINT fk_charges_metric FOREIGN KEY (billable_metric_id) REFERENCES billable_metrics (id)
);

CREATE TABLE tax_rates (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    currency varchar(3) NOT NULL,
    label varchar(120) NOT NULL,
    percentage numeric(5, 2) NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_tax_rates_project_currency UNIQUE (project_id, currency),
    CONSTRAINT fk_tax_rates_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

-- Coupons and redemptions
CREATE TABLE coupons (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    code varchar(80) NOT NULL,
    name varchar(120) NOT NULL,
    type varchar(20) NOT NULL,
    max_redemptions integer,
    unit numeric(19, 2) NOT NULL DEFAULT 0,
    start_date timestamptz NOT NULL,
    expiry_date timestamptz NOT NULL,
    currency varchar(3) NOT NULL,
    is_active boolean NOT NULL DEFAULT true,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_coupons_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_coupons_unit_non_negative CHECK (unit >= 0)
);

CREATE INDEX idx_coupons_project_created ON coupons (project_id, created_at);
CREATE INDEX idx_coupons_project_code ON coupons (project_id, code);
CREATE UNIQUE INDEX uk_coupons_project_code_active ON coupons (project_id, code) WHERE deleted_at IS NULL;

-- Customers, wallet, and referrals
CREATE TABLE customers (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    external_id varchar(120) NOT NULL,
    name varchar(120) NOT NULL,
    email varchar(255) NOT NULL,
    address varchar(500),
    referral_code varchar(32) NOT NULL,
    referred_by_customer_id uuid,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_customers_project_external UNIQUE (project_id, external_id),
    CONSTRAINT uk_customers_project_email UNIQUE (project_id, email),
    CONSTRAINT uk_customers_project_referral_code UNIQUE (project_id, referral_code),
    CONSTRAINT fk_customers_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_customers_referred_by FOREIGN KEY (referred_by_customer_id) REFERENCES customers (id) ON DELETE SET NULL
);

CREATE INDEX idx_customers_project_referred_by ON customers (project_id, referred_by_customer_id);

CREATE TABLE wallet_accounts (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    available_units numeric(19, 2) NOT NULL DEFAULT 0,
    held_units numeric(19, 2) NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_wallet_accounts_project_customer UNIQUE (project_id, customer_id),
    CONSTRAINT fk_wallet_accounts_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_wallet_accounts_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT ck_wallet_accounts_balances_non_negative CHECK (available_units >= 0 AND held_units >= 0)
);

CREATE TABLE wallet_ledger_entries (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    wallet_account_id uuid NOT NULL,
    transaction_type varchar(40) NOT NULL,
    amount numeric(19, 2) NOT NULL DEFAULT 0,
    available_delta numeric(19, 2) NOT NULL DEFAULT 0,
    held_delta numeric(19, 2) NOT NULL DEFAULT 0,
    available_after numeric(19, 2) NOT NULL DEFAULT 0,
    held_after numeric(19, 2) NOT NULL DEFAULT 0,
    idempotency_key varchar(160) NOT NULL,
    reference_type varchar(50),
    reference_id uuid,
    description varchar(255),
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_wallet_ledger_project_idempotency UNIQUE (project_id, idempotency_key),
    CONSTRAINT fk_wallet_ledger_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_wallet_ledger_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_wallet_ledger_account FOREIGN KEY (wallet_account_id) REFERENCES wallet_accounts (id) ON DELETE CASCADE
);

CREATE INDEX idx_wallet_ledger_customer_created ON wallet_ledger_entries (project_id, customer_id, created_at);

CREATE TABLE referrals (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    referrer_customer_id uuid NOT NULL,
    referee_customer_id uuid NOT NULL,
    referral_code varchar(32) NOT NULL,
    referee_reward_units numeric(19, 2) NOT NULL DEFAULT 0,
    referrer_reward_units numeric(19, 2) NOT NULL DEFAULT 0,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    rewarded_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_referrals_project_referee UNIQUE (project_id, referee_customer_id),
    CONSTRAINT uk_referrals_project_code_referee UNIQUE (project_id, referral_code, referee_customer_id),
    CONSTRAINT fk_referrals_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_referrals_referrer FOREIGN KEY (referrer_customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_referrals_referee FOREIGN KEY (referee_customer_id) REFERENCES customers (id) ON DELETE CASCADE
);

CREATE INDEX idx_referrals_project_referrer ON referrals (project_id, referrer_customer_id);

-- Memberships
CREATE TABLE memberships (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    plan_id uuid NOT NULL,
    subscription_id varchar(255),
    membership_date date NOT NULL,
    expiry_date date,
    canceled_on date,
    is_active boolean NOT NULL DEFAULT true,
    sort_order integer NOT NULL DEFAULT 0,
    charge numeric(19, 2) NOT NULL DEFAULT 0,
    meta jsonb NOT NULL DEFAULT '{}'::jsonb,
    usage jsonb NOT NULL DEFAULT '{}'::jsonb,
    invoice_id varchar(80),
    currency varchar(3),
    ticket_entries integer NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_memberships_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_memberships_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_memberships_plan FOREIGN KEY (plan_id) REFERENCES plans (id)
);

CREATE INDEX idx_memberships_customer_active ON memberships (customer_id, is_active);
CREATE INDEX idx_memberships_expiry ON memberships (expiry_date);

-- Checkout transactions, invoices, and coupon redemptions
CREATE TABLE transactions (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    membership_id uuid,
    plan_id uuid NOT NULL,
    invoice_id uuid,
    coupon_id uuid,
    coupon_code varchar(80),
    plan_code varchar(80) NOT NULL,
    plan_name varchar(120) NOT NULL,
    transaction_code varchar(60) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    amount numeric(19, 2) NOT NULL DEFAULT 0,
    subtotal_amount numeric(19, 2) NOT NULL DEFAULT 0,
    discount_amount numeric(19, 2) NOT NULL DEFAULT 0,
    tax_amount numeric(19, 2) NOT NULL DEFAULT 0,
    wallet_debited_units numeric(19, 2) NOT NULL DEFAULT 0,
    currency varchar(3) NOT NULL,
    idempotency_key varchar(160) NOT NULL,
    wallet_ledger_entry_id uuid,
    description varchar(255),
    completed_at timestamptz,
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_transactions_project_idempotency UNIQUE (project_id, idempotency_key),
    CONSTRAINT uk_transactions_project_code UNIQUE (project_id, transaction_code),
    CONSTRAINT fk_transactions_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_transactions_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_transactions_plan FOREIGN KEY (plan_id) REFERENCES plans (id)
);

CREATE INDEX idx_transactions_project_customer ON transactions (project_id, customer_id, created_at);

CREATE TABLE invoices (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    membership_id uuid NOT NULL,
    transaction_id uuid NOT NULL,
    invoice_number varchar(60) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'PAID',
    issued_date date NOT NULL,
    due_date date NOT NULL,
    currency varchar(3) NOT NULL,
    subtotal_amount numeric(19, 2) NOT NULL DEFAULT 0,
    discount_amount numeric(19, 2) NOT NULL DEFAULT 0,
    tax_amount numeric(19, 2) NOT NULL DEFAULT 0,
    total_amount numeric(19, 2) NOT NULL DEFAULT 0,
    line_items jsonb NOT NULL DEFAULT '[]'::jsonb,
    paid_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_invoices_project_number UNIQUE (project_id, invoice_number),
    CONSTRAINT uk_invoices_transaction UNIQUE (transaction_id),
    CONSTRAINT fk_invoices_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoices_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoices_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id) ON DELETE CASCADE
);

CREATE INDEX idx_invoices_project_customer ON invoices (project_id, customer_id);

CREATE TABLE coupon_redemptions (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    coupon_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    transaction_id uuid NOT NULL,
    redeemed_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_coupon_redemptions_coupon_customer UNIQUE (project_id, coupon_id, customer_id),
    CONSTRAINT fk_coupon_redemptions_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_coupon_redemptions_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id) ON DELETE CASCADE,
    CONSTRAINT fk_coupon_redemptions_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_coupon_redemptions_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id) ON DELETE CASCADE
);

CREATE INDEX idx_coupon_redemptions_coupon ON coupon_redemptions (project_id, coupon_id);

-- Outbound webhooks
CREATE TABLE webhook_endpoints (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    url varchar(1024) NOT NULL,
    description varchar(255),
    secret varchar(128) NOT NULL,
    active boolean NOT NULL DEFAULT true,
    event_types jsonb NOT NULL DEFAULT '[]'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_webhook_endpoints_project_url UNIQUE (project_id, url),
    CONSTRAINT fk_webhook_endpoints_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

CREATE TABLE webhook_deliveries (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    endpoint_id uuid NOT NULL,
    event_type varchar(60) NOT NULL,
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL,
    delivered_at timestamptz,
    response_status integer,
    last_error varchar(1000),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_webhook_deliveries_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_webhook_deliveries_endpoint FOREIGN KEY (endpoint_id) REFERENCES webhook_endpoints (id) ON DELETE CASCADE
);

CREATE INDEX idx_webhook_deliveries_due ON webhook_deliveries (status, next_attempt_at);
CREATE INDEX idx_webhook_deliveries_project_created ON webhook_deliveries (project_id, created_at);

-- Usage events
CREATE TABLE usage_events (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    billable_metric_id uuid NOT NULL,
    membership_id uuid NOT NULL,
    event_timestamp timestamptz NOT NULL,
    operation varchar(20) NOT NULL,
    units numeric(19, 2) NOT NULL DEFAULT 0,
    units_used numeric(19, 2) NOT NULL DEFAULT 0,
    available_units numeric(19, 2),
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_usage_events_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_usage_events_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_usage_events_metric FOREIGN KEY (billable_metric_id) REFERENCES billable_metrics (id),
    CONSTRAINT fk_usage_events_membership FOREIGN KEY (membership_id) REFERENCES memberships (id) ON DELETE CASCADE
);

CREATE INDEX idx_usage_events_project_customer ON usage_events (project_id, customer_id, event_timestamp);
CREATE INDEX idx_usage_events_project_metric ON usage_events (project_id, billable_metric_id);

-- Betting
CREATE TABLE bet_events (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    name varchar(200) NOT NULL,
    description varchar(1000),
    starts_at timestamptz NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'OPEN',
    settled_at timestamptz,
    canceled_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_bet_events_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
);

CREATE INDEX idx_bet_events_project_status_start ON bet_events (project_id, status, starts_at);
CREATE INDEX idx_bet_events_project_created ON bet_events (project_id, created_at);

CREATE TABLE bet_markets (
    id uuid PRIMARY KEY,
    event_id uuid NOT NULL,
    name varchar(200) NOT NULL,
    sort_order integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_bet_markets_event FOREIGN KEY (event_id) REFERENCES bet_events (id) ON DELETE CASCADE
);

CREATE INDEX idx_bet_markets_event_sort ON bet_markets (event_id, sort_order);

CREATE TABLE bet_selections (
    id uuid PRIMARY KEY,
    market_id uuid NOT NULL,
    name varchar(200) NOT NULL,
    odds numeric(19, 4) NOT NULL,
    result varchar(20) NOT NULL DEFAULT 'PENDING',
    is_active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_bet_selections_market FOREIGN KEY (market_id) REFERENCES bet_markets (id) ON DELETE CASCADE,
    CONSTRAINT ck_bet_selections_odds_positive CHECK (odds > 0)
);

CREATE INDEX idx_bet_selections_market ON bet_selections (market_id);

CREATE TABLE bets (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    event_id uuid NOT NULL,
    event_name varchar(200) NOT NULL,
    market_id uuid NOT NULL,
    market_name varchar(200) NOT NULL,
    selection_id uuid NOT NULL,
    selection_name varchar(200) NOT NULL,
    stake_units numeric(19, 2) NOT NULL,
    odds numeric(19, 4) NOT NULL,
    potential_payout numeric(19, 2) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'OPEN',
    idempotency_key varchar(160) NOT NULL,
    hold_ledger_entry_id uuid,
    settlement_ledger_entry_id uuid,
    placed_at timestamptz NOT NULL,
    settled_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_bets_project_idempotency UNIQUE (project_id, idempotency_key),
    CONSTRAINT fk_bets_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_bets_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_bets_event FOREIGN KEY (event_id) REFERENCES bet_events (id),
    CONSTRAINT fk_bets_market FOREIGN KEY (market_id) REFERENCES bet_markets (id),
    CONSTRAINT fk_bets_selection FOREIGN KEY (selection_id) REFERENCES bet_selections (id),
    CONSTRAINT ck_bets_stake_positive CHECK (stake_units > 0),
    CONSTRAINT ck_bets_payout_non_negative CHECK (potential_payout >= 0)
);

CREATE INDEX idx_bets_project_customer_created ON bets (project_id, customer_id, created_at);
CREATE INDEX idx_bets_project_event_status ON bets (project_id, event_id, status);
