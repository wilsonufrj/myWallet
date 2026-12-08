package br.project.mywallet.infrastructure.persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class DomainMigrationTest {
    private Flyway flyway;
    private Connection connection;

    @BeforeEach
    void setUpIsolatedDatabase() throws Exception {
        String schema = "migration_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("MYWALLET_TEST_DATABASE_URL");
        String user = System.getenv().getOrDefault("MYWALLET_TEST_DATABASE_USER", "postgres");
        String password = System.getenv().getOrDefault("MYWALLET_TEST_DATABASE_PASSWORD", "");
        flyway = Flyway.configure().dataSource(url, user, password).schemas(schema)
                .locations("classpath:db/migration").cleanDisabled(false).load();
        connection = DriverManager.getConnection(url, user, password);
        try (var statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
        }
    }

    @AfterEach
    void tearDownIsolatedDatabase() throws Exception {
        try {
            if (connection != null) {
                connection.close();
            }
        } finally {
            if (flyway != null) {
                flyway.clean();
            }
        }
    }

    @Test
    void migrate_ShouldCreateEmptyOwnedSchemaInDependencyOrder() throws Exception {
        assertEquals(1, Flyway.configure().configuration(flyway.getConfiguration()).target("1").load().migrate().migrationsExecuted);
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT count(*) FROM users")) {
            assertTrue(rows.next()); assertEquals(0, rows.getInt(1));
        }
        assertEquals(4, Flyway.configure().configuration(flyway.getConfiguration()).target("5").load().migrate().migrationsExecuted);
        try (var statement = connection.createStatement()) {
            for (String table : new String[]{"users", "wallet", "month", "transaction", "refresh_tokens"}) {
                try (var rows = statement.executeQuery("SELECT count(*) FROM " + table)) {
                    assertTrue(rows.next()); assertEquals(0, rows.getInt(1));
                }
            }
        }
        assertEquals(0, Flyway.configure().configuration(flyway.getConfiguration()).target("5").load().migrate().migrationsExecuted);
    }

    private void seed() throws Exception {
        Flyway.configure().configuration(flyway.getConfiguration()).target("5").load().migrate();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO users (name, username, email, password_hash) VALUES "
                    + "('Ana', 'ana', 'ana@example.com', 'test-hash'), ('Ana', 'anne', 'anne@example.com', 'test-hash')");
            statement.executeUpdate("INSERT INTO wallet (name, user_id) SELECT 'Personal', id FROM users");
            statement.executeUpdate("INSERT INTO month (name, year, wallet_id) SELECT 'JANUARY', 2027, id FROM wallet");
            statement.executeUpdate("INSERT INTO transaction (date, description, amount, installments, income, bank, "
                    + "payment_method, status, responsible_person, month_id, transaction_type) "
                    + "SELECT '2027-01-01', 'Grocery', 100, 1, false, 'ITAU', 'PIX', 'PAID', 'Ana', id, 'DEBIT' FROM month");
            statement.executeUpdate("INSERT INTO refresh_tokens (user_id, token_hash, family_uuid, issued_at, expires_at) "
                    + "SELECT id, lpad(id::text,64,'0'), gen_random_uuid(), now(), now() + interval '7 days' FROM users");
        }
    }

    @Test
    void migrate_ShouldNormalizeCalendarAndRoundAmountsWithoutChangingIdentity() throws Exception {
        seed();
        String uuid;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE month SET name = ' Janeiro '");
            statement.executeUpdate("UPDATE transaction SET amount = 0.125");
            try (var rows = statement.executeQuery("SELECT uuid FROM transaction ORDER BY id LIMIT 1")) {
                assertTrue(rows.next());
                uuid = rows.getString(1);
            }
        }
        flyway.migrate();
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT amount, m.name FROM transaction t JOIN month m ON m.id=t.month_id WHERE t.uuid='" + uuid + "'")) {
                assertTrue(rows.next());
                assertEquals(new java.math.BigDecimal("0.13"), rows.getBigDecimal(1));
                assertEquals("JANUARY", rows.getString(2));
            }
            assertEquals("23505", assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO month(name,year,wallet_id,wallet_year_id) SELECT name,year,wallet_id,wallet_year_id FROM month LIMIT 1")).getSQLState());
        }
    }

    @Test
    void migrate_WhenCustomMonthExists_ShouldFailWithoutGuessingOrDeletingRows() throws Exception {
        seed();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE month SET name = 'Vacation'");
        }
        var error = assertThrows(org.flywaydb.core.api.FlywayException.class, () -> flyway.migrate());
        assertTrue(error.getMessage().contains("Resolve unknown month names"));
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT count(*) FROM month WHERE name='Vacation'")) {
            assertTrue(rows.next());
            assertEquals(2, rows.getInt(1));
        }
    }

    @Test
    void migrate_WhenNormalizedPeriodsCollide_ShouldFailWithoutMergingRows() throws Exception {
        seed();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO month(name,year,wallet_id) SELECT 'Janeiro',year,wallet_id FROM month LIMIT 1");
        }
        var error = assertThrows(org.flywaydb.core.api.FlywayException.class, () -> flyway.migrate());
        assertTrue(error.getMessage().contains("Resolve duplicate wallet periods"));
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT count(*) FROM month WHERE name IN ('JANUARY','Janeiro') AND year=2027")) {
            assertTrue(rows.next());
            assertEquals(3, rows.getInt(1));
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"NaN", "Infinity", "1e20"})
    void migrate_WhenAmountCannotBeStoredAsCents_ShouldFailWithDiagnostic(String amount) throws Exception {
        seed();
        try (var statement = connection.prepareStatement("UPDATE transaction SET amount = ?::real")) {
            statement.setString(1, amount);
            statement.executeUpdate();
        }
        var error = assertThrows(org.flywaydb.core.api.FlywayException.class, () -> flyway.migrate());
        assertTrue(error.getMessage().contains("Resolve non-finite or out-of-range transaction amounts"));
    }

    @Test
    void walletYearMigration_ShouldPreserveExistingMonthsAndCompleteYearsWithConsistentParents() throws Exception {
        seed();
        Flyway.configure().configuration(flyway.getConfiguration()).target("15").load().migrate();
        String monthUuid;
        try (var statement = connection.createStatement(); var rows = statement.executeQuery(
                "SELECT uuid FROM month WHERE year=2027 ORDER BY id LIMIT 1")) {
            assertTrue(rows.next());
            monthUuid = rows.getString(1);
        }
        flyway.migrate();
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT count(*) FROM month m JOIN wallet_year y "
                    + "ON y.id=m.wallet_year_id AND y.wallet_id=m.wallet_id AND y.year=m.year WHERE m.year=2027 "
                    + "AND m.wallet_id IN (SELECT id FROM wallet WHERE name='Personal')")) {
                assertTrue(rows.next());
                assertEquals(24, rows.getInt(1));
            }
            try (var rows = statement.executeQuery("SELECT count(*) FROM transaction t JOIN month m ON m.id=t.month_id WHERE m.uuid='" + monthUuid + "'")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
            assertEquals("23503", assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE month SET wallet_year_id=-1 WHERE year=2027")).getSQLState());
            assertEquals("23502", assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE wallet_year SET uuid=NULL")).getSQLState());
            assertEquals("23505", assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO wallet_year(wallet_id,year) SELECT wallet_id,year FROM wallet_year LIMIT 1")).getSQLState());
        }
    }

    @Test
    void recurringSchema_ShouldGenerateRequiredUniqueUuidsAndRejectDuplicateOccurrences() throws Exception {
        seed();
        flyway.migrate();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO recurring_transaction(wallet_id,description,amount,category,day_of_month,bank,payment_method,transaction_type,responsible_person) "
                    + "SELECT id,'Internet',100,'FIXED_EXPENSE',10,'ITAU','PIX','DEBIT','Ana' FROM wallet WHERE name='Personal'");
            statement.executeUpdate("INSERT INTO recurring_occurrence(recurring_transaction_id,month_id,state) "
                    + "SELECT r.id,m.id,'SKIPPED' FROM recurring_transaction r JOIN month m ON m.wallet_id=r.wallet_id "
                    + "WHERE r.description='Internet' AND m.year=2027 AND m.name='JANUARY'");
            for (String table : new String[]{"recurring_transaction", "recurring_occurrence"}) {
                // Demo projections may include 2027; count only this test's fixtures.
                String filter = table.equals("recurring_transaction") ? "description='Internet'"
                        : "recurring_transaction_id IN (SELECT id FROM recurring_transaction WHERE description='Internet')";
                try (var rows = statement.executeQuery("SELECT count(*),count(uuid),count(DISTINCT uuid) FROM " + table + " WHERE " + filter)) {
                    assertTrue(rows.next());
                    assertEquals(2, rows.getInt(1));
                    assertEquals(2, rows.getInt(2));
                    assertEquals(2, rows.getInt(3));
                }
                assertEquals("23502", assertThrows(SQLException.class,
                        () -> statement.executeUpdate("UPDATE " + table + " SET uuid=NULL")).getSQLState());
                assertEquals("23505", assertThrows(SQLException.class,
                        () -> statement.executeUpdate("UPDATE " + table + " SET uuid=(SELECT uuid FROM " + table + " LIMIT 1)")).getSQLState());
            }
            assertEquals("23505", assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO recurring_occurrence(recurring_transaction_id,month_id,state) SELECT recurring_transaction_id,month_id,state FROM recurring_occurrence LIMIT 1")).getSQLState());
        }
    }

    @Test
    void creditCardSchema_ShouldPreserveUnassignedTransactionsAndEnforceIdentifiersAndPaymentDay() throws Exception {
        seed();
        Flyway.configure().configuration(flyway.getConfiguration()).target("10").load().migrate();
        String uuid;
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT uuid FROM transaction WHERE extract(year FROM date)=2027 ORDER BY id LIMIT 1")) {
            assertTrue(rows.next());
            uuid = rows.getString(1);
        }
        assertEquals(flyway.info().pending().length, flyway.migrate().migrationsExecuted);
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT credit_card_id FROM transaction WHERE uuid='" + uuid + "'")) {
                assertTrue(rows.next());
                assertNull(rows.getObject(1));
            }
            statement.executeUpdate("INSERT INTO credit_card(name,bank,payment_day,wallet_id) SELECT 'Personal','NUBANK',31,id FROM wallet");
            try (var rows = statement.executeQuery("SELECT count(*),count(uuid),count(DISTINCT uuid) FROM credit_card")) {
                assertTrue(rows.next());
                assertEquals(rows.getInt(1), rows.getInt(2));
                assertEquals(rows.getInt(1), rows.getInt(3));
            }
            assertEquals("23502", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET uuid=NULL")).getSQLState());
            assertEquals("23505", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET uuid=(SELECT uuid FROM credit_card LIMIT 1)")).getSQLState());
            assertEquals("23514", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET payment_day=32")).getSQLState());
            assertEquals("23514", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE transaction SET credit_card_id=(SELECT id FROM credit_card LIMIT 1)")).getSQLState());
        }
    }

    @Test
    void migrate_ShouldSeedTwoYearsWithInstallmentsAndRecurringOccurrencesOnlyOnce() throws Exception {
        assertEquals(flyway.info().pending().length, flyway.migrate().migrationsExecuted);
        assertExampleData();
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertExampleData();
    }

    @Test
    void exampleProjectionMigration_ShouldPreserveExistingTransactionsAndLeaveOtherWalletsEmpty() throws Exception {
        Flyway.configure().configuration(flyway.getConfiguration()).target("16").load().migrate();
        var originals = new java.util.HashMap<String, String>();
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT uuid, (to_jsonb(t) - 'installment_schedule_completed')::text FROM transaction t")) {
                while (rows.next()) originals.put(rows.getString(1), rows.getString(2));
            }
            statement.executeUpdate("INSERT INTO wallet (name, user_id) SELECT 'Unrelated wallet', id FROM users WHERE username='admin'");
        }
        flyway.migrate();
        assertEquals(12, originals.size());
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT uuid, (to_jsonb(t) - 'installment_schedule_completed')::text FROM transaction t")) {
                while (rows.next()) {
                    if (originals.containsKey(rows.getString(1))) {
                        assertEquals(originals.remove(rows.getString(1)), rows.getString(2));
                    }
                }
            }
            assertTrue(originals.isEmpty());
            for (String table : new String[]{"month", "wallet_year", "recurring_transaction", "credit_card"}) {
                try (var rows = statement.executeQuery("SELECT count(*) FROM " + table
                        + " WHERE wallet_id=(SELECT id FROM wallet WHERE name='Unrelated wallet')")) {
                    assertTrue(rows.next());
                    assertEquals(0, rows.getInt(1));
                }
            }
        }
    }

    @Test
    void recurringRegistrationMigration_ShouldInferEarliestSkippedOccurrenceAndKeepRulesWithoutHistory() throws Exception {
        Flyway.configure().configuration(flyway.getConfiguration()).target("18").load().migrate();
        String uuid;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO wallet_year(wallet_id,year) SELECT id,2024 FROM wallet WHERE name='Example wallet' "
                    + "ON CONFLICT(wallet_id,year) DO NOTHING");
            statement.executeUpdate("INSERT INTO month(name,year,wallet_id,wallet_year_id) "
                    + "SELECT 'JANUARY',2024,wallet_id,id FROM wallet_year WHERE year=2024 "
                    + "ON CONFLICT(wallet_id,name,year) DO NOTHING");
            statement.executeUpdate("INSERT INTO recurring_transaction(wallet_id,description,amount,category,day_of_month,bank,payment_method,transaction_type,responsible_person) "
                    + "SELECT id,'Legacy registration',30,'FIXED_EXPENSE',10,'NUBANK','PIX','DEBIT','Ana' FROM wallet WHERE name='Example wallet'");
            statement.executeUpdate("INSERT INTO recurring_occurrence(recurring_transaction_id,month_id,state) "
                    + "SELECT r.id,m.id,'SKIPPED' FROM recurring_transaction r JOIN month m ON m.wallet_id=r.wallet_id "
                    + "WHERE r.description='Legacy registration' AND m.year=2024 AND m.name='JANUARY'");
            statement.executeUpdate("INSERT INTO recurring_transaction(wallet_id,description,amount,category,day_of_month,bank,payment_method,transaction_type,responsible_person) "
                    + "SELECT id,'Legacy without history',30,'FIXED_EXPENSE',10,'NUBANK','PIX','DEBIT','Ana' FROM wallet WHERE name='Example wallet'");
            try (var rows = statement.executeQuery("SELECT uuid FROM recurring_transaction WHERE description='Legacy registration'")) {
                assertTrue(rows.next());
                uuid = rows.getString(1);
            }
        }
        flyway.migrate();
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT start_month FROM recurring_transaction WHERE uuid='" + uuid + "'::uuid")) {
                assertTrue(rows.next());
                assertEquals(java.time.LocalDate.of(2024, 1, 1), rows.getDate(1).toLocalDate());
            }
            try (var rows = statement.executeQuery("SELECT start_month=date_trunc('month',CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo')::date "
                    + "FROM recurring_transaction WHERE description='Legacy without history'")) {
                assertTrue(rows.next());
                assertTrue(rows.getBoolean(1));
            }
            assertEquals("23514", assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE recurring_transaction SET start_month='2024-01-15' WHERE uuid='" + uuid + "'::uuid")).getSQLState());
            assertEquals(0, flyway.migrate().migrationsExecuted);
        }
    }

    @Test
    void installmentCompletionMigration_ShouldMarkLegacyRowsPendingAndPreserveCompletedRowsOnRerun() throws Exception {
        Flyway.configure().configuration(flyway.getConfiguration()).target("17").load().migrate();
        flyway.migrate();
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT count(*), bool_and(installment_schedule_completed=false) FROM transaction")) {
                assertTrue(rows.next());
                assertTrue(rows.getInt(1) > 0);
                assertTrue(rows.getBoolean(2));
            }
            statement.executeUpdate("UPDATE transaction SET installment_schedule_completed=true WHERE id=(SELECT min(id) FROM transaction)");
            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE transaction SET installment_schedule_completed=null WHERE id=(SELECT min(id) FROM transaction)"));
            assertEquals(0, flyway.migrate().migrationsExecuted);
            try (var rows = statement.executeQuery("SELECT count(*) FROM transaction WHERE installment_schedule_completed=true")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
        }
    }

    @Test
    void creditCardClosingMigration_ShouldPopulateExistingCardsWithoutChangingIdentity() throws Exception {
        seed();
        Flyway.configure().configuration(flyway.getConfiguration()).target("11").load().migrate();
        String uuid;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO credit_card(name,bank,payment_day,wallet_id) SELECT 'Legacy card','NUBANK',5,id FROM wallet LIMIT 1");
            try (var rows = statement.executeQuery("SELECT uuid FROM credit_card WHERE name='Legacy card'")) {
                assertTrue(rows.next());
                uuid = rows.getString(1);
            }
        }
        assertEquals(flyway.info().pending().length, flyway.migrate().migrationsExecuted);
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT uuid,closing_days_before_payment FROM credit_card WHERE name='Legacy card'")) {
                assertTrue(rows.next());
                assertEquals(uuid, rows.getString(1));
                assertEquals(7, rows.getInt(2));
            }
            assertEquals("23514", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET closing_days_before_payment=6")).getSQLState());
            assertEquals("23502", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET closing_days_before_payment=NULL")).getSQLState());
        }
    }

    @Test
    void creditCardLimitMigration_ShouldPreserveCardsAndPurchasesWithoutInventingLimits() throws Exception {
        seed();
        Flyway.configure().configuration(flyway.getConfiguration()).target("12").load().migrate();
        String uuid;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO credit_card(name,bank,payment_day,wallet_id) "
                    + "SELECT 'Legacy limit','NUBANK',10,wallet_id FROM month WHERE year=2027 LIMIT 1");
            statement.executeUpdate("UPDATE transaction SET credit_card_id=(SELECT id FROM credit_card WHERE name='Legacy limit'), "
                    + "bank='NUBANK',payment_method='CARD',transaction_type='CREDIT',status='UNPAID' "
                    + "WHERE month_id IN (SELECT id FROM month WHERE wallet_id=(SELECT wallet_id FROM credit_card WHERE name='Legacy limit'))");
            try (var rows = statement.executeQuery("SELECT uuid FROM credit_card WHERE name='Legacy limit'")) {
                assertTrue(rows.next());
                uuid = rows.getString(1);
            }
        }
        assertEquals(flyway.info().pending().length, flyway.migrate().migrationsExecuted);
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT c.uuid,c.credit_limit,count(t.id) FROM credit_card c "
                    + "JOIN transaction t ON t.credit_card_id=c.id WHERE c.name='Legacy limit' GROUP BY c.id")) {
                assertTrue(rows.next());
                assertEquals(uuid, rows.getString(1));
                assertNull(rows.getBigDecimal(2));
                assertTrue(rows.getInt(3) > 0);
            }
            try (var rows = statement.executeQuery("SELECT count(*) FROM transaction WHERE credit_card_id IS NOT NULL AND status <> 'PAID'")) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt(1));
            }
            assertEquals("23514", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET credit_limit=0")).getSQLState());
            assertEquals("23514", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE credit_card SET credit_limit=-1")).getSQLState());
            statement.executeUpdate("UPDATE credit_card SET credit_limit=1000.00");
        }
    }

    @Test
    void migrate_WhenAdminAlreadyExists_ShouldPreserveCredentialsAndOtherWallets() throws Exception {
        Flyway.configure().configuration(flyway.getConfiguration()).target("5").load().migrate();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO users (username, password_hash, name, email) "
                    + "VALUES ('admin', 'existing-hash', 'Existing admin', 'existing@example.com')");
            statement.executeUpdate("INSERT INTO wallet (name, user_id) SELECT 'Existing wallet', id FROM users WHERE username = 'admin'");
        }
        assertEquals(flyway.info().pending().length, flyway.migrate().migrationsExecuted);
        try (var statement = connection.createStatement(); var rows = statement.executeQuery(
                "SELECT password_hash, email, (SELECT count(*) FROM wallet WHERE user_id = users.id) "
                        + "FROM users WHERE username = 'admin'")) {
            assertTrue(rows.next());
            assertEquals("existing-hash", rows.getString(1));
            assertEquals("existing@example.com", rows.getString(2));
            assertEquals(2, rows.getInt(3));
            assertFalse(rows.next());
        }
    }

    private void assertExampleData() throws Exception {
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT password_hash FROM users WHERE username = 'admin'")) {
                assertTrue(rows.next());
                String hash = rows.getString(1);
                assertTrue(hash.startsWith("{bcrypt}"));
                assertTrue(new BCryptPasswordEncoder(12).matches("admin", hash.substring("{bcrypt}".length())));
                assertFalse(rows.next());
            }
            try (var rows = statement.executeQuery("SELECT count(*) FROM wallet w JOIN users u ON u.id = w.user_id WHERE u.username = 'admin'")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
            try (var rows = statement.executeQuery("""
                    SELECT m.name, m.year, count(t.id), count(*) FILTER (WHERE t.income),
                           count(*) FILTER (WHERE t.installment_group_uuid IS NOT NULL),
                           bool_and(extract(year FROM t.date) = m.year
                               AND upper(to_char(t.date, 'FMMonth')) = m.name),
                           count(o.id), count(*) FILTER (WHERE t.description = 'Salary')
                    FROM month m JOIN wallet w ON w.id = m.wallet_id
                    JOIN users u ON u.id = w.user_id JOIN transaction t ON t.month_id = m.id
                    LEFT JOIN recurring_occurrence o ON o.transaction_id = t.id
                    WHERE u.username = 'admin' AND w.name = 'Example wallet'
                      AND m.year BETWEEN extract(year FROM CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo')
                          AND extract(year FROM CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo') + 1
                    GROUP BY m.id, m.name, m.year
                    """)) {
                int months = 0;
                while (rows.next()) {
                    months++;
                    assertTrue(rows.getInt(3) >= 6);
                    assertEquals(1, rows.getInt(4));
                    assertEquals(1, rows.getInt(5));
                    assertTrue(rows.getBoolean(6));
                    assertEquals(2, rows.getInt(7));
                    assertEquals(1, rows.getInt(8));
                }
                assertEquals(24, months);
            }
            try (var rows = statement.executeQuery("""
                    SELECT t.installment_group_uuid, count(*), sum(t.amount), min(t.installment_number),
                           max(t.installment_number), count(DISTINCT t.month_id),
                           bool_and(t.installments = 12 AND t.status = 'PAID' AND t.credit_card_id IS NOT NULL)
                    FROM transaction t JOIN month m ON m.id = t.month_id
                    JOIN wallet w ON w.id = m.wallet_id JOIN users u ON u.id = w.user_id
                    WHERE u.username = 'admin' AND w.name = 'Example wallet' AND t.installment_group_uuid IS NOT NULL
                    GROUP BY t.installment_group_uuid
                    """)) {
                int groups = 0;
                while (rows.next()) {
                    groups++;
                    assertEquals(12, rows.getInt(2));
                    assertEquals(new java.math.BigDecimal("1800.00"), rows.getBigDecimal(3));
                    assertEquals(1, rows.getInt(4));
                    assertEquals(12, rows.getInt(5));
                    assertEquals(12, rows.getInt(6));
                    assertTrue(rows.getBoolean(7));
                }
                assertEquals(2, groups);
            }
        }
    }

    @Test
    void persist_ShouldGenerateUniqueRequiredUuidsForEveryTable() throws Exception {
        seed();
        try (var statement = connection.createStatement()) {
            for (String table : new String[]{"wallet", "month", "transaction", "users", "refresh_tokens"}) {
                try (var rows = statement.executeQuery("SELECT count(*), count(uuid), count(DISTINCT uuid) FROM " + table)) {
                    assertTrue(rows.next()); assertEquals(2, rows.getInt(1));
                    assertEquals(2, rows.getInt(2)); assertEquals(2, rows.getInt(3));
                }
                assertEquals("23502", assertThrows(SQLException.class,
                        () -> statement.executeUpdate("UPDATE " + table + " SET uuid = NULL")).getSQLState());
                assertEquals("23505", assertThrows(SQLException.class,
                        () -> statement.executeUpdate("UPDATE " + table + " SET uuid = (SELECT uuid FROM " + table + " LIMIT 1)")).getSQLState());
            }
        }
    }

    @Test
    void persist_WhenEnumOrRelationshipInvalid_ShouldReject() throws Exception {
        seed();
        try (var statement = connection.createStatement()) {
            for (String sql : new String[]{"UPDATE transaction SET bank = 'INVALID'", "UPDATE users SET username = 'UPPERCASE'"}) {
                assertEquals("23514", assertThrows(SQLException.class, () -> statement.executeUpdate(sql)).getSQLState());
            }
            for (String sql : new String[]{"UPDATE transaction SET month_id = -1", "UPDATE month SET wallet_id = -1", "UPDATE wallet SET user_id = -1"}) {
                assertEquals("23503", assertThrows(SQLException.class, () -> statement.executeUpdate(sql)).getSQLState());
            }
            assertEquals("23502", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE wallet SET user_id = NULL")).getSQLState());
            assertEquals("23505", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE users SET username = 'same'")).getSQLState());
        }
    }
}
