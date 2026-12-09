"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { ErrorPanel, LoadingPanel } from "@/components/shared/feedback";
import { StatusBadge } from "@/components/shared/status-badge";
import { ticketingApi } from "@/lib/api/client";
import type {
  Payment,
  QueueEntry,
  Reservation,
  ReservationStatus,
} from "@/lib/api/types";
import { formatDateTime, formatRemainingTime } from "@/lib/format";
import { useDemoSession } from "@/lib/session/demo-session";

const STATUS_COPY: Record<ReservationStatus, {
  title: string;
  description: string;
  seatLabel: string;
}> = {
  PENDING: {
    title: "좌석을 확보했습니다",
    description: "보류 시간이 끝나기 전에 결제를 완료하거나 예약을 취소할 수 있습니다.",
    seatLabel: "LOCKED",
  },
  CONFIRMED: {
    title: "예약 확정 완료",
    description: "결제 승인과 함께 예약 및 좌석 상태가 확정되었습니다.",
    seatLabel: "SOLD",
  },
  CANCELLED: {
    title: "예약 취소 완료",
    description: "결제 취소를 확인하고 좌석 재고를 복구했습니다.",
    seatLabel: "RELEASED",
  },
  EXPIRED: {
    title: "예약 보류 만료",
    description: "결제되지 않은 예약이 만료되어 좌석 재고를 복구했습니다.",
    seatLabel: "RELEASED",
  },
};

const PROCESSING_PAYMENT_STATUSES = new Set([
  "PROCESSING",
  "CANCEL_PENDING",
  "COMPENSATION_REQUIRED",
]);

export function ReservationReceipt() {
  const params = useParams<{ reservationId: string }>();
  const reservationId = Number(params.reservationId);
  const { session, credentials, hydrated, updateSession } = useDemoSession();
  const [reservation, setReservation] = useState<Reservation | null>(null);
  const [payment, setPayment] = useState<Payment | null>(null);
  const [queueEntry, setQueueEntry] = useState<QueueEntry | null>(null);
  const [loadError, setLoadError] = useState<unknown>(null);
  const [actionError, setActionError] = useState<unknown>(null);
  const [revision, setRevision] = useState(0);
  const [transitioning, setTransitioning] = useState<"pay" | "cancel" | "refund" | null>(null);
  const [now, setNow] = useState(() => Date.now());
  const paymentKey = useRef<string | null>(null);
  const retryKey = useRef<string | null>(null);
  const refundKey = useRef<string | null>(null);

  useEffect(() => {
    if (!hydrated || !Number.isInteger(reservationId) || reservationId <= 0) return;
    const controller = new AbortController();
    let active = true;
    const queueRequest = session.queueToken
      ? ticketingApi.getQueueEntry(session.queueToken, credentials.user, controller.signal)
      : Promise.resolve(null);
    const paymentRequest = session.paymentOrderId
      ? ticketingApi.getPayment(session.paymentOrderId, credentials.user, controller.signal)
      : Promise.resolve(null);

    Promise.all([
      ticketingApi.getReservation(reservationId, credentials.user, controller.signal),
      queueRequest,
      paymentRequest,
    ])
      .then(([nextReservation, nextQueueEntry, nextPayment]) => {
        if (!active) return;
        setReservation(nextReservation);
        setQueueEntry(nextQueueEntry);
        setPayment(nextPayment?.reservationId === reservationId ? nextPayment : null);
        setLoadError(null);
      })
      .catch((cause: unknown) => {
        if (active && !controller.signal.aborted) setLoadError(cause);
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [
    credentials.user,
    hydrated,
    reservationId,
    revision,
    session.paymentOrderId,
    session.queueToken,
  ]);

  useEffect(() => {
    const shouldPoll = reservation?.status === "PENDING"
      || (payment !== null && PROCESSING_PAYMENT_STATUSES.has(payment.status));
    if (!shouldPoll) return;
    const timer = window.setInterval(() => {
      setNow(Date.now());
      setRevision((value) => value + 1);
    }, 1000);
    return () => window.clearInterval(timer);
  }, [payment, reservation?.status]);

  async function pay() {
    if (!reservation || reservation.status !== "PENDING" || transitioning) return;
    paymentKey.current ??= `payment-init-${window.crypto.randomUUID()}`;
    setTransitioning("pay");
    setActionError(null);
    try {
      const nextPayment = payment?.status === "PAYMENT_FAILED"
        ? await ticketingApi.retryPayment(
            payment.orderId,
            retryKey.current ??= `payment-retry-${window.crypto.randomUUID()}`,
            credentials.user,
          )
        : await ticketingApi.initiatePayment(
            reservation.reservationId,
            paymentKey.current,
            credentials.user,
          );
      setPayment(nextPayment);
      updateSession({ paymentOrderId: nextPayment.orderId });
      setRevision((value) => value + 1);
    } catch (cause) {
      setActionError(cause);
      setRevision((value) => value + 1);
    } finally {
      setTransitioning(null);
    }
  }

  async function cancelUnpaidReservation() {
    if (!reservation || reservation.status !== "PENDING" || transitioning) return;
    setTransitioning("cancel");
    setActionError(null);
    try {
      await ticketingApi.cancelReservation(reservation.reservationId, credentials.user);
      setRevision((value) => value + 1);
    } catch (cause) {
      setActionError(cause);
      setRevision((value) => value + 1);
    } finally {
      setTransitioning(null);
    }
  }

  async function refundPayment() {
    if (!payment || payment.status !== "PAID" || transitioning) return;
    refundKey.current ??= `payment-refund-${window.crypto.randomUUID()}`;
    setTransitioning("refund");
    setActionError(null);
    try {
      const nextPayment = await ticketingApi.cancelPayment(
        payment.orderId,
        refundKey.current,
        credentials.user,
      );
      setPayment(nextPayment);
      setRevision((value) => value + 1);
    } catch (cause) {
      setActionError(cause);
      setRevision((value) => value + 1);
    } finally {
      setTransitioning(null);
    }
  }

  if (!hydrated) {
    return <main className="content-page"><LoadingPanel label="예약 상태를 확인하는 중입니다." /></main>;
  }
  if (!Number.isInteger(reservationId) || reservationId <= 0) {
    return <main className="content-page"><ErrorPanel error={new Error("유효하지 않은 예약 ID입니다.")} /></main>;
  }
  if (!reservation && !loadError) {
    return <main className="content-page"><LoadingPanel label="예약 상태를 확인하는 중입니다." /></main>;
  }
  if (!reservation && loadError) {
    return (
      <main className="content-page">
        <ErrorPanel error={loadError} onRetry={() => setRevision((value) => value + 1)} />
      </main>
    );
  }
  if (!reservation) return null;

  const copy = STATUS_COPY[reservation.status];
  const pending = reservation.status === "PENDING";
  const paymentInFlight = payment !== null && PROCESSING_PAYMENT_STATUSES.has(payment.status);
  const canStartPayment = pending && (!payment || payment.status === "PAYMENT_FAILED");
  const canCancelUnpaid = pending && (!payment || payment.status === "PAYMENT_FAILED");
  const canRefund = reservation.status === "CONFIRMED" && payment?.status === "PAID";

  return (
    <main className={`content-page reservation-page reservation-${reservation.status.toLowerCase()}`}>
      <header className="reservation-heading">
        <div>
          <p className="eyebrow">RESERVATION / {reservation.reservationId}</p>
          <h1>{copy.title}</h1>
          <p>{copy.description}</p>
        </div>
        <StatusBadge status={reservation.status} />
      </header>

      {pending ? (
        <section className="hold-clock" aria-live="polite">
          <div>
            <span>HOLD REMAINING</span>
            <time dateTime={reservation.expiresAt}>
              {formatRemainingTime(reservation.expiresAt, now)}
            </time>
          </div>
          <p>서버의 예약 및 결제 상태를 1초마다 다시 조회합니다. 처리 중인 결제가 있으면 만료 작업이 좌석을 해제하지 않습니다.</p>
        </section>
      ) : (
        <section className="transition-outcome" aria-live="polite">
          <span>FINAL TRANSITION</span>
          <strong>{reservation.status}</strong>
          <p>SEAT {reservation.seatId} · {reservation.seatStatus}</p>
        </section>
      )}

      <section className="transaction-proof" aria-label="예약 및 결제 트랜잭션 결과">
        <article>
          <span>RESERVATION</span>
          <strong>#{reservation.reservationId}</strong>
          <StatusBadge status={reservation.status} />
        </article>
        <div className="proof-connector">+</div>
        <article>
          <span>SEAT / {reservation.seatId}</span>
          <strong>{copy.seatLabel}</strong>
          <StatusBadge status={reservation.seatStatus} />
        </article>
        <div className="proof-connector">+</div>
        <article>
          <span>PAYMENT</span>
          <strong>{payment ? `${payment.amount.toLocaleString("ko-KR")} ${payment.currency}` : "NOT STARTED"}</strong>
          {payment ? <StatusBadge status={payment.status} /> : <code>UNPAID</code>}
        </article>
      </section>

      {payment ? (
        <section className="reservation-meta" aria-label="결제 상태 증거">
          <dl>
            <div><dt>ORDER</dt><dd>#{payment.orderId}</dd></div>
            <div><dt>ORDER STATUS</dt><dd>{payment.status}</dd></div>
            <div><dt>ATTEMPT</dt><dd>{payment.attemptStatus}</dd></div>
            <div><dt>PAYMENT</dt><dd>{payment.paymentStatus ?? "NOT CAPTURED"}</dd></div>
            <div><dt>REFUNDED</dt><dd>{payment.refundedAmount.toLocaleString("ko-KR")} {payment.currency}</dd></div>
            <div><dt>UPDATED</dt><dd>{formatDateTime(payment.updatedAt)}</dd></div>
          </dl>
        </section>
      ) : null}

      <section className="reservation-meta">
        <dl>
          <div><dt>USER</dt><dd>#{reservation.userId}</dd></div>
          <div><dt>SEAT ID</dt><dd>#{reservation.seatId}</dd></div>
          <div><dt>RESERVED AT</dt><dd>{formatDateTime(reservation.reservedAt)}</dd></div>
          <div><dt>HOLD EXPIRES</dt><dd>{formatDateTime(reservation.expiresAt)}</dd></div>
          <div><dt>QUEUE TOKEN</dt><dd>{queueEntry?.status ?? "SESSION UNKNOWN"}</dd></div>
        </dl>
        <div className="reservation-actions">
          {canStartPayment ? (
            <button
              className="primary-button action-confirm"
              type="button"
              disabled={transitioning !== null}
              onClick={pay}
            >
              {transitioning === "pay"
                ? "결제 처리 중"
                : payment?.status === "PAYMENT_FAILED"
                  ? "결제 재시도"
                  : "결제 및 예약 확정"}
            </button>
          ) : null}
          {canCancelUnpaid ? (
            <button
              className="secondary-button"
              type="button"
              disabled={transitioning !== null}
              onClick={cancelUnpaidReservation}
            >
              {transitioning === "cancel" ? "취소 처리 중" : "미결제 예약 취소"}
            </button>
          ) : null}
          {canRefund ? (
            <button
              className="secondary-button"
              type="button"
              disabled={transitioning !== null}
              onClick={refundPayment}
            >
              {transitioning === "refund" ? "환불 처리 중" : "결제 취소 및 전액 환불"}
            </button>
          ) : null}
          {paymentInFlight ? <p role="status">결제 제공자 응답을 확인 중입니다. 중복 결제나 직접 예약 취소는 차단됩니다.</p> : null}
          <button className="secondary-button" type="button" onClick={() => setRevision((value) => value + 1)}>
            상태 새로고침
          </button>
          {session.scheduleId ? (
            <Link className="secondary-link" href={`/schedules/${session.scheduleId}/seats`}>
              좌석 재고 보기
            </Link>
          ) : null}
          {pending ? <Link className="secondary-link" href="/demo/control">만료 작업 제어</Link> : null}
        </div>
      </section>

      {actionError ? <div className="inline-feedback"><ErrorPanel error={actionError} /></div> : null}
      {loadError ? (
        <div className="inline-feedback">
          <ErrorPanel error={loadError} onRetry={() => setRevision((value) => value + 1)} />
        </div>
      ) : null}
    </main>
  );
}
