ALTER TABLE credit_card
    ADD COLUMN closing_days_before_payment INTEGER NOT NULL DEFAULT 7,
    ADD CONSTRAINT ck_credit_card_closing_days CHECK (closing_days_before_payment = 7);
