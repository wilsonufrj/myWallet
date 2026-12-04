CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    CONSTRAINT uk_users_uuid UNIQUE (uuid),
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT ck_users_username CHECK (username ~ '^[a-z0-9._-]{3,32}$'),
    name VARCHAR(255) NOT NULL,
    email VARCHAR(254) NOT NULL,
    birth_date DATE,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_name CHECK (name ~ '[^[:space:]]'),
    CONSTRAINT ck_users_email CHECK (email = lower(btrim(email)) AND email ~ '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$')
);
