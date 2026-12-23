-- A refund that does not fit under the sender's cap waits as a pending of its own, sharing the origin debit.
ALTER TABLE pending_transactions ADD COLUMN kind VARCHAR(20) DEFAULT 'TRANSFER' NOT NULL;
ALTER TABLE pending_transactions DROP CONSTRAINT uq_pending_origin_transaction;
ALTER TABLE pending_transactions ADD CONSTRAINT uq_pending_origin_transaction_kind UNIQUE (origin_transaction_id, kind);
