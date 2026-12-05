CREATE TABLE recurring_transaction (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    wallet_id BIGINT NOT NULL,
    description VARCHAR(255) NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    category VARCHAR(40) NOT NULL,
    day_of_month INTEGER NOT NULL,
    bank VARCHAR(255) NOT NULL,
    payment_method VARCHAR(255) NOT NULL,
    transaction_type VARCHAR(255) NOT NULL,
    responsible_person VARCHAR(255) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_recurring_transaction_uuid UNIQUE (uuid),
    CONSTRAINT fk_recurring_wallet FOREIGN KEY (wallet_id) REFERENCES wallet(id) ON DELETE CASCADE,
    CONSTRAINT ck_recurring_amount CHECK (amount > 0 AND amount <> 'NaN'::numeric),
    CONSTRAINT ck_recurring_day CHECK (day_of_month BETWEEN 1 AND 31),
    CONSTRAINT ck_recurring_category CHECK (category IN ('FIXED_EXPENSE', 'NON_NEGOTIABLE_LUXURY', 'RECURRING_INCOME')),
    CONSTRAINT ck_recurring_bank CHECK (bank IN ('ITAU', 'PICPAY', 'NUBANK')),
    CONSTRAINT ck_recurring_payment CHECK (payment_method IN ('CASH', 'CARD', 'PIX')),
    CONSTRAINT ck_recurring_type CHECK (
        (category = 'FIXED_EXPENSE' AND transaction_type = 'DEBIT') OR
        (category = 'NON_NEGOTIABLE_LUXURY' AND transaction_type IN ('DEBIT', 'CREDIT')
            AND (transaction_type <> 'CREDIT' OR payment_method = 'CARD')) OR
        (category = 'RECURRING_INCOME' AND transaction_type = 'CREDIT' AND payment_method IN ('CASH', 'PIX'))
    )
);
CREATE INDEX idx_recurring_wallet_active ON recurring_transaction(wallet_id, active);

ALTER TABLE transaction ADD COLUMN recurring_category VARCHAR(40);
ALTER TABLE transaction ADD CONSTRAINT ck_transaction_recurring_category CHECK (
    recurring_category IN ('FIXED_EXPENSE', 'NON_NEGOTIABLE_LUXURY', 'RECURRING_INCOME'));

CREATE TABLE recurring_occurrence (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    recurring_transaction_id BIGINT NOT NULL,
    month_id BIGINT NOT NULL,
    transaction_id BIGINT,
    state VARCHAR(20) NOT NULL,
    CONSTRAINT uk_recurring_occurrence_uuid UNIQUE(uuid),
    CONSTRAINT uk_occurrence_recurring_month UNIQUE(recurring_transaction_id, month_id),
    CONSTRAINT uk_occurrence_transaction UNIQUE(transaction_id),
    CONSTRAINT fk_occurrence_recurring FOREIGN KEY(recurring_transaction_id) REFERENCES recurring_transaction(id) ON DELETE CASCADE,
    CONSTRAINT fk_occurrence_month FOREIGN KEY(month_id) REFERENCES month(id) ON DELETE CASCADE,
    CONSTRAINT fk_occurrence_transaction FOREIGN KEY(transaction_id) REFERENCES transaction(id) ON DELETE SET NULL,
    CONSTRAINT ck_occurrence_state CHECK (state IN ('MANAGED', 'OVERRIDDEN', 'SKIPPED'))
);
CREATE INDEX idx_occurrence_month ON recurring_occurrence(month_id);
