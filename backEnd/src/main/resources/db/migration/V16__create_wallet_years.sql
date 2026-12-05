CREATE TABLE wallet_year (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    wallet_id BIGINT NOT NULL,
    year INTEGER NOT NULL,
    CONSTRAINT uk_wallet_year_uuid UNIQUE (uuid),
    CONSTRAINT uk_wallet_year_period UNIQUE (wallet_id, year),
    CONSTRAINT uk_wallet_year_relationship UNIQUE (id, wallet_id, year),
    CONSTRAINT ck_wallet_year_year CHECK (year BETWEEN 1 AND 9999),
    CONSTRAINT fk_wallet_year_wallet FOREIGN KEY (wallet_id) REFERENCES wallet(id)
);

INSERT INTO wallet_year (wallet_id, year)
SELECT DISTINCT wallet_id, year FROM month;

ALTER TABLE month ADD COLUMN wallet_year_id BIGINT;
UPDATE month m SET wallet_year_id = y.id
FROM wallet_year y WHERE y.wallet_id = m.wallet_id AND y.year = m.year;

-- Complete existing years without replacing months or changing transaction references.
INSERT INTO month (name, year, wallet_id, wallet_year_id)
SELECT names.name, y.year, y.wallet_id, y.id
FROM wallet_year y CROSS JOIN (VALUES
    ('JANUARY'), ('FEBRUARY'), ('MARCH'), ('APRIL'), ('MAY'), ('JUNE'),
    ('JULY'), ('AUGUST'), ('SEPTEMBER'), ('OCTOBER'), ('NOVEMBER'), ('DECEMBER')
) AS names(name)
WHERE NOT EXISTS (
    SELECT 1 FROM month m WHERE m.wallet_id = y.wallet_id AND m.year = y.year AND m.name = names.name
);

ALTER TABLE month ALTER COLUMN wallet_year_id SET NOT NULL;
ALTER TABLE month ADD CONSTRAINT fk_month_wallet_year
    FOREIGN KEY (wallet_year_id, wallet_id, year) REFERENCES wallet_year(id, wallet_id, year);
CREATE INDEX idx_month_wallet_year ON month(wallet_year_id);
