package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stageflow.ticketing.feature.event.EventRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.user.UserRepository;
import com.stageflow.ticketing.feature.member.MemberRepository;
import com.stageflow.ticketing.common.security.identity.ExternalIdentityRepository;
import com.stageflow.ticketing.common.security.identity.ExternalIdentityKey;
import com.stageflow.ticketing.common.security.identity.PrincipalType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("db")
@TestPropertySource(properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testdata"
})
@Testcontainers
class DbFoundationIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withUrlParam("connectionTimeZone", "UTC")
            .withUrlParam("forceConnectionTimeZoneToSession", "true")
            .withUrlParam("connectTimeout", "5000")
            .withUrlParam("socketTimeout", "5000");

    // DB adapters replace these ports in later batches. Mocks let Batch 1 verify the full DB context now.
    @MockBean
    private EventRepository eventRepository;

    @MockBean
    private QueueEntryRepository queueEntryRepository;

    @MockBean
    private ReservationRepository reservationRepository;

    @MockBean
    private SeatRepository seatRepository;

    @MockBean
    private MemberRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Autowired
    private ExternalIdentityRepository externalIdentityRepository;

    @BeforeEach
    void clearMutableTables() {
        jdbcTemplate.update("delete from reservations");
        jdbcTemplate.update("delete from queue_entries");
    }

    @Test
    void startsDbProfileAndConnectsToMigratedMysql() {
        String databaseProduct = jdbcTemplate.queryForObject(
                "select version()",
                String.class
        );

        assertThat(databaseProduct).startsWith("8.4.");
        assertThat(flyway.info().applied()).hasSize(6);
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(jdbcTemplate.queryForList("""
                select table_name
                from information_schema.tables
                where table_schema = database()
                """, String.class)).contains(
                "events",
                "schedules",
                "seats",
                "users",
                "external_identities",
                "queue_entries",
                "reservations",
                "rate_limit_buckets",
                "payment_orders",
                "payment_attempts",
                "payments",
                "payment_refunds",
                "payment_idempotency",
                "payment_webhook_events",
                "payment_operator_actions"
        );
    }

    @Test
    void loadsCanonicalSeedData() {
        assertThat(jdbcTemplate.queryForObject(
                "select title from events where id = 1",
                String.class
        )).isEqualTo("StageFlow Live");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from schedules where event_id = 1",
                Integer.class
        )).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select group_concat(seat_number order by id separator ',') from seats where schedule_id = 101",
                String.class
        )).isEqualTo("A-01,A-02,A-03,A-04,A-05,A-06,A-07,A-08,A-09,A-10");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from seats where grade = 'VIP' and price = 120000 and status = 'AVAILABLE'",
                Integer.class
        )).isEqualTo(10);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from users where id in (11, 12, 13)",
                Integer.class
        )).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("""
                select count(*)
                from external_identities
                where issuer = 'https://issuer.stageflow.test'
                  and principal_type = 'USER'
                  and user_id in (11, 12, 13)
                """, Integer.class)).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("""
                select count(*)
                from external_identities
                where issuer = 'https://issuer.stageflow.test'
                  and subject = 'stageflow-operator'
                  and principal_type = 'OPERATOR'
                  and user_id is null
                """, Integer.class)).isEqualTo(1);
        assertThat(externalIdentityRepository.findByKey(new ExternalIdentityKey(
                "https://issuer.stageflow.test",
                "stageflow-user-11"
        ))).hasValueSatisfying(identity -> {
            assertThat(identity.principalType()).isEqualTo(PrincipalType.USER);
            assertThat(identity.userId()).isEqualTo(11L);
        });
    }

    @Test
    void enforcesOneActiveQueueEntryPerEventAndUser() {
        insertQueueEntry("queue-11-first", 11L, 1L, "WAITING");

        assertThatThrownBy(() -> insertQueueEntry("queue-11-duplicate", 11L, 2L, "ALLOWED"))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);

        jdbcTemplate.update("""
                update queue_entries
                set status = 'CONSUMED'
                where token = 'queue-11-first'
                """);
        insertQueueEntry("queue-11-next", 11L, 2L, "ALLOWED");

        assertThat(jdbcTemplate.queryForObject("""
                select count(*)
                from queue_entries
                where event_id = 1
                  and user_id = 11
                  and status in ('WAITING', 'ALLOWED')
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    void enforcesPendingReservationLimitsWithPartialIndexes() {
        insertReservation(901L, 11L, 301L, "PENDING");

        assertThatThrownBy(() -> insertReservation(902L, 12L, 301L, "PENDING"))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
        assertThatThrownBy(() -> insertReservation(903L, 11L, 302L, "PENDING"))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);

        jdbcTemplate.update("update reservations set status = 'CONFIRMED' where id = 901");
        insertReservation(902L, 12L, 301L, "PENDING");

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from reservations where seat_id = 301",
                Integer.class
        )).isEqualTo(2);
    }

    @Test
    void rejectsValuesOutsideDomainConstraints() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into seats (id, schedule_id, seat_number, grade, price, status)
                values (999, 101, 'X-01', 'VIP', 120000, 'BROKEN')
                """))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into external_identities (issuer, subject, principal_type, user_id)
                values ('https://issuer.stageflow.test', 'broken-operator', 'OPERATOR', 11)
                """))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into external_identities (issuer, subject, principal_type, user_id)
                values ('https://issuer.stageflow.test', 'stageflow-user-11', 'USER', 11)
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into reservations (id, user_id, seat_id, status, reserved_at, expires_at)
                values (999, 11, 301, 'PENDING',
                        '2026-07-01 10:10:00',
                        '2026-07-01 10:00:00')
                """))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    private void insertQueueEntry(String token, long userId, long position, String status) {
        jdbcTemplate.update("""
                insert into queue_entries (
                    token, event_id, user_id, position, status, entered_at, expires_at
                ) values (
                    ?, 1, ?, ?, ?,
                    '2026-07-01 10:00:00',
                    '2026-07-01 10:15:00'
                )
                """, token, userId, position, status);
    }

    private void insertReservation(long id, long userId, long seatId, String status) {
        jdbcTemplate.update("""
                insert into reservations (
                    id, user_id, seat_id, status, reserved_at, expires_at
                ) values (
                    ?, ?, ?, ?,
                    '2026-07-01 10:01:00',
                    '2026-07-01 10:11:00'
                )
                """, id, userId, seatId, status);
    }
}
