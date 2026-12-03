package com.stageflow.ticketing.feature.payment;

import com.stageflow.ticketing.feature.payment.PaymentModels.AttemptStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.CapturedPayment;
import com.stageflow.ticketing.feature.payment.PaymentModels.IdempotencyRecord;
import com.stageflow.ticketing.feature.payment.PaymentModels.OrderStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentAttempt;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentOrder;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentRefund;
import com.stageflow.ticketing.feature.payment.PaymentModels.PaymentStatus;
import com.stageflow.ticketing.feature.payment.PaymentModels.RefundStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

final class JdbcPaymentRows {

    private JdbcPaymentRows() {
    }

    static PaymentOrder mapOrder(ResultSet resultSet, int row) throws SQLException {
        return new PaymentOrder(
                resultSet.getLong("id"),
                resultSet.getLong("reservation_id"),
                resultSet.getLong("user_id"),
                resultSet.getLong("seat_id"),
                resultSet.getLong("amount"),
                resultSet.getString("currency"),
                OrderStatus.valueOf(resultSet.getString("status")),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }

    static PaymentAttempt mapAttempt(ResultSet resultSet, int row) throws SQLException {
        return new PaymentAttempt(
                resultSet.getLong("id"),
                resultSet.getLong("order_id"),
                resultSet.getInt("attempt_number"),
                resultSet.getString("provider_request_id"),
                AttemptStatus.valueOf(resultSet.getString("status")),
                resultSet.getString("provider_payment_id"),
                resultSet.getInt("reconciliation_attempts"),
                instant(resultSet, "next_reconcile_at"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }

    static CapturedPayment mapPayment(ResultSet resultSet, int row) throws SQLException {
        return new CapturedPayment(
                resultSet.getLong("id"),
                resultSet.getLong("order_id"),
                resultSet.getString("provider_payment_id"),
                resultSet.getLong("amount"),
                resultSet.getString("currency"),
                PaymentStatus.valueOf(resultSet.getString("status")),
                resultSet.getLong("refunded_amount"),
                resultSet.getTimestamp("captured_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }

    static PaymentRefund mapRefund(ResultSet resultSet, int row) throws SQLException {
        return new PaymentRefund(
                resultSet.getLong("id"),
                resultSet.getLong("payment_id"),
                resultSet.getString("provider_refund_request_id"),
                resultSet.getString("provider_refund_id"),
                resultSet.getLong("amount"),
                RefundStatus.valueOf(resultSet.getString("status")),
                resultSet.getInt("reconciliation_attempts"),
                instant(resultSet, "next_reconcile_at"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }

    static IdempotencyRecord mapIdempotency(ResultSet resultSet, int row)
            throws SQLException {
        return new IdempotencyRecord(
                resultSet.getString("key_hash"),
                resultSet.getString("request_hash"),
                resultSet.getString("operation"),
                resultSet.getLong("resource_id"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("expires_at").toInstant()
        );
    }

    static Instant instant(ResultSet resultSet, String column) throws SQLException {
        Timestamp value = resultSet.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
