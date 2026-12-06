ALTER TABLE recurring_transaction
    ADD COLUMN start_month DATE;

-- Preserve the earliest known occurrence, including skipped occurrences.
-- Rules without occurrences start in the current financial month.
UPDATE recurring_transaction r
SET start_month = COALESCE((
    SELECT MIN(make_date(
        m.year,
        array_position(ARRAY[
            'JANUARY', 'FEBRUARY', 'MARCH', 'APRIL',
            'MAY', 'JUNE', 'JULY', 'AUGUST',
            'SEPTEMBER', 'OCTOBER', 'NOVEMBER', 'DECEMBER'
        ]::text[], m.name::text),
        1
    ))
    FROM recurring_occurrence o
    JOIN month m ON m.id = o.month_id
    WHERE o.recurring_transaction_id = r.id
), date_trunc(
    'month',
    CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo'
)::date);

ALTER TABLE recurring_transaction
    ALTER COLUMN start_month SET NOT NULL,
    ALTER COLUMN start_month SET DEFAULT date_trunc(
        'month',
        CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo'
    )::date,
    ADD CONSTRAINT ck_recurring_start_month CHECK (
        EXTRACT(DAY FROM start_month) = 1
        AND start_month BETWEEN DATE '0001-01-01'
                            AND DATE '9999-12-01'
    );