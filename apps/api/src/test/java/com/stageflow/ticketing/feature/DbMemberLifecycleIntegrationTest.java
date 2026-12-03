package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.member.CapturingVerificationDelivery;
import com.stageflow.ticketing.feature.member.Member;
import com.stageflow.ticketing.feature.member.MemberAccountService;
import com.stageflow.ticketing.feature.member.MemberProvisioningService;
import com.stageflow.ticketing.feature.member.MemberRepository;
import com.stageflow.ticketing.feature.member.MemberStatus;
import com.stageflow.ticketing.feature.member.MemberVerificationService;
import com.stageflow.ticketing.feature.member.MemberIdentityActorAccessPolicy;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationService;
import com.stageflow.ticketing.feature.reservation.ReservationRepository;
import com.stageflow.ticketing.feature.reservation.ReservationStatus;
import com.stageflow.ticketing.feature.reservation.ReservationTransitionService;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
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
class DbMemberLifecycleIntegrationTest {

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
    private ObjectMapper objectMapper;

    @Autowired
    private CapturingVerificationDelivery delivery;

    @Autowired
    private MemberProvisioningService provisioning;

    @Autowired
    private MemberVerificationService verification;

    @Autowired
    private MemberAccountService accounts;

    @Autowired
    private MemberRepository members;

    @Autowired
    private ReservationRepository reservations;

    @Autowired
    private SeatRepository seats;

    @Autowired
    private ReservationCreationService reservationCreation;

    @Autowired
    private ReservationTransitionService reservationTransition;

    @Autowired
    private ReservationExpirationService reservationExpiration;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private QueueEntryService queueEntries;

    @Autowired
    private MemberIdentityActorAccessPolicy identityAccess;

    @Test
    void persistsProvisioningAndVerificationThroughHttp() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String response = mockMvc.perform(post("/api/admin/members")
                        .with(httpBasic("operator", "stageflow-operator"))
                        .contentType("application/json")
                        .content("""
                                {"subject":"%s","name":"DB Member","email":"%s@example.com"}
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andReturn().getResponse().getContentAsString();

        JsonNode body = objectMapper.readTree(response);
        long memberId = body.get("memberId").asLong();
        String token = delivery.latestFor(memberId).orElseThrow().rawToken();

        mockMvc.perform(post("/api/members/verifications/consume")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(java.util.Map.of("token", token))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(members.findById(memberId).orElseThrow().status()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void serializesDuplicateEmailAndPersistsLifecycleAuditState() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = "shared-" + suffix + "@example.com";
        List<Object> results = race(
                () -> provisionOrCode("first-" + suffix, email),
                () -> provisionOrCode("second-" + suffix, email.toUpperCase())
        );

        assertThat(results).filteredOn(Member.class::isInstance).hasSize(1);
        assertThat(results).contains(ErrorCode.MEMBER_EMAIL_CONFLICT);

        Member pending = (Member) results.stream().filter(Member.class::isInstance).findFirst().orElseThrow();
        String token = delivery.latestFor(pending.id()).orElseThrow().rawToken();
        Member active = verification.consume(token);
        Member suspended = accounts.suspend(active.id(), active.version(), "risk review");
        Member reactivated = accounts.reactivate(suspended.id(), suspended.version(), "review complete");
        Member withdrawn = accounts.withdraw(reactivated.id(), reactivated.version());

        assertThat(withdrawn.status()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(withdrawn.name()).isNull();
        assertThat(withdrawn.email()).isNull();
        assertThat(withdrawn.pendingEmail()).isNull();
        assertThat(identityAccess.canAuthenticate(withdrawn.id())).isFalse();
    }

    @Test
    void suspendedMemberTicketingWritesFailWithoutStateChange() {
        Member active = activeMember("inactive-gate");
        Member suspended = accounts.suspend(active.id(), active.version(), "deterministic gate");
        int queueCount = jdbc.queryForObject(
                "select count(*) from queue_entries where user_id = ?", Integer.class, active.id());
        int reservationCount = jdbc.queryForObject(
                "select count(*) from reservations where user_id = ?", Integer.class, active.id());

        ApiException queueError = catchThrowableOfType(
                () -> queueEntries.enter(1, active.id()), ApiException.class);
        ApiException reservationError = catchThrowableOfType(
                () -> reservationCreation.create("not-used", active.id(), 307), ApiException.class);

        assertThat(queueError.errorCode()).isEqualTo(ErrorCode.MEMBER_NOT_ACTIVE);
        assertThat(reservationError.errorCode()).isEqualTo(ErrorCode.MEMBER_NOT_ACTIVE);
        assertThat(members.findById(active.id()).orElseThrow()).isEqualTo(suspended);
        assertThat(jdbc.queryForObject(
                "select count(*) from queue_entries where user_id = ?", Integer.class, active.id()))
                .isEqualTo(queueCount);
        assertThat(jdbc.queryForObject(
                "select count(*) from reservations where user_id = ?", Integer.class, active.id()))
                .isEqualTo(reservationCount);
        assertThat(seats.findById(307).orElseThrow().status()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void suspendAndConfirmConvergeToAllowedTuple() throws Exception {
        Member active = activeMember("suspend-confirm");
        long reservationId = insertPendingReservation(active.id(), 309, Instant.now().plusSeconds(600));

        race(
                () -> transitionOrCode(() ->
                        accounts.suspend(active.id(), active.version(), "concurrent review")),
                () -> transitionOrCode(() ->
                        reservationTransition.confirm(reservationId, active.id()))
        );

        Member finalMember = members.findById(active.id()).orElseThrow();
        Reservation finalReservation = reservations.findById(reservationId).orElseThrow();
        SeatStatus seatStatus = seats.findById(309).orElseThrow().status();
        assertThat(finalMember.status()).isEqualTo(MemberStatus.SUSPENDED);
        assertThat(List.of(finalReservation.status(), seatStatus)).isIn(
                List.of(ReservationStatus.CONFIRMED, SeatStatus.SOLD),
                List.of(ReservationStatus.PENDING, SeatStatus.HELD)
        );
    }

    @Test
    void withdrawAndReservationCreateCannotLeaveWithdrawnPendingTuple() throws Exception {
        Member active = activeMember("withdraw-create");
        String token = "phase10-" + UUID.randomUUID();
        jdbc.update("""
                insert into queue_entries
                    (token, event_id, user_id, position, status, entered_at, expires_at)
                values (?, 1, ?, ?, 'ALLOWED', now(), now() + interval 15 minute)
                """, token, active.id(), 200000 + active.id());

        race(
                () -> transitionOrCode(() -> accounts.withdraw(active.id(), active.version())),
                () -> transitionOrCode(() -> reservationCreation.create(token, active.id(), 310))
        );

        Member finalMember = members.findById(active.id()).orElseThrow();
        boolean pending = reservations.existsPendingByUserId(active.id());
        SeatStatus seatStatus = seats.findById(310).orElseThrow().status();
        assertThat(finalMember.status() == MemberStatus.WITHDRAWN && pending).isFalse();
        assertThat(List.of(finalMember.status(), pending, seatStatus)).isIn(
                List.of(MemberStatus.WITHDRAWN, false, SeatStatus.AVAILABLE),
                List.of(MemberStatus.ACTIVE, true, SeatStatus.HELD)
        );
    }

    @Test
    void withdrawAndExpirationRetainOwnershipAndReleaseSeat() throws Exception {
        Member active = activeMember("withdraw-expire");
        long reservationId = insertPendingReservation(active.id(), 308, Instant.now().minusSeconds(1));

        race(
                () -> transitionOrCode(() -> accounts.withdraw(active.id(), active.version())),
                () -> transitionOrCode(reservationExpiration::expirePendingReservations)
        );

        Member finalMember = members.findById(active.id()).orElseThrow();
        Reservation finalReservation = reservations.findById(reservationId).orElseThrow();
        assertThat(finalReservation.userId()).isEqualTo(active.id());
        assertThat(finalReservation.status()).isEqualTo(ReservationStatus.EXPIRED);
        assertThat(seats.findById(308).orElseThrow().status()).isEqualTo(SeatStatus.AVAILABLE);
        assertThat(finalMember.status()).isIn(MemberStatus.ACTIVE, MemberStatus.WITHDRAWN);
    }

    private Object provisionOrCode(String subject, String email) {
        try {
            return provisioning.provision(subject, "Concurrent Member", email);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private Member activeMember(String prefix) {
        String suffix = UUID.randomUUID().toString();
        Member pending = provisioning.provision(
                prefix + "-" + suffix,
                "Race Member",
                prefix + "-" + suffix + "@example.com"
        );
        String token = delivery.latestFor(pending.id()).orElseThrow().rawToken();
        return verification.consume(token);
    }

    private long insertPendingReservation(long userId, long seatId, Instant expiresAt) {
        jdbc.update("update seats set status = 'HELD' where id = ?", seatId);
        Instant reservedAt = expiresAt.minusSeconds(600);
        var keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                insert into reservations (user_id, seat_id, status, reserved_at, expires_at)
                values (?, ?, 'PENDING', ?, ?)
                """, java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId);
            statement.setLong(2, seatId);
            statement.setTimestamp(3, java.sql.Timestamp.from(reservedAt));
            statement.setTimestamp(4, java.sql.Timestamp.from(expiresAt));
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Object transitionOrCode(Callable<?> operation) {
        try {
            return operation.call();
        } catch (ApiException exception) {
            return exception.errorCode();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private List<Object> race(Callable<Object> first, Callable<Object> second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            var futures = executor.invokeAll(List.of(first, second));
            return futures.stream().map(future -> {
                try {
                    return future.get();
                } catch (Exception exception) {
                    throw new AssertionError(exception);
                }
            }).toList();
        } finally {
            executor.shutdownNow();
        }
    }
}
