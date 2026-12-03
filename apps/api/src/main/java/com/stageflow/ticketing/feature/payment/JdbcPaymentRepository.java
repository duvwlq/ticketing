package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.payment.PaymentModels.AttemptStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.CapturedPayment;
import com.stageflow.ticketing.feature.payment.PaymentModels.IdempotencyRecord;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentAttempt;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentOrder;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentRefund;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentSnapshot;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.RefundStatus;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationKind;
import com.stageflow.ticketing.feature.payment.PaymentModels.ReconciliationWork;

@Repository
@Profile("db")
public class JdbcPaymentRepository implements PaymentRepository {

    private final JdbcTemplate jdbc;

    public JdbcPaymentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<IdempotencyRecord> findIdempotency(String keyHash) {
        return jdbc.query("""
                select key_hash, request_hash, operation, resource_id,
                       created_at, expires_at
                from payment_idempotency where key_hash = ?
                """, JdbcPaymentRows::mapIdempotency, keyHash).stream().findFirst();
    }

    @Override
    public Optional<IdempotencyRecord> findIdempotencyForUpdate(String keyHash) {
        return jdbc.query("""
                select key_hash, request_hash, operation, resource_id,
                       created_at, expires_at
                from payment_idempotency where key_hash = ? for update
                """, JdbcPaymentRows::mapIdempotency, keyHash).stream().findFirst();
    }

    @Override
    public Optional<PaymentSnapshot> findByOrderId(long orderId) {
        return findOrder("""
                select id, reservation_id, user_id, seat_id, amount, currency,
                       status, created_at, updated_at
                from payment_orders where id = ?
                """, orderId).map(this::snapshot);
    }

    @Override
    public Optional<PaymentSnapshot> findByReservationId(long reservationId) {
        return findOrder("""
                select id, reservation_id, user_id, seat_id, amount, currency,
                       status, created_at, updated_at
                from payment_orders where reservation_id = ?
                """, reservationId).map(this::snapshot);
    }

    @Override
    public Optional<PaymentSnapshot> findByOrderIdForUpdate(long orderId) {
        return findOrder("""
                select id, reservation_id, user_id, seat_id, amount, currency,
                       status, created_at, updated_at
                from payment_orders where id = ? for update
                """, orderId).map(this::snapshot);
    }

    @Override
    public PaymentSnapshot createOrder(
            PaymentOrder order,
            PaymentAttempt attempt,
            IdempotencyRecord idempotency
    ) {
        try {
            long orderId = insertOrder(order);
            long attemptId = insertAttempt(orderId, attempt);
            jdbc.update("""
                    insert into payment_idempotency (
                        key_hash, request_hash, operation, resource_id,
                        created_at, expires_at
                    ) values (?, ?, ?, ?, ?, ?)
                    """,
                    idempotency.keyHash(),
                    idempotency.requestHash(),
                    idempotency.operation(),
                    orderId,
                    timestamp(idempotency.createdAt()),
                    timestamp(idempotency.expiresAt())
            );
            return findByOrderId(orderId).orElseThrow();
        } catch (DuplicateKeyException duplicate) {
            if (findIdempotency(idempotency.keyHash()).isPresent()) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            throw new ApiException(ErrorCode.PAYMENT_ALREADY_EXISTS);
        }
    }

    @Override
    public PaymentSnapshot createRetryAttempt(
            long orderId,
            PaymentAttempt attempt,
            IdempotencyRecord idempotency,
            Instant updatedAt
    ) {
        try {
            insertAttempt(orderId, attempt);
            jdbc.update("""
                    insert into payment_idempotency (
                        key_hash, request_hash, operation, resource_id,
                        created_at, expires_at
                    ) values (?, ?, ?, ?, ?, ?)
                    """,
                    idempotency.keyHash(),
                    idempotency.requestHash(),
                    idempotency.operation(),
                    orderId,
                    timestamp(idempotency.createdAt()),
                    timestamp(idempotency.expiresAt())
            );
            int changed = jdbc.update("""
                    update payment_orders
                    set status = 'PROCESSING', updated_at = ?
                    where id = ? and status = 'PAYMENT_FAILED'
                    """, timestamp(updatedAt), orderId);
            if (changed != 1) {
                throw new ApiException(ErrorCode.PAYMENT_NOT_PAYABLE);
            }
            return findByOrderId(orderId).orElseThrow();
        } catch (DuplicateKeyException duplicate) {
            if (findIdempotency(idempotency.keyHash()).isPresent()) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            throw duplicate;
        }
    }

    @Override
    public PaymentSnapshot applyChargeResult(
            long orderId,
            long attemptId,
            OrderStatus orderStatus,
            AttemptStatus attemptStatus,
            String providerPaymentId,
            PaymentStatus paymentStatus,
            Instant updatedAt
    ) {
        int changedAttempt = jdbc.update("""
                update payment_attempts
                set status = ?, provider_payment_id = ?,
                    next_reconcile_at = ?, updated_at = ?
                where id = ? and order_id = ?
                """,
                attemptStatus.name(),
                providerPaymentId,
                attemptStatus == AttemptStatus.UNKNOWN
                        ? timestamp(updatedAt.plusSeconds(30))
                        : null,
                timestamp(updatedAt),
                attemptId,
                orderId
        );
        if (changedAttempt != 1) {
            throw new IllegalStateException("Payment attempt disappeared");
        }
        int changedOrder = jdbc.update("""
                update payment_orders set status = ?, updated_at = ? where id = ?
                """, orderStatus.name(), timestamp(updatedAt), orderId);
        if (changedOrder != 1) {
            throw new IllegalStateException("Payment order disappeared");
        }
        if (paymentStatus != null && providerPaymentId != null
                && findPayment(orderId).isEmpty()) {
            PaymentOrder order = findOrder("""
                    select id, reservation_id, user_id, seat_id, amount, currency,
                           status, created_at, updated_at
                    from payment_orders where id = ?
                    """, orderId).orElseThrow();
            jdbc.update("""
                    insert into payments (
                        order_id, provider_payment_id, amount, currency, status,
                        refunded_amount, captured_at, updated_at
                    ) values (?, ?, ?, ?, ?, 0, ?, ?)
                    """,
                    orderId,
                    providerPaymentId,
                    order.amount(),
                    order.currency(),
                    paymentStatus.name(),
                    timestamp(updatedAt),
                    timestamp(updatedAt)
            );
        }
        return findByOrderId(orderId).orElseThrow();
    }

    @Override
    public boolean blocksExpiration(long reservationId) {
        return jdbc.query("""
                select status from payment_orders where reservation_id = ?
                """, (resultSet, row) -> OrderStatus.valueOf(resultSet.getString(1)),
                reservationId).stream()
                .findFirst()
                .map(status -> status != OrderStatus.PAYMENT_FAILED)
                .orElse(false);
    }

    @Override
    public PaymentSnapshot createRefund(
            long orderId,
            String providerRefundRequestId,
            IdempotencyRecord idempotency,
            Instant createdAt
    ) {
        PaymentOrder order = findByOrderIdForUpdate(orderId)
                .map(PaymentSnapshot::order)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        CapturedPayment payment = findPayment(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE));
        try {
            jdbc.update("""
                    insert into payment_refunds (
                        payment_id, provider_refund_request_id, amount, status,
                        reconciliation_attempts, next_reconcile_at,
                        created_at, updated_at
                    ) values (?, ?, ?, 'REQUESTED', 0, ?, ?, ?)
                    """,
                    payment.id(),
                    providerRefundRequestId,
                    payment.amount(),
                    timestamp(createdAt.plusSeconds(30)),
                    timestamp(createdAt),
                    timestamp(createdAt)
            );
            jdbc.update("""
                    update payment_orders
                    set status = 'CANCEL_PENDING', updated_at = ?
                    where id = ? and status in ('PAID', 'COMPENSATION_REQUIRED')
                    """, timestamp(createdAt), orderId);
            jdbc.update("""
                    update payments
                    set status = 'REFUND_PENDING', updated_at = ?
                    where order_id = ? and status = 'CAPTURED'
                    """, timestamp(createdAt), orderId);
            jdbc.update("""
                    insert into payment_idempotency (
                        key_hash, request_hash, operation, resource_id,
                        created_at, expires_at
                    ) values (?, ?, ?, ?, ?, ?)
                    """,
                    idempotency.keyHash(),
                    idempotency.requestHash(),
                    idempotency.operation(),
                    orderId,
                    timestamp(idempotency.createdAt()),
                    timestamp(idempotency.expiresAt())
            );
            return findByOrderId(orderId).orElseThrow();
        } catch (DuplicateKeyException duplicate) {
            if (findIdempotency(idempotency.keyHash()).isPresent()) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            throw new ApiException(ErrorCode.PAYMENT_NOT_CANCELLABLE);
        }
    }

    @Override
    public PaymentSnapshot applyRefundResult(
            long orderId,
            RefundStatus refundStatus,
            String providerRefundId,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            boolean releaseInventory,
            Instant updatedAt
    ) {
        CapturedPayment payment = findPayment(orderId)
                .orElseThrow(() -> new IllegalStateException("Captured payment disappeared"));
        int refundChanged = jdbc.update("""
                update payment_refunds
                set status = ?, provider_refund_id = ?, next_reconcile_at = ?,
                    updated_at = ?
                where payment_id = ?
                """,
                refundStatus.name(),
                providerRefundId,
                refundStatus == RefundStatus.UNKNOWN || refundStatus == RefundStatus.FAILED
                        ? timestamp(updatedAt.plusSeconds(30))
                        : null,
                timestamp(updatedAt),
                payment.id()
        );
        if (refundChanged != 1) {
            throw new IllegalStateException("Refund disappeared");
        }
        jdbc.update("""
                update payments
                set status = ?,
                    refunded_amount = case when ? then amount else refunded_amount end,
                    updated_at = ?
                where id = ?
                """,
                paymentStatus.name(),
                releaseInventory,
                timestamp(updatedAt),
                payment.id()
        );
        jdbc.update("""
                update payment_orders set status = ?, updated_at = ? where id = ?
                """, orderStatus.name(), timestamp(updatedAt), orderId);
        return findByOrderId(orderId).orElseThrow();
    }

    @Override
    public List<ReconciliationWork> listReconciliationWork(Instant now, int limit) {
        return reconciliationRows(now, limit, false);
    }

    @Override
    public List<ReconciliationWork> claimReconciliationWork(
            String leaseToken,
            Instant now,
            Instant leaseUntil,
            int limit
    ) {
        List<ReconciliationWork> candidates = reconciliationRows(now, limit, true);
        List<ReconciliationWork> claimed = new ArrayList<>();
        for (ReconciliationWork work : candidates) {
            if (work.kind() == ReconciliationKind.REFUND) {
                jdbc.update("""
                        update payment_refunds r
                        join payments p on p.id = r.payment_id
                        set r.lease_token = ?, r.lease_until = ?,
                            r.reconciliation_attempts = least(
                                5, r.reconciliation_attempts + 1)
                        where p.order_id = ?
                        """, leaseToken, timestamp(leaseUntil), work.orderId());
            } else {
                jdbc.update("""
                        update payment_attempts
                        set lease_token = ?, lease_until = ?,
                            reconciliation_attempts = least(
                                5, reconciliation_attempts + 1)
                        where order_id = ?
                        """, leaseToken, timestamp(leaseUntil), work.orderId());
            }
            claimed.add(new ReconciliationWork(
                    work.orderId(),
                    work.kind(),
                    Math.min(5, work.attempts() + 1),
                    work.nextAttemptAt()
            ));
        }
        return claimed;
    }

    @Override
    public PaymentSnapshot markManualReview(
            long orderId,
            ReconciliationKind kind,
            Instant updatedAt
    ) {
        jdbc.update("""
                update payment_orders
                set status = 'MANUAL_REVIEW', updated_at = ?
                where id = ?
                """, timestamp(updatedAt), orderId);
        jdbc.update("""
                update payments
                set status = 'MANUAL_REVIEW', updated_at = ?
                where order_id = ?
                """, timestamp(updatedAt), orderId);
        jdbc.update("""
                update payment_attempts
                set lease_token = null, lease_until = null, next_reconcile_at = null,
                    updated_at = ?
                where order_id = ?
                """, timestamp(updatedAt), orderId);
        jdbc.update("""
                update payment_refunds r
                join payments p on p.id = r.payment_id
                set r.status = 'MANUAL_REVIEW', r.lease_token = null,
                    r.lease_until = null, r.next_reconcile_at = null,
                    r.updated_at = ?
                where p.order_id = ?
                """, timestamp(updatedAt), orderId);
        return findByOrderId(orderId).orElseThrow();
    }

    @Override
    public List<PaymentSnapshot> listManualReview(int limit) {
        return jdbc.query("""
                select id, reservation_id, user_id, seat_id, amount, currency,
                       status, created_at, updated_at
                from payment_orders
                where status = 'MANUAL_REVIEW'
                order by id
                limit ?
                """, JdbcPaymentRows::mapOrder, limit).stream().map(this::snapshot).toList();
    }

    @Override
    public PaymentSnapshot requeueManualReview(
            long orderId,
            String actor,
            String reason,
            Instant updatedAt
    ) {
        PaymentSnapshot snapshot = findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (snapshot.order().status() != OrderStatus.MANUAL_REVIEW) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_RECONCILABLE);
        }
        OrderStatus target;
        if (snapshot.refund() != null) {
            target = OrderStatus.CANCEL_PENDING;
            jdbc.update("""
                    update payment_refunds
                    set status = 'UNKNOWN', reconciliation_attempts = 0,
                        next_reconcile_at = ?, lease_token = null,
                        lease_until = null, updated_at = ?
                    where id = ?
                    """,
                    timestamp(updatedAt),
                    timestamp(updatedAt),
                    snapshot.refund().id()
            );
            jdbc.update("""
                    update payments
                    set status = 'REFUND_PENDING', updated_at = ?
                    where id = ?
                    """, timestamp(updatedAt), snapshot.payment().id());
        } else if (snapshot.payment() != null) {
            target = OrderStatus.COMPENSATION_REQUIRED;
            jdbc.update("""
                    update payments
                    set status = 'COMPENSATION_REQUIRED', updated_at = ?
                    where id = ?
                    """, timestamp(updatedAt), snapshot.payment().id());
        } else {
            target = OrderStatus.PROCESSING;
            jdbc.update("""
                    update payment_attempts
                    set status = 'UNKNOWN', provider_payment_id = null
                    where id = ?
                    """, snapshot.attempt().id());
        }
        jdbc.update("""
                update payment_attempts
                set reconciliation_attempts = 0, next_reconcile_at = ?,
                    lease_token = null, lease_until = null, updated_at = ?
                where id = ?
                """,
                timestamp(updatedAt),
                timestamp(updatedAt),
                snapshot.attempt().id()
        );
        jdbc.update("""
                update payment_orders
                set status = ?, updated_at = ?
                where id = ?
                """, target.name(), timestamp(updatedAt), orderId);
        jdbc.update("""
                insert into payment_operator_actions (
                    order_id, actor, action, reason, created_at
                ) values (?, ?, 'REQUEUE_MANUAL_REVIEW', ?, ?)
                """, orderId, actor, reason, timestamp(updatedAt));
        return findByOrderId(orderId).orElseThrow();
    }

    private long insertOrder(PaymentOrder order) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    insert into payment_orders (
                        reservation_id, user_id, seat_id, amount, currency,
                        status, created_at, updated_at
                    ) values (?, ?, ?, ?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, order.reservationId());
            statement.setLong(2, order.userId());
            statement.setLong(3, order.seatId());
            statement.setLong(4, order.amount());
            statement.setString(5, order.currency());
            statement.setString(6, order.status().name());
            statement.setTimestamp(7, timestamp(order.createdAt()));
            statement.setTimestamp(8, timestamp(order.updatedAt()));
            return statement;
        }, keys);
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("MySQL did not return payment order id");
        }
        return key.longValue();
    }

    private long insertAttempt(long orderId, PaymentAttempt attempt) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    insert into payment_attempts (
                        order_id, attempt_number, provider_request_id, status,
                        reconciliation_attempts, next_reconcile_at,
                        created_at, updated_at
                    ) values (?, ?, ?, ?, 0, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, orderId);
            statement.setInt(2, attempt.attemptNumber());
            statement.setString(3, attempt.providerRequestId());
            statement.setString(4, attempt.status().name());
            statement.setTimestamp(5, timestamp(attempt.nextReconcileAt()));
            statement.setTimestamp(6, timestamp(attempt.createdAt()));
            statement.setTimestamp(7, timestamp(attempt.updatedAt()));
            return statement;
        }, keys);
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("MySQL did not return payment attempt id");
        }
        return key.longValue();
    }

    private Optional<PaymentOrder> findOrder(String sql, long value) {
        return jdbc.query(sql, JdbcPaymentRows::mapOrder, value).stream().findFirst();
    }

    private List<ReconciliationWork> reconciliationRows(
            Instant now,
            int limit,
            boolean forUpdate
    ) {
        String suffix = forUpdate ? " for update skip locked" : "";
        return jdbc.query("""
                select o.id as order_id,
                       case
                         when r.id is not null then 'REFUND'
                         when o.status = 'COMPENSATION_REQUIRED' then 'COMPENSATION'
                         else 'CHARGE'
                       end as work_kind,
                       case
                         when r.id is not null then r.reconciliation_attempts
                         else a.reconciliation_attempts
                       end as attempts,
                       case
                         when r.id is not null then r.next_reconcile_at
                         else a.next_reconcile_at
                       end as next_attempt_at
                from payment_orders o
                join payment_attempts a on a.order_id = o.id
                left join payments p on p.order_id = o.id
                left join payment_refunds r on r.payment_id = p.id
                where o.status <> 'MANUAL_REVIEW'
                  and (
                    (
                      r.id is not null
                      and r.status in ('REQUESTED', 'UNKNOWN', 'FAILED')
                      and (r.next_reconcile_at is null or r.next_reconcile_at <= ?)
                      and (r.lease_until is null or r.lease_until <= ?)
                    )
                    or (
                      r.id is null
                      and o.status = 'COMPENSATION_REQUIRED'
                      and (a.lease_until is null or a.lease_until <= ?)
                    )
                    or (
                      r.id is null
                      and a.status in ('REQUESTED', 'UNKNOWN')
                      and (a.next_reconcile_at is null or a.next_reconcile_at <= ?)
                      and (a.lease_until is null or a.lease_until <= ?)
                    )
                  )
                order by o.id
                limit ?
                """ + suffix,
                (rs, row) -> new ReconciliationWork(
                        rs.getLong("order_id"),
                        ReconciliationKind.valueOf(rs.getString("work_kind")),
                        rs.getInt("attempts"),
                        JdbcPaymentRows.instant(rs, "next_attempt_at")
                ),
                timestamp(now),
                timestamp(now),
                timestamp(now),
                timestamp(now),
                timestamp(now),
                limit
        );
    }

    private PaymentSnapshot snapshot(PaymentOrder order) {
        PaymentAttempt attempt = jdbc.query("""
                select id, order_id, attempt_number, provider_request_id, status,
                       provider_payment_id, reconciliation_attempts,
                       next_reconcile_at, created_at, updated_at
                from payment_attempts where order_id = ?
                order by attempt_number desc limit 1
                """, JdbcPaymentRows::mapAttempt, order.id()).stream().findFirst().orElseThrow();
        CapturedPayment payment = findPayment(order.id()).orElse(null);
        PaymentRefund refund = payment == null
                ? null
                : jdbc.query("""
                        select id, payment_id, provider_refund_request_id,
                               provider_refund_id, amount, status,
                               reconciliation_attempts, next_reconcile_at,
                               created_at, updated_at
                        from payment_refunds where payment_id = ?
                        """, JdbcPaymentRows::mapRefund, payment.id()).stream().findFirst().orElse(null);
        return new PaymentSnapshot(order, attempt, payment, refund);
    }

    private Optional<CapturedPayment> findPayment(long orderId) {
        return jdbc.query("""
                select id, order_id, provider_payment_id, amount, currency,
                       status, refunded_amount, captured_at, updated_at
                from payments where order_id = ?
                """, JdbcPaymentRows::mapPayment, orderId).stream().findFirst();
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
