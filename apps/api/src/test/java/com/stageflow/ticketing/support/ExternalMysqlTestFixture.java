package com.stageflow.ticketing.support;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class ExternalMysqlTestFixture {

    private static final String EXPECTED_DATABASE = "ticketing_atomicity";

    @Autowired
    protected JdbcTemplate jdbc;

    @DynamicPropertySource
    static void registerExternalMysql(DynamicPropertyRegistry registry) {
        String url = requiredEnvironment("TICKETING_ATOMICITY_DB_URL");
        requireDedicatedDatabase(url);

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username",
                () -> requiredEnvironment("TICKETING_ATOMICITY_DB_USERNAME"));
        registry.add("spring.datasource.password",
                () -> requiredEnvironment("TICKETING_ATOMICITY_DB_PASSWORD"));
    }

    @BeforeEach
    void resetReservationState() {
        jdbc.update("delete from payment_operator_actions");
        jdbc.update("delete from payment_idempotency");
        jdbc.update("delete from payment_refunds");
        jdbc.update("delete from payments");
        jdbc.update("delete from payment_attempts");
        jdbc.update("delete from payment_webhook_events");
        jdbc.update("delete from payment_orders");
        jdbc.update("delete from reservations");
        jdbc.update("alter table reservations auto_increment = 901");
        jdbc.update("delete from queue_entries");
        jdbc.update("update seats set status = 'AVAILABLE'");
    }

    protected void insertPending(long id, long userId, long seatId) {
        jdbc.update("""
                insert into reservations (
                    id, user_id, seat_id, status, reserved_at, expires_at
                ) values (?, ?, ?, 'PENDING', current_timestamp, current_timestamp + interval 10 minute)
                """, id, userId, seatId);
    }

    protected String status(String table, String keyColumn, Object key) {
        Map<String, String> allowedKeys = Map.of(
                "seats", "id",
                "reservations", "id",
                "queue_entries", "token"
        );
        if (!keyColumn.equals(allowedKeys.get(table))) {
            throw new IllegalArgumentException("Unsupported status lookup");
        }
        return jdbc.queryForObject(
                "select status from " + table + " where " + keyColumn + " = ?",
                String.class,
                key
        );
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required test environment: " + name);
        }
        return value;
    }

    private static void requireDedicatedDatabase(String url) {
        int queryStart = url.indexOf('?');
        String path = queryStart >= 0 ? url.substring(0, queryStart) : url;
        int databaseSeparator = path.lastIndexOf('/');
        String database = databaseSeparator >= 0 ? path.substring(databaseSeparator + 1) : "";
        if (!url.startsWith("jdbc:mysql://") || !EXPECTED_DATABASE.equals(database)) {
            throw new IllegalStateException(
                    "Atomicity tests require the dedicated MySQL database '" + EXPECTED_DATABASE + "'"
            );
        }
    }
}
