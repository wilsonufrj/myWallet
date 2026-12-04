CREATE TABLE wallet (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    CONSTRAINT uk_wallet_uuid UNIQUE (uuid),
    name VARCHAR(255) NOT NULL,
    user_id BIGINT NOT NULL,
    CONSTRAINT fk_wallet_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX idx_wallet_user ON wallet (user_id);
