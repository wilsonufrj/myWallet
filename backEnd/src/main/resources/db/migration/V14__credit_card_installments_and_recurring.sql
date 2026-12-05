ALTER TABLE transaction
    ADD COLUMN installment_number INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN installment_group_uuid UUID,
    ADD CONSTRAINT ck_transaction_installments CHECK (installments >= 1),
    ADD CONSTRAINT ck_transaction_installment_number CHECK (installment_number >= 1 AND installment_number <= installments);

CREATE INDEX idx_transaction_installment_group
    ON transaction(installment_group_uuid)
    WHERE installment_group_uuid IS NOT NULL;

ALTER TABLE recurring_transaction
    ADD COLUMN credit_card_id BIGINT REFERENCES credit_card(id),
    ADD CONSTRAINT ck_recurring_credit_card CHECK (
        credit_card_id IS NULL OR
        (category = 'NON_NEGOTIABLE_LUXURY' AND transaction_type = 'CREDIT' AND payment_method = 'CARD')
    );

CREATE INDEX idx_recurring_credit_card
    ON recurring_transaction(credit_card_id)
    WHERE credit_card_id IS NOT NULL;
