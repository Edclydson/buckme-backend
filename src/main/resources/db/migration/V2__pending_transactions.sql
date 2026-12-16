CREATE TABLE pending_transactions (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts(id),
    sender_name VARCHAR(120) NOT NULL,
    sender_tag VARCHAR(60) NOT NULL,
    sender_avatar_color VARCHAR(32) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    description VARCHAR(240),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    resolved_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_pending_account_status ON pending_transactions (account_id, status, created_at DESC);
