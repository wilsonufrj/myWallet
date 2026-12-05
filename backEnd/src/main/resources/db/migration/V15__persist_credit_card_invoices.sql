CREATE TABLE credit_card_invoice (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    credit_card_id BIGINT NOT NULL REFERENCES credit_card(id) ON DELETE CASCADE,
    card_name VARCHAR(255) NOT NULL,
    bank VARCHAR(255) NOT NULL,
    period_start DATE NOT NULL,
    closing_date DATE NOT NULL,
    payment_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED', 'PAID')),
    payment_transaction_id BIGINT UNIQUE REFERENCES transaction(id) ON DELETE SET NULL,
    CONSTRAINT uk_invoice_card_payment UNIQUE (credit_card_id, payment_date),
    CONSTRAINT ck_invoice_dates CHECK (period_start <= closing_date AND closing_date < payment_date),
    CONSTRAINT ck_invoice_paid_payment CHECK (status <> 'PAID' OR payment_transaction_id IS NOT NULL)
);
ALTER TABLE transaction ADD COLUMN credit_card_invoice_id BIGINT REFERENCES credit_card_invoice(id) ON DELETE SET NULL;
CREATE INDEX idx_transaction_invoice ON transaction(credit_card_invoice_id);
-- Purchases and invoice settlement now have independent payment states.
-- The startup reconciliation attaches existing purchases and generates unpaid historic invoices.
UPDATE transaction SET status = 'PAID' WHERE credit_card_id IS NOT NULL;
