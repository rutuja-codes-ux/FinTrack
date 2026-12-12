-- FinTrack V2 Upgrade Schema: Merchant learning, Tax tags, E2E notes, Bills, Cards, Loans, Net Worth, Splits 2.0, App Lock

ALTER TABLE users ADD COLUMN pin_hash VARCHAR(255);
ALTER TABLE users ADD COLUMN webauthn_credential_id VARCHAR(255);
ALTER TABLE users ADD COLUMN webauthn_public_key TEXT;
ALTER TABLE users ADD COLUMN auto_lock_minutes INTEGER NOT NULL DEFAULT 5;

ALTER TABLE refresh_tokens ADD COLUMN device_label VARCHAR(160);
ALTER TABLE refresh_tokens ADD COLUMN ip_address VARCHAR(64);
ALTER TABLE refresh_tokens ADD COLUMN last_used_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE transactions ADD COLUMN tax_tag VARCHAR(30);
ALTER TABLE transactions ADD COLUMN is_encrypted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE transactions ADD COLUMN encrypted_note TEXT;

ALTER TABLE recurring_rules ADD COLUMN is_bill BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE recurring_rules ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

ALTER TABLE goals ADD COLUMN auto_allocate_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE goals ADD COLUMN is_emergency_fund BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE split_groups ADD COLUMN settlement_history_json TEXT;
ALTER TABLE split_expenses ADD COLUMN split_mode VARCHAR(20) NOT NULL DEFAULT 'EQUAL';

CREATE TABLE merchant_category_mappings (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    merchant_key VARCHAR(160) NOT NULL,
    category_id UUID NOT NULL REFERENCES categories(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_merchant_mapping_user_key UNIQUE (user_id, merchant_key)
);
CREATE INDEX idx_merchant_mapping_user ON merchant_category_mappings(user_id);

CREATE TABLE credit_cards (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    account_id UUID REFERENCES accounts(id) ON DELETE SET NULL,
    name VARCHAR(100) NOT NULL,
    last_four VARCHAR(4) NOT NULL,
    credit_limit NUMERIC(15, 2) NOT NULL,
    current_balance NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    statement_balance NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    minimum_due NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    billing_cycle_day INTEGER NOT NULL,
    due_day INTEGER NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    color VARCHAR(20) NOT NULL DEFAULT '#6366F1',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_credit_cards_user ON credit_cards(user_id);

CREATE TABLE loans (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    lender VARCHAR(120),
    principal_amount NUMERIC(15, 2) NOT NULL,
    remaining_principal NUMERIC(15, 2) NOT NULL,
    annual_interest_rate NUMERIC(6, 3) NOT NULL,
    tenure_months INTEGER NOT NULL,
    emi_amount NUMERIC(15, 2) NOT NULL,
    start_date DATE NOT NULL,
    next_due_date DATE NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_loans_user ON loans(user_id);

CREATE TABLE assets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    asset_type VARCHAR(30) NOT NULL,
    current_value NUMERIC(15, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_assets_user ON assets(user_id);

CREATE TABLE net_worth_snapshots (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    snapshot_month INTEGER NOT NULL,
    snapshot_year INTEGER NOT NULL,
    total_assets NUMERIC(15, 2) NOT NULL,
    total_liabilities NUMERIC(15, 2) NOT NULL,
    net_worth NUMERIC(15, 2) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_net_worth_period UNIQUE (user_id, snapshot_month, snapshot_year)
);
CREATE INDEX idx_net_worth_user ON net_worth_snapshots(user_id);
