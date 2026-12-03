package com.stageflow.ticketing.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.queue.QueueAdmissionService;
import com.stageflow.ticketing.feature.queue.QueueEntry;
import com.stageflow.ticketing.feature.queue.QueueEntryRepository;
import com.stageflow.ticketing.feature.queue.QueueEntryService;
import com.stageflow.ticketing.feature.queue.QueueEntryStatus;
import com.stageflow.ticketing.feature.reservation.Reservation;
import com.stageflow.ticketing.feature.reservation.ReservationCreationService;
import com.stageflow.ticketing.feature.reservation.ReservationQueueStateConflictException;
import com.stageflow.ticketing.feature.reservation.ReservationTransitionService;
import com.stageflow.ticketing.support.ExternalMysqlTestFixture;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles({"db", "identity-harness"})
@TestPropertySource(properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testdata"
})
@Tag("mysql-atomicity")
@TestMethodOrder(OrderAnnotation.class)
class ReservationAtomicityMysqlTest extends ExternalMysqlTestFixture {

    @Autowired
    private QueueEntryService queueEntries;

    @Autowired
    private QueueAdmissionService admissions;

    @SpyBean
    private QueueEntryRepository queueRepository;

    @Autowired
    private ReservationCreationService reservations;

    @Autowired
    private ReservationTransitionService transitions;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @Order(1)
    void sameSeatCompetitionHasOneWinnerAndOneRejectedRequestWithConsistentRows() throws Exception {
        QueueEntry user11 = allow(11L);
        QueueEntry user12 = allow(12L);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Object> first = executor.submit(() -> compete(user11, ready, start));
            Future<Object> second = executor.submit(() -> compete(user12, ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Object> results = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertThat(results).filteredOn(Reservation.class::isInstance).hasSize(1);
            assertThat(results).contains(ErrorCode.SEAT_NOT_RESERVABLE);
            Reservation winner = results.stream().filter(Reservation.class::isInstance)
                    .map(Reservation.class::cast).findFirst().orElseThrow();
            long loser = winner.userId() == 11L ? 12L : 11L;

            DatabaseState state = readCommittedState();
            assertThat(state.mysqlVersion()).isEqualTo("8.4.8");
            assertThat(state.reservations()).containsExactly(
                    new ReservationRow(winner.id(), winner.userId(), 301L, "PENDING", 301L, winner.userId()));
            assertThat(state.seats()).containsExactly(new SeatRow(301L, "HELD"), new SeatRow(302L, "AVAILABLE"));
            assertThat(state.queues()).containsExactlyInAnyOrder(
                    new QueueRow(winner.userId(), "CONSUMED"), new QueueRow(loser, "ALLOWED"));
            System.out.printf("EVIDENCE same-seat outcomes=1-success/1-SEAT_NOT_RESERVABLE %s%n", state);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Order(2)
    void generatedPendingKeysRejectDuplicateSeatAndDuplicateUser() {
        insertPending(901L, 11L, 301L);

        assertThatThrownBy(() -> insertPending(902L, 12L, 301L))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_pending_reservation_seat");
        assertThatThrownBy(() -> insertPending(903L, 11L, 302L))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_pending_reservation_user");

        DatabaseState state = readCommittedState();
        assertThat(state.reservations()).containsExactly(new ReservationRow(901L, 11L, 301L, "PENDING", 301L, 11L));
        assertThat(state.seats()).containsExactly(new SeatRow(301L, "AVAILABLE"), new SeatRow(302L, "AVAILABLE"));
        assertThat(state.queues()).isEmpty();
        System.out.printf("EVIDENCE pending-unique rejected=same-seat+same-user fixture=direct-sql %s%n", state);
    }

    @Test
    @Order(3)
    void reservationInsertFailureRollsBackSeatAndLeavesQueueAllowed() {
        insertPending(900L, 13L, 301L);
        QueueEntry token = allow(11L);

        assertThatThrownBy(() -> reservations.create(token.token(), 11L, 301L))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.SEAT_NOT_RESERVABLE));

        assertRolledBackCreation(
                "insert-failure error=SEAT_NOT_RESERVABLE",
                List.of(new ReservationRow(900L, 13L, 301L, "PENDING", 301L, 13L)));
    }

    @Test
    @Order(4)
    void queueTransitionFailureRollsBackInsertedReservationAndSeatHold() {
        QueueEntry token = allow(11L);
        doReturn(Optional.empty()).when(queueRepository).changeStatus(
                token.token(), QueueEntryStatus.ALLOWED, QueueEntryStatus.CONSUMED);

        assertThatThrownBy(() -> reservations.create(token.token(), 11L, 301L))
                .isExactlyInstanceOf(ReservationQueueStateConflictException.class);

        assertRolledBackCreation("queue-failure cause=simulated-zero-row-transition", List.of());
    }

    @Test
    @Order(5)
    void unpaidCancellationCommitsCancelledAvailableTuple() {
        QueueEntry token = allow(11L);
        Reservation reservation = reservations.create(token.token(), 11L, 301L);

        transitions.cancel(reservation.id(), 11L);

        DatabaseState state = readCommittedState();
        assertThat(state.reservations()).containsExactly(
                new ReservationRow(reservation.id(), 11L, 301L, "CANCELLED", null, null));
        assertThat(state.seats()).containsExactly(new SeatRow(301L, "AVAILABLE"), new SeatRow(302L, "AVAILABLE"));
        assertThat(state.queues()).containsExactly(new QueueRow(11L, "CONSUMED"));
        System.out.printf("EVIDENCE cancel %s%n", state);
    }

    private void assertRolledBackCreation(String scenario, List<ReservationRow> expectedReservations) {
        DatabaseState state = readCommittedState();
        assertThat(state.reservations()).containsExactlyElementsOf(expectedReservations);
        assertThat(state.seats()).containsExactly(new SeatRow(301L, "AVAILABLE"), new SeatRow(302L, "AVAILABLE"));
        assertThat(state.queues()).containsExactly(new QueueRow(11L, "ALLOWED"));
        System.out.printf("EVIDENCE %s %s%n", scenario, state);
    }

    private QueueEntry allow(long userId) {
        QueueEntry entry = queueEntries.enter(1L, userId);
        admissions.allowNext(1L, 10);
        return queueRepository.findByToken(entry.token()).orElseThrow();
    }

    private Object compete(QueueEntry entry, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Competing requests did not start in time");
        }
        try {
            return reservations.create(entry.token(), entry.userId(), 301L);
        } catch (ApiException exception) {
            return exception.errorCode();
        }
    }

    private DatabaseState readCommittedState() {
        TransactionTemplate read = new TransactionTemplate(transactionManager);
        read.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        read.setReadOnly(true);
        return Objects.requireNonNull(read.execute(transaction -> new DatabaseState(
                jdbc.queryForObject("select version()", String.class),
                jdbc.query("""
                        select id, user_id, seat_id, status, pending_seat_id, pending_user_id
                        from reservations order by id
                        """, (row, index) -> new ReservationRow(
                        row.getLong("id"), row.getLong("user_id"), row.getLong("seat_id"),
                        row.getString("status"), row.getObject("pending_seat_id", Long.class),
                        row.getObject("pending_user_id", Long.class))),
                jdbc.query("select id, status from seats where id in (301, 302) order by id",
                        (row, index) -> new SeatRow(row.getLong("id"), row.getString("status"))),
                jdbc.query("select user_id, status from queue_entries order by user_id",
                        (row, index) -> new QueueRow(row.getLong("user_id"), row.getString("status"))))));
    }

    private record DatabaseState(
            String mysqlVersion, List<ReservationRow> reservations, List<SeatRow> seats, List<QueueRow> queues) {}
    private record ReservationRow(long id, long userId, long seatId, String status,
                                  Long pendingSeatId, Long pendingUserId) {}
    private record SeatRow(long id, String status) {}
    private record QueueRow(long userId, String status) {}
}
