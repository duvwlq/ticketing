package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.feature.queue.QueueAdmissionService;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.reservation.ReservationDetail;
import com.stageflow.ticketing.feature.reservation.ReservationDetailRepository;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationService;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.reservation.ReservationTransitionService;
import com.stageflow.ticketing.feature.user.UserRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"db", "identity-harness"})
@TestPropertySource(properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testdata"
})
@Testcontainers
@WithUserDetails("user11")
class DbReadApiIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withUrlParam("connectionTimeZone", "UTC")
            .withUrlParam("forceConnectionTimeZoneToSession", "true")
            .withUrlParam("connectTimeout", "5000")
            .withUrlParam("socketTimeout", "5000");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private QueueEntryService queueEntryService;

    @Autowired
    private QueueEntryRepository queueEntryRepository;

    @Autowired
    private QueueAdmissionService queueAdmissionService;

    @Autowired
    private ReservationCreationService reservationCreationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private ReservationDetailRepository reservationDetailRepository;

    @Autowired
    private ReservationTransitionService reservationTransitionService;

    @Autowired
    private ReservationExpirationService reservationExpirationService;

    @BeforeEach
    void resetMutableState() {
        jdbcTemplate.update("delete from payment_operator_actions");
        jdbcTemplate.update("delete from payment_idempotency");
        jdbcTemplate.update("delete from payment_refunds");
        jdbcTemplate.update("delete from payments");
        jdbcTemplate.update("delete from payment_attempts");
        jdbcTemplate.update("delete from payment_webhook_events");
        jdbcTemplate.update("delete from payment_orders");
        jdbcTemplate.update("delete from reservations");
        jdbcTemplate.update("alter table reservations auto_increment = 901");
        jdbcTemplate.update("delete from queue_entries");
        jdbcTemplate.update("delete from events where id >= 2");
        jdbcTemplate.update("delete from users where id >= 20");
        jdbcTemplate.update("update seats set status = 'AVAILABLE'");
    }

    @Test
    void includesDatabaseInDbProfileReadiness() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.readinessState.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void readsCanonicalEventsAndUsersThroughJpaAdapters() throws Exception {
        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].title").value("StageFlow Live"))
                .andExpect(jsonPath("$[0].bookingOpenAt").value("2026-07-01T10:00:00Z"));

        mockMvc.perform(get("/api/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedules[0].id").value(101))
                .andExpect(jsonPath("$.schedules[0].startsAt").value("2026-07-01T19:00:00Z"));

        assertThat(userRepository.existsById(11L)).isTrue();
        assertThat(userRepository.existsById(999L)).isFalse();
    }

    @Test
    void readsCanonicalSeatsThroughJpaAdapter() throws Exception {
        mockMvc.perform(get("/api/schedules/101/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].id").value(301))
                .andExpect(jsonPath("$[0].seatNumber").value("A-01"))
                .andExpect(jsonPath("$[0].price").value(120000))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));
    }

    @Test
    void readsReservationAndCurrentSeatStatusThroughJpaAdapters() throws Exception {
        jdbcTemplate.update("update seats set status = 'HELD' where id = 301");
        jdbcTemplate.update("""
                insert into reservations (
                    id, user_id, seat_id, status, reserved_at, expires_at
                ) values (
                    901, 11, 301, 'PENDING',
                    '2026-07-01 10:01:00',
                    '2026-07-01 10:11:00'
                )
                """);

        mockMvc.perform(get("/api/reservations/901"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(901))
                .andExpect(jsonPath("$.userId").value(11))
                .andExpect(jsonPath("$.seatId").value(301))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"))
                .andExpect(jsonPath("$.reservedAt").value("2026-07-01T10:01:00Z"))
                .andExpect(jsonPath("$.expiresAt").value("2026-07-01T10:11:00Z"));

        mockMvc.perform(get("/api/reservations/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
    }

    @Test
    void reservationDetailReadsOnlyConsistentTuplesDuringTransitions() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2099-07-01T10:11:00Z");
        assertConsistentReadsDuringTransition(
                901L,
                () -> reservationTransitionService.confirm(901L, 11L),
                List.of("PENDING", "HELD"),
                List.of("CONFIRMED", "SOLD")
        );

        insertPendingReservation(902L, 12L, 302L, "2099-07-01T10:11:00Z");
        assertConsistentReadsDuringTransition(
                902L,
                () -> reservationTransitionService.cancel(902L, 12L),
                List.of("PENDING", "HELD"),
                List.of("CANCELLED", "AVAILABLE")
        );

        insertPendingReservation(903L, 13L, 303L, "2000-07-01T10:11:00Z");
        assertConsistentReadsDuringTransition(
                903L,
                reservationExpirationService::expirePendingReservations,
                List.of("PENDING", "HELD"),
                List.of("EXPIRED", "AVAILABLE")
        );
    }

    @Test
    void createsReadsAndAdmitsQueueEntriesThroughJpaAdapter() throws Exception {
        QueueEntry first = queueEntryService.enter(1L, 11L);
        QueueEntry second = queueEntryService.enter(1L, 12L);
        QueueEntry third = queueEntryService.enter(1L, 13L);

        QueueAdmissionService.AdmissionResult admitted = queueAdmissionService.allowNext(1L, 2);

        assertThat(admitted.allowedTokens()).containsExactly(first.token(), second.token());
        assertThat(queueEntryService.findByToken(first.token(), first.userId()).status()).isEqualTo(QueueEntryStatus.ALLOWED);
        assertThat(queueEntryService.findByToken(second.token(), second.userId()).status()).isEqualTo(QueueEntryStatus.ALLOWED);
        assertThat(queueEntryService.findByToken(third.token(), third.userId()).status()).isEqualTo(QueueEntryStatus.WAITING);

        mockMvc.perform(get("/api/queue/entries/{token}", first.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.status").value("ALLOWED"))
                .andExpect(jsonPath("$.allowed").value(true));

        mockMvc.perform(post("/api/queue/entries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId": 1}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ACTIVE_QUEUE_ENTRY"));
    }

    @Test
    void startsQueuePositionAtOneForEachDatabaseEvent() {
        jdbcTemplate.update("""
                insert into events (
                    id, title, venue, booking_open_at, booking_close_at
                ) values (
                    2, 'Second Event', 'Busan Hall',
                    '2026-07-01 10:00:00', '2026-07-05 10:00:00'
                )
                """);

        QueueEntry firstEvent = queueEntryService.enter(1L, 11L);
        QueueEntry secondEvent = queueEntryService.enter(2L, 11L);

        assertThat(firstEvent.position()).isEqualTo(1L);
        assertThat(secondEvent.position()).isEqualTo(1L);
    }

    @Test
    void hidesDatabaseQueueEntryFromWrongOwnerWithoutChangingState() throws Exception {
        QueueEntry entry = queueEntryService.enter(1L, 11L);

        mockMvc.perform(get("/api/queue/entries/{token}", entry.token())
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));

        assertThat(queueEntryRepository.findByToken(entry.token()).orElseThrow().status())
                .isEqualTo(QueueEntryStatus.WAITING);
        mockMvc.perform(get("/api/queue/entries/{token}", entry.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    void expiredWaitingEntriesDoNotConsumeDatabaseAdmissionCapacity() {
        for (long userId = 20L; userId < 26L; userId++) {
            jdbcTemplate.update(
                    "insert into users (id, name, email) values (?, ?, ?)",
                    userId,
                    "Capacity User " + userId,
                    "capacity-" + userId + "@stageflow.com"
            );
        }
        for (int index = 0; index < 3; index++) {
            jdbcTemplate.update("""
                    insert into queue_entries (
                        token, event_id, user_id, position, status, entered_at, expires_at
                    ) values (?, 1, ?, ?, 'WAITING', current_timestamp - interval 20 minute,
                              current_timestamp - interval 5 minute)
                    """, "stale-" + index, 20L + index, 1L + index);
            jdbcTemplate.update("""
                    insert into queue_entries (
                        token, event_id, user_id, position, status, entered_at, expires_at
                    ) values (?, 1, ?, ?, 'WAITING', current_timestamp,
                              current_timestamp + interval 15 minute)
                    """, "valid-" + index, 23L + index, 4L + index);
        }

        QueueAdmissionService.AdmissionResult result = queueAdmissionService.allowNext(1L, 3);

        assertThat(result.allowedTokens()).containsExactly("valid-0", "valid-1", "valid-2");
        assertThat(jdbcTemplate.queryForList(
                "select status from queue_entries where token like 'stale-%' order by position",
                String.class
        )).containsExactly("EXPIRED", "EXPIRED", "EXPIRED");
        assertThat(jdbcTemplate.queryForList(
                "select status from queue_entries where token like 'valid-%' order by position",
                String.class
        )).containsExactly("ALLOWED", "ALLOWED", "ALLOWED");
    }

    @Test
    void serializesConcurrentEntryCreationPerEvent() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Object>> calls = java.util.stream.IntStream.range(0, 12)
                    .mapToObj(index -> (Callable<Object>) () -> enterOrError(11L))
                    .toList();
            List<Object> results = executor.invokeAll(calls).stream().map(this::await).toList();

            assertThat(results).filteredOn(QueueEntry.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(result -> result ==
                    com.stageflow.ticketing.common.error.ErrorCode.DUPLICATE_ACTIVE_QUEUE_ENTRY).hasSize(11);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from queue_entries where event_id = 1 and user_id = 11",
                    Integer.class
            )).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentAdmissionWorkersNeverClaimSameEntry() throws Exception {
        for (long userId = 20L; userId < 32L; userId++) {
            jdbcTemplate.update(
                    "insert into users (id, name, email) values (?, ?, ?)",
                    userId,
                    "Worker User " + userId,
                    "worker-" + userId + "@stageflow.com"
            );
            queueEntryService.enter(1L, userId);
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<QueueAdmissionService.AdmissionResult> results = executor.invokeAll(List.of(
                            (Callable<QueueAdmissionService.AdmissionResult>) () ->
                                    queueAdmissionService.allowNext(1L, 5),
                            (Callable<QueueAdmissionService.AdmissionResult>) () ->
                                    queueAdmissionService.allowNext(1L, 5)
                    )).stream()
                    .map(this::<QueueAdmissionService.AdmissionResult>await)
                    .toList();
            List<String> allowedTokens = results.stream()
                    .flatMap(result -> result.allowedTokens().stream())
                    .toList();

            assertThat(allowedTokens).hasSize(10);
            assertThat(new HashSet<>(allowedTokens)).hasSize(10);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from queue_entries where status = 'ALLOWED'",
                    Integer.class
            )).isEqualTo(10);
            assertThat(jdbcTemplate.queryForList(
                    "select position from queue_entries where status = 'ALLOWED' order by position",
                    Long.class
            )).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L);
            assertThat(jdbcTemplate.queryForList(
                    "select position from queue_entries where status = 'WAITING' order by position",
                    Long.class
            )).containsExactly(11L, 12L);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void createsReservationAsOneDatabaseTransaction() throws Exception {
        QueueEntry token = queueEntryService.enter(1L, 11L);
        queueAdmissionService.allowNext(1L, 10);

        mockMvc.perform(post("/api/reservations")
                        .header("X-Queue-Token", token.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 301}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value(901))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.seatStatus").value("HELD"));

        assertThat(jdbcTemplate.queryForObject(
                "select status from seats where id = 301",
                String.class
        )).isEqualTo("HELD");
        assertThat(jdbcTemplate.queryForObject(
                "select status from queue_entries where token = ?",
                String.class,
                token.token()
        )).isEqualTo("CONSUMED");
        assertThat(jdbcTemplate.queryForObject(
                "select status from reservations where id = 901",
                String.class
        )).isEqualTo("PENDING");
    }

    @Test
    void allowsExactlyOneDatabaseReservationForSeatCompetition() throws Exception {
        QueueEntry user11 = queueEntryService.enter(1L, 11L);
        QueueEntry user12 = queueEntryService.enter(1L, 12L);
        queueAdmissionService.allowNext(1L, 10);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> calls = List.of(
                    () -> reserveOrError(user11.token(), 11L, 301L),
                    () -> reserveOrError(user12.token(), 12L, 301L)
            );
            List<Object> results = executor.invokeAll(calls).stream().map(this::await).toList();

            assertThat(results).filteredOn(Reservation.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(result -> result ==
                    com.stageflow.ticketing.common.error.ErrorCode.SEAT_NOT_RESERVABLE).hasSize(1);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from reservations where seat_id = 301 and status = 'PENDING'",
                    Integer.class
            )).isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from queue_entries where status = 'CONSUMED'",
                    Integer.class
            )).isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from queue_entries where status = 'ALLOWED'",
                    Integer.class
            )).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rollsBackSeatAndTokenWhenReservationInsertFails() {
        jdbcTemplate.update("""
                insert into reservations (
                    id, user_id, seat_id, status, reserved_at, expires_at
                ) values (
                    900, 13, 301, 'PENDING',
                    '2026-07-01 09:00:00',
                    '2026-07-01 09:10:00'
                )
                """);
        QueueEntry token = queueEntryService.enter(1L, 11L);
        queueAdmissionService.allowNext(1L, 10);

        assertThatThrownBy(() -> reservationCreationService.create(token.token(), 11L, 301L))
                .isInstanceOf(ApiException.class);

        assertThat(jdbcTemplate.queryForObject(
                "select status from seats where id = 301",
                String.class
        )).isEqualTo("AVAILABLE");
        assertThat(jdbcTemplate.queryForObject(
                "select status from queue_entries where token = ?",
                String.class,
                token.token()
        )).isEqualTo("ALLOWED");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from reservations",
                Integer.class
        )).isEqualTo(1);
    }

    @Test
    void mapsConcurrentUserPendingConstraintToContractError() throws Exception {
        Instant reservedAt = Instant.parse("2026-07-01T10:01:00Z");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Object>> calls = List.of(
                    () -> saveOrError(new Reservation(
                            0L, 11L, 301L, ReservationStatus.PENDING,
                            reservedAt, reservedAt.plusSeconds(600))),
                    () -> saveOrError(new Reservation(
                            0L, 11L, 302L, ReservationStatus.PENDING,
                            reservedAt, reservedAt.plusSeconds(600)))
            );
            List<Object> results = executor.invokeAll(calls).stream().map(this::await).toList();

            assertThat(results).filteredOn(Reservation.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(result -> result ==
                    com.stageflow.ticketing.common.error.ErrorCode.USER_PENDING_RESERVATION_LIMIT_EXCEEDED)
                    .hasSize(1);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from reservations where user_id = 11 and status = 'PENDING'",
                    Integer.class
            )).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void paymentConfirmationAndUnpaidCancellationUseDatabaseTransactions() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2099-07-01T10:11:00Z");

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "db-payment-request-0901")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":901}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paymentStatus").value("CAPTURED"));

        insertPendingReservation(902L, 12L, 302L, "2099-07-01T10:11:00Z");

        mockMvc.perform(post("/api/reservations/{reservationId}/cancel", 902L)
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.seatStatus").value("AVAILABLE"));

        assertDatabaseState(901L, 301L, "CONFIRMED", "SOLD");
        assertDatabaseState(902L, 302L, "CANCELLED", "AVAILABLE");
    }

    @Test
    void rejectsExpiredReservationPaymentWithoutChangingDatabaseState() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2000-07-01T10:11:00Z");

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "db-expired-payment-0901")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":901}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PAYABLE"));

        assertDatabaseState(901L, 301L, "PENDING", "HELD");
    }

    @Test
    void hidesReservationFromWrongOwnerWithoutChangingDatabaseState() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2099-07-01T10:11:00Z");

        mockMvc.perform(get("/api/reservations/{reservationId}", 901L)
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        mockMvc.perform(post("/api/payments")
                        .with(httpBasic("user12", "stageflow-user"))
                        .header("Idempotency-Key", "db-wrong-owner-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":901}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        mockMvc.perform(post("/api/reservations/{reservationId}/cancel", 901L)
                        .with(httpBasic("user12", "stageflow-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));

        assertDatabaseState(901L, 301L, "PENDING", "HELD");
    }

    @Test
    void databaseConfirmAndCancelCompetitionHasOneConsistentWinner() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2099-07-01T10:11:00Z");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Object> results = executor.invokeAll(List.of(
                            (Callable<Object>) () -> transitionOrError(() ->
                                    reservationTransitionService.confirm(901L, 11L)),
                            (Callable<Object>) () -> transitionOrError(() ->
                                    reservationTransitionService.cancel(901L, 11L))
                    )).stream()
                    .map(this::await)
                    .toList();

            assertThat(results).filteredOn(ReservationTransitionService.TransitionResult.class::isInstance)
                    .hasSize(1);
            assertThat(results).filteredOn(com.stageflow.ticketing.common.error.ErrorCode.class::isInstance)
                    .hasSize(1);
            assertThat(readDatabaseState(901L, 301L)).isIn(
                    List.of("CONFIRMED", "SOLD"),
                    List.of("CANCELLED", "AVAILABLE")
            );
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void databaseConfirmAndExpirationCompetitionHasOneConsistentWinner() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2000-07-01T10:11:00Z");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Object> results = executor.invokeAll(List.of(
                            (Callable<Object>) () -> transitionOrError(() ->
                                    reservationTransitionService.confirm(901L, 11L)),
                            (Callable<Object>) reservationExpirationService::expirePendingReservations
                    )).stream()
                    .map(this::await)
                    .toList();

            assertThat(readDatabaseState(901L, 301L)).isIn(
                    List.of("PENDING", "HELD"),
                    List.of("EXPIRED", "AVAILABLE")
            );
            assertThat(results).contains(com.stageflow.ticketing.common.error.ErrorCode.RESERVATION_NOT_CONFIRMABLE);
            assertThat(results).anyMatch(ReservationExpirationService.ExpirationResult.class::isInstance);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentDatabaseExpirationWorkersDoNotProcessReservationTwice() throws Exception {
        insertPendingReservation(901L, 11L, 301L, "2000-07-01T10:11:00Z");
        insertPendingReservation(902L, 12L, 302L, "2000-07-01T10:11:00Z");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<ReservationExpirationService.ExpirationResult> results = executor.invokeAll(List.of(
                            (Callable<ReservationExpirationService.ExpirationResult>)
                                    reservationExpirationService::expirePendingReservations,
                            (Callable<ReservationExpirationService.ExpirationResult>)
                                    reservationExpirationService::expirePendingReservations
                    )).stream()
                    .map(this::<ReservationExpirationService.ExpirationResult>await)
                    .toList();
            List<Long> expiredIds = results.stream()
                    .flatMap(result -> result.expiredReservationIds().stream())
                    .toList();

            assertThat(expiredIds).containsExactlyInAnyOrder(901L, 902L);
            assertThat(new HashSet<>(expiredIds)).hasSize(2);
            assertDatabaseState(901L, 301L, "EXPIRED", "AVAILABLE");
            assertDatabaseState(902L, 302L, "EXPIRED", "AVAILABLE");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void databaseExpirationSelectionUsesStrictBeforeCutoff() {
        Instant cutoff = Instant.parse("2026-07-01T10:11:00Z");
        insertPendingReservation(901L, 11L, 301L, "2026-07-01T10:10:59Z");
        insertPendingReservation(902L, 12L, 302L, "2026-07-01T10:11:00Z");
        insertPendingReservation(903L, 13L, 303L, "2026-07-01T10:11:01Z");

        assertThat(reservationRepository.findPendingExpiringBeforeForUpdate(cutoff, 100))
                .extracting(Reservation::id)
                .containsExactly(901L);
    }

    private Object enterOrError(long userId) {
        try {
            return queueEntryService.enter(1L, userId);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private Object reserveOrError(String token, long userId, long seatId) {
        try {
            return reservationCreationService.create(token, userId, seatId);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private Object saveOrError(Reservation reservation) {
        try {
            return reservationRepository.saveNew(reservation);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private Object transitionOrError(Callable<ReservationTransitionService.TransitionResult> transition) {
        try {
            return transition.call();
        } catch (ApiException exception) {
            return exception.errorCode();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private void insertPendingReservation(long reservationId, long userId, long seatId, String expiresAt) {
        jdbcTemplate.update("update seats set status = 'HELD' where id = ?", seatId);
        jdbcTemplate.update("""
                insert into reservations (
                    id, user_id, seat_id, status, reserved_at, expires_at
                ) values (?, ?, ?, 'PENDING', '2000-07-01 10:01:00', ?)
                """, reservationId, userId, seatId,
                java.sql.Timestamp.from(java.time.Instant.parse(expiresAt)));
    }

    private void assertDatabaseState(
            long reservationId,
            long seatId,
            String reservationStatus,
            String seatStatus
    ) {
        assertThat(readDatabaseState(reservationId, seatId))
                .containsExactly(reservationStatus, seatStatus);
    }

    private List<String> readDatabaseState(long reservationId, long seatId) {
        return List.of(
                jdbcTemplate.queryForObject(
                        "select status from reservations where id = ?", String.class, reservationId),
                jdbcTemplate.queryForObject(
                        "select status from seats where id = ?", String.class, seatId)
        );
    }

    private void assertConsistentReadsDuringTransition(
            long reservationId,
            Callable<?> transition,
            List<String> before,
            List<String> after
    ) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> transitionFuture = executor.submit(() -> {
                start.await();
                return transition.call();
            });
            List<Future<List<String>>> readFutures = java.util.stream.IntStream.range(0, 60)
                    .mapToObj(index -> executor.submit(() -> {
                        start.await();
                        return readDetailState(reservationId);
                    }))
                    .toList();

            start.countDown();
            List<List<String>> observed = readFutures.stream().map(this::<List<String>>await).toList();
            await(transitionFuture);

            assertThat(observed).allMatch(state -> state.equals(before) || state.equals(after));
            assertThat(readDetailState(reservationId)).isEqualTo(after);
        } finally {
            executor.shutdownNow();
        }
    }

    private List<String> readDetailState(long reservationId) {
        ReservationDetail detail = reservationDetailRepository.findById(reservationId).orElseThrow();
        return List.of(detail.reservation().status().name(), detail.seatStatus().name());
    }

    private <T> T await(Future<T> future) {
        try {
            return future.get();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
