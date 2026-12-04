CREATE TABLE goal (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    CONSTRAINT uk_goal_uuid UNIQUE (uuid),
    title VARCHAR(255) NOT NULL,
    description VARCHAR(1000),
    year INTEGER NOT NULL,
    period VARCHAR(20) NOT NULL,
    target_amount NUMERIC(15, 2) NOT NULL,
    current_amount NUMERIC(15, 2) NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL,
    user_id BIGINT NOT NULL,
    wallet_id BIGINT,
    CONSTRAINT fk_goal_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_goal_wallet FOREIGN KEY (wallet_id) REFERENCES wallet (id) ON DELETE SET NULL,
    CONSTRAINT ck_goal_year CHECK (year >= 2000 AND year <= 2100),
    CONSTRAINT ck_goal_period CHECK (period IN ('ANNUAL', 'Q1', 'Q2', 'Q3', 'Q4')),
    CONSTRAINT ck_goal_status CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT ck_goal_target_amount CHECK (target_amount >= 0),
    CONSTRAINT ck_goal_current_amount CHECK (current_amount >= 0)
);

CREATE INDEX idx_goal_user_year ON goal (user_id, year);
CREATE INDEX idx_goal_wallet ON goal (wallet_id);
