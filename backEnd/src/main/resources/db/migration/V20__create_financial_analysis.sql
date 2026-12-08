CREATE TABLE financial_analysis (
    id BIGSERIAL PRIMARY KEY,
    uuid UUID NOT NULL DEFAULT gen_random_uuid(),
    month_id BIGINT REFERENCES month(id) ON DELETE CASCADE,
    wallet_year_id BIGINT REFERENCES wallet_year(id) ON DELETE CASCADE,
    source_fingerprint VARCHAR(64) NOT NULL,
    generated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    content TEXT NOT NULL,
    CONSTRAINT uk_financial_analysis_uuid UNIQUE (uuid),
    CONSTRAINT ck_financial_analysis_target CHECK ((month_id IS NOT NULL) <> (wallet_year_id IS NOT NULL)),
    CONSTRAINT uk_financial_analysis_month UNIQUE (month_id, source_fingerprint),
    CONSTRAINT uk_financial_analysis_year UNIQUE (wallet_year_id, source_fingerprint)
);
