CREATE TABLE credit_card (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    name VARCHAR(255) NOT NULL CHECK (length(trim(name)) > 0),
    bank VARCHAR(255) NOT NULL CHECK (bank IN ('ITAU', 'PICPAY', 'NUBANK')),
    payment_day INTEGER NOT NULL CHECK (payment_day BETWEEN 1 AND 31),
    wallet_id BIGINT NOT NULL REFERENCES wallet(id) ON DELETE CASCADE
);

CREATE INDEX idx_credit_card_wallet ON credit_card(wallet_id);

-- Existing credit transactions remain unassigned; the actual card cannot be inferred.
ALTER TABLE transaction ADD COLUMN credit_card_id BIGINT REFERENCES credit_card(id);
ALTER TABLE transaction ADD CONSTRAINT ck_transaction_credit_card_expense
    CHECK (credit_card_id IS NULL OR
        (income = false AND payment_method = 'CARD' AND transaction_type = 'CREDIT'));
CREATE INDEX idx_transaction_credit_card_date ON transaction(credit_card_id, date);
