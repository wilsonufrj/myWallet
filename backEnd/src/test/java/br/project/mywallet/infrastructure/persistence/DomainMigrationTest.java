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
    void migrate_ShouldSeedAdminAndThreeMonthsWithTransactionsOnlyOnce() throws Exception {
        assertEquals(6, flyway.migrate().migrationsExecuted);
        assertExampleData();
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertExampleData();
    }

    @Test
    void migrate_WhenAdminAlreadyExists_ShouldPreserveCredentialsAndOtherWallets() throws Exception {
        Flyway.configure().configuration(flyway.getConfiguration()).target("5").load().migrate();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO users (username, password_hash, name, email) "
                    + "VALUES ('admin', 'existing-hash', 'Existing admin', 'existing@example.com')");
            statement.executeUpdate("INSERT INTO wallet (name, user_id) SELECT 'Existing wallet', id FROM users WHERE username = 'admin'");
        }
        assertEquals(1, flyway.migrate().migrationsExecuted);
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
                           count(*) FILTER (WHERE t.status = 'UNPAID'),
                           bool_and(extract(year FROM t.date) = m.year
                               AND upper(to_char(t.date, 'FMMonth')) = m.name),
                           count(DISTINCT date_trunc('month', t.date))
                    FROM month m JOIN wallet w ON w.id = m.wallet_id
                    JOIN users u ON u.id = w.user_id JOIN transaction t ON t.month_id = m.id
                    WHERE u.username = 'admin'
                    GROUP BY m.id, m.name, m.year
                    """)) {
                int months = 0;
                while (rows.next()) {
                    months++;
                    assertEquals(4, rows.getInt(3));
                    assertEquals(1, rows.getInt(4));
                    assertEquals(1, rows.getInt(5));
                    assertTrue(rows.getBoolean(6));
                    assertEquals(1, rows.getInt(7));
                }
                assertEquals(3, months);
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
