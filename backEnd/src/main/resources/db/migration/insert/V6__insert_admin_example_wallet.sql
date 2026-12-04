-- Demo account: admin / admin. Keep the BCrypt format used by the login encoder.
-- Flyway runs this data migration once, in the same transaction as the sample graph.
DO $$
DECLARE
    admin_id BIGINT;
    example_wallet_id BIGINT;
    example_month_id BIGINT;
    month_start DATE;
    month_offset INTEGER;
    month_names TEXT[] := ARRAY['JANUARY', 'FEBRUARY', 'MARCH', 'APRIL', 'MAY', 'JUNE',
                                'JULY', 'AUGUST', 'SEPTEMBER', 'OCTOBER', 'NOVEMBER', 'DECEMBER'];
BEGIN
    INSERT INTO users (username, password_hash, name, email)
    VALUES ('admin', '{bcrypt}$2b$12$S5FbtGI2L.4Mn4BG3RUb3uG2o.WgRfZJqnzwccNGRo4n6tvyD8Jda',
            'Admin', 'admin@example.com')
    ON CONFLICT (username) DO NOTHING;

    SELECT id INTO STRICT admin_id FROM users WHERE username = 'admin';

    INSERT INTO wallet (name, user_id) VALUES ('Example wallet', admin_id)
    RETURNING id INTO example_wallet_id;

    FOR month_offset IN 0..2 LOOP
        month_start := (date_trunc('month', CURRENT_DATE) - INTERVAL '2 months'
                        + month_offset * INTERVAL '1 month')::DATE;

        INSERT INTO month (name, year, wallet_id)
        VALUES (month_names[EXTRACT(MONTH FROM month_start)::INTEGER],
                EXTRACT(YEAR FROM month_start)::INTEGER, example_wallet_id)
        RETURNING id INTO example_month_id;

        INSERT INTO transaction (date, description, amount, installments, income, bank,
                                 payment_method, status, responsible_person, month_id, transaction_type)
        VALUES
            (month_start + 4, 'Salary', 5000, 1, true, 'ITAU', 'PIX', 'PAID', 'Admin', example_month_id, 'CREDIT'),
            (month_start + 7, 'Groceries', 350 + month_offset * 25, 1, false, 'NUBANK', 'CARD', 'PAID', 'Admin', example_month_id, 'DEBIT'),
            (month_start + 11, 'Internet', 120, 1, false, 'PICPAY', 'PIX', 'UNPAID', 'Admin', example_month_id, 'DEBIT'),
            (month_start + 19, 'Savings', 600 + month_offset * 100, 1, false, 'ITAU', 'PIX', 'PAID', 'Admin', example_month_id, 'INVESTMENT');
    END LOOP;
END $$;
