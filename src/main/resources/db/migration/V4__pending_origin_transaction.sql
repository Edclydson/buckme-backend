-- Links a pending BuckPix to the sender's debit, so that declining it can refund the sender.
-- Null for rows created before this migration, which never debited anyone.
ALTER TABLE pending_transactions ADD COLUMN origin_transaction_id UUID;
ALTER TABLE pending_transactions ADD CONSTRAINT fk_pending_origin_transaction
    FOREIGN KEY (origin_transaction_id) REFERENCES transactions (id);
ALTER TABLE pending_transactions ADD CONSTRAINT uq_pending_origin_transaction UNIQUE (origin_transaction_id);
