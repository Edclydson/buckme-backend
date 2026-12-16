CREATE TABLE users (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    buck_tag VARCHAR(40) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    avatar_color VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id),
    account_number VARCHAR(20) NOT NULL UNIQUE,
    checking_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    savings_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    pocket_cash NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    savings_locked BOOLEAN NOT NULL DEFAULT TRUE,
    tier VARCHAR(30) NOT NULL DEFAULT 'STARTER',
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE virtual_cards (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE REFERENCES accounts(id),
    holder_name VARCHAR(80) NOT NULL,
    card_number VARCHAR(19) NOT NULL UNIQUE,
    cvv VARCHAR(4) NOT NULL,
    expiry_month INT NOT NULL,
    expiry_year INT NOT NULL,
    spending_limit NUMERIC(19, 2) NOT NULL DEFAULT 5000.00,
    frozen BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE transactions (
    id UUID PRIMARY KEY,
    idempotency_key VARCHAR(120) UNIQUE,
    account_id UUID NOT NULL REFERENCES accounts(id),
    counterparty_account_id UUID REFERENCES accounts(id),
    counterparty_tag VARCHAR(60),
    counterparty_name VARCHAR(120),
    type VARCHAR(40) NOT NULL,
    direction VARCHAR(12) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    balance_after NUMERIC(19, 2) NOT NULL,
    description VARCHAR(240),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_transactions_account_created ON transactions (account_id, created_at DESC);
CREATE INDEX idx_users_buck_tag ON users (buck_tag);
