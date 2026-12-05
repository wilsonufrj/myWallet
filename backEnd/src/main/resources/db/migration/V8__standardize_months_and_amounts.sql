-- Accept known English/Portuguese labels without guessing custom periods.
CREATE FUNCTION pg_temp.wallet_month_name(value TEXT) RETURNS TEXT
LANGUAGE SQL IMMUTABLE AS $$
    SELECT CASE upper(translate(btrim(value), 'áàâãäéèêëíìîïóòôõöúùûüçÁÀÂÃÄÉÈÊËÍÌÎÏÓÒÔÕÖÚÙÛÜÇ',
        'aaaaaeeeeiiiiooooouuuucAAAAAEEEEIIIIOOOOOUUUUC'))
        WHEN 'JANEIRO' THEN 'JANUARY' WHEN 'FEVEREIRO' THEN 'FEBRUARY'
        WHEN 'MARCO' THEN 'MARCH' WHEN 'ABRIL' THEN 'APRIL'
        WHEN 'MAIO' THEN 'MAY' WHEN 'JUNHO' THEN 'JUNE'
        WHEN 'JULHO' THEN 'JULY' WHEN 'AGOSTO' THEN 'AUGUST'
        WHEN 'SETEMBRO' THEN 'SEPTEMBER' WHEN 'OUTUBRO' THEN 'OCTOBER'
        WHEN 'NOVEMBRO' THEN 'NOVEMBER' WHEN 'DEZEMBRO' THEN 'DECEMBER'
        ELSE upper(btrim(value))
    END
$$;

DO $$
DECLARE invalid_months TEXT;
DECLARE duplicate_periods TEXT;
DECLARE invalid_amounts TEXT;
BEGIN
    SELECT string_agg(uuid::text || ': ' || name || '/' || year::text, ', ')
    INTO invalid_months FROM month
    WHERE pg_temp.wallet_month_name(name) NOT IN ('JANUARY', 'FEBRUARY', 'MARCH', 'APRIL', 'MAY', 'JUNE',
        'JULY', 'AUGUST', 'SEPTEMBER', 'OCTOBER', 'NOVEMBER', 'DECEMBER') OR year NOT BETWEEN 1 AND 9999;
    IF invalid_months IS NOT NULL THEN
        RAISE EXCEPTION 'Resolve unknown month names or invalid years before migration: %', invalid_months;
    END IF;
    SELECT string_agg(wallet_id::text || ': ' || canonical_name || '/' || year::text, ', ')
    INTO duplicate_periods FROM (
        SELECT wallet_id, pg_temp.wallet_month_name(name) AS canonical_name, year
        FROM month GROUP BY wallet_id, pg_temp.wallet_month_name(name), year HAVING count(*) > 1
    ) duplicates;
    IF duplicate_periods IS NOT NULL THEN
        RAISE EXCEPTION 'Resolve duplicate wallet periods before migration; no rows were merged: %', duplicate_periods;
    END IF;
    SELECT string_agg(uuid::text, ', ') INTO invalid_amounts FROM transaction
    WHERE amount::text IN ('NaN', 'Infinity', '-Infinity')
        OR abs(round(amount::numeric, 2)) >= 10000000000000;
    IF invalid_amounts IS NOT NULL THEN
        RAISE EXCEPTION 'Resolve non-finite or out-of-range transaction amounts before migration: %', invalid_amounts;
    END IF;
END $$;

UPDATE month SET name = pg_temp.wallet_month_name(name);
ALTER TABLE month ADD CONSTRAINT ck_month_name CHECK (name IN ('JANUARY', 'FEBRUARY', 'MARCH', 'APRIL', 'MAY', 'JUNE',
    'JULY', 'AUGUST', 'SEPTEMBER', 'OCTOBER', 'NOVEMBER', 'DECEMBER'));
ALTER TABLE month ADD CONSTRAINT ck_month_year CHECK (year BETWEEN 1 AND 9999);
ALTER TABLE month ADD CONSTRAINT uk_month_wallet_period UNIQUE (wallet_id, name, year);

-- PostgreSQL numeric round uses HALF_UP (ties away from zero).
ALTER TABLE transaction ALTER COLUMN amount TYPE NUMERIC(15, 2) USING round(amount::numeric, 2);
