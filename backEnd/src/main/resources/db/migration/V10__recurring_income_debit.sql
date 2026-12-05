ALTER TABLE recurring_transaction DROP CONSTRAINT ck_recurring_type;

UPDATE recurring_transaction
SET transaction_type = 'DEBIT'
WHERE category = 'RECURRING_INCOME' AND transaction_type <> 'DEBIT';

UPDATE transaction
SET transaction_type = 'DEBIT'
WHERE recurring_category = 'RECURRING_INCOME' AND transaction_type <> 'DEBIT';

ALTER TABLE recurring_transaction ADD CONSTRAINT ck_recurring_type CHECK (
    (category = 'FIXED_EXPENSE' AND transaction_type = 'DEBIT') OR
    (category = 'NON_NEGOTIABLE_LUXURY' AND transaction_type IN ('DEBIT', 'CREDIT')
        AND (transaction_type <> 'CREDIT' OR payment_method = 'CARD')) OR
    (category = 'RECURRING_INCOME' AND transaction_type = 'DEBIT' AND payment_method IN ('CASH', 'PIX'))
);
