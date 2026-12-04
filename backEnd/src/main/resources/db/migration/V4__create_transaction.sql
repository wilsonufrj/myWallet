CREATE TABLE transaction (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    CONSTRAINT uk_transaction_uuid UNIQUE (uuid),
    date DATE NOT NULL,
    description VARCHAR(255) NOT NULL,
    amount REAL NOT NULL,
    installments INTEGER NOT NULL,
    income BOOLEAN NOT NULL,
    bank VARCHAR(255) NOT NULL,
    payment_method VARCHAR(255) NOT NULL,
    status VARCHAR(255) NOT NULL,
    responsible_person VARCHAR(255) NOT NULL,
    month_id BIGINT NOT NULL,
    transaction_type VARCHAR(255) NOT NULL,
    CONSTRAINT fk_transaction_month FOREIGN KEY (month_id) REFERENCES month (id),
    CONSTRAINT ck_transaction_bank CHECK (bank IN ('ITAU', 'PICPAY', 'NUBANK')),
    CONSTRAINT ck_transaction_payment_method CHECK (payment_method IN ('CASH', 'CARD', 'PIX')),
    CONSTRAINT ck_transaction_status CHECK (status IN ('PAID', 'UNPAID')),
    CONSTRAINT ck_transaction_type CHECK (transaction_type IN ('DEBIT', 'CREDIT', 'INVESTMENT'))
);

CREATE INDEX idx_transaction_month ON transaction (month_id);
