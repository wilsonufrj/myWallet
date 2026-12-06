-- Legacy records store the amount of each installment. Application maintenance
-- assigns groups and fills only missing installments after acquiring a wallet lock.
ALTER TABLE transaction
    ADD COLUMN installment_schedule_completed BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_transaction_pending_installment_schedule
    ON transaction(month_id)
    WHERE installments > 1 AND installment_schedule_completed = FALSE;
