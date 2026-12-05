-- Extend only the demonstration wallet. Existing transactions and UUIDs are preserved.
DO $$
DECLARE
    example_wallet_id BIGINT;
    example_year_id BIGINT;
    example_month_id BIGINT;
    example_card_id BIGINT;
    rent_rule_id BIGINT;
    streaming_rule_id BIGINT;
    generated_transaction_id BIGINT;
    projection_year INTEGER := EXTRACT(YEAR FROM CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo');
    target_year INTEGER;
    month_number INTEGER;
    month_start DATE;
    installment_group UUID;
    month_names TEXT[] := ARRAY['JANUARY', 'FEBRUARY', 'MARCH', 'APRIL', 'MAY', 'JUNE',
                                'JULY', 'AUGUST', 'SEPTEMBER', 'OCTOBER', 'NOVEMBER', 'DECEMBER'];
BEGIN
    FOR example_wallet_id IN
        SELECT w.id FROM wallet w JOIN users u ON u.id = w.user_id
        WHERE u.username = 'admin' AND w.name = 'Example wallet'
    LOOP
        INSERT INTO credit_card (name, bank, payment_day, wallet_id)
        VALUES ('Example card', 'NUBANK', 10, example_wallet_id)
        RETURNING id INTO example_card_id;

        INSERT INTO recurring_transaction (wallet_id, description, amount, category, day_of_month,
                bank, payment_method, transaction_type, responsible_person)
        VALUES (example_wallet_id, 'Rent', 1500.00, 'FIXED_EXPENSE', 10,
                'ITAU', 'PIX', 'DEBIT', 'Admin')
        RETURNING id INTO rent_rule_id;

        INSERT INTO recurring_transaction (wallet_id, description, amount, category, day_of_month,
                bank, payment_method, transaction_type, responsible_person, credit_card_id)
        VALUES (example_wallet_id, 'Streaming', 40.00, 'NON_NEGOTIABLE_LUXURY', 20,
                'NUBANK', 'CARD', 'CREDIT', 'Admin', example_card_id)
        RETURNING id INTO streaming_rule_id;

        FOR target_year IN projection_year..projection_year + 1 LOOP
            INSERT INTO wallet_year (wallet_id, year) VALUES (example_wallet_id, target_year)
            ON CONFLICT (wallet_id, year) DO NOTHING;
            SELECT id INTO STRICT example_year_id FROM wallet_year
            WHERE wallet_id = example_wallet_id AND year = target_year;
            installment_group := gen_random_uuid();

            FOR month_number IN 1..12 LOOP
                month_start := make_date(target_year, month_number, 1);
                INSERT INTO month (name, year, wallet_id, wallet_year_id)
                VALUES (month_names[month_number], target_year, example_wallet_id, example_year_id)
                ON CONFLICT (wallet_id, name, year) DO NOTHING;
                SELECT id INTO STRICT example_month_id FROM month
                WHERE wallet_id = example_wallet_id AND year = target_year AND name = month_names[month_number];

                INSERT INTO transaction (date, description, amount, installments, income, bank,
                        payment_method, status, responsible_person, month_id, transaction_type)
                SELECT month_start + v.day_offset, v.description, v.amount, 1, v.income, v.bank,
                        v.payment_method, v.status, 'Admin', example_month_id, v.transaction_type
                FROM (VALUES
                    (4, 'Salary', 5000.00, true, 'ITAU', 'PIX', 'PAID', 'DEBIT'),
                    (7, 'Groceries', 350.00, false, 'NUBANK', 'CARD', 'PAID', 'DEBIT'),
                    (19, 'Savings', 600.00, false, 'ITAU', 'PIX', 'PAID', 'INVESTMENT')
                ) AS v(day_offset, description, amount, income, bank, payment_method, status, transaction_type)
                WHERE NOT EXISTS (SELECT 1 FROM transaction t
                    WHERE t.month_id = example_month_id AND t.description = v.description);

                INSERT INTO transaction (date, description, amount, installments, income, bank,
                        payment_method, status, responsible_person, month_id, transaction_type, recurring_category)
                VALUES (month_start + 9, 'Rent', 1500.00, 1, false, 'ITAU', 'PIX', 'UNPAID',
                        'Admin', example_month_id, 'DEBIT', 'FIXED_EXPENSE')
                RETURNING id INTO generated_transaction_id;
                INSERT INTO recurring_occurrence (recurring_transaction_id, month_id, transaction_id, state)
                VALUES (rent_rule_id, example_month_id, generated_transaction_id, 'MANAGED');

                INSERT INTO transaction (date, description, amount, installments, income, bank,
                        payment_method, status, responsible_person, month_id, transaction_type,
                        recurring_category, credit_card_id)
                VALUES (month_start + 19, 'Streaming', 40.00, 1, false, 'NUBANK', 'CARD', 'PAID',
                        'Admin', example_month_id, 'CREDIT', 'NON_NEGOTIABLE_LUXURY', example_card_id)
                RETURNING id INTO generated_transaction_id;
                INSERT INTO recurring_occurrence (recurring_transaction_id, month_id, transaction_id, state)
                VALUES (streaming_rule_id, example_month_id, generated_transaction_id, 'MANAGED');

                -- One independent purchase per year, split into 12 monthly installments of 150.00.
                INSERT INTO transaction (date, description, amount, installments, installment_number,
                        installment_group_uuid, income, bank, payment_method, status, responsible_person,
                        month_id, transaction_type, credit_card_id)
                VALUES (month_start + 15, 'Laptop', 150.00, 12, month_number, installment_group,
                        false, 'NUBANK', 'CARD', 'PAID', 'Admin', example_month_id, 'CREDIT', example_card_id);
            END LOOP;
        END LOOP;
    END LOOP;
END $$;
