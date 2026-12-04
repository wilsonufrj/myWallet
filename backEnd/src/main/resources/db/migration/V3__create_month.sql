CREATE TABLE month (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    CONSTRAINT uk_month_uuid UNIQUE (uuid),
    name VARCHAR(255) NOT NULL,
    year INTEGER NOT NULL,
    wallet_id BIGINT NOT NULL,
    CONSTRAINT fk_month_wallet FOREIGN KEY (wallet_id) REFERENCES wallet (id)
);

CREATE INDEX idx_month_wallet ON month (wallet_id);
