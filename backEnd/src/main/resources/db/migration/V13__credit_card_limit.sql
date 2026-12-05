-- The bank's actual limit cannot be inferred for existing cards.
-- NULL blocks new unpaid purchases until the owner configures the limit.
ALTER TABLE credit_card ADD COLUMN credit_limit NUMERIC(15, 2),
    ADD CONSTRAINT ck_credit_card_limit CHECK (credit_limit IS NULL OR credit_limit > 0);
