"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { EmptyPanel, ErrorPanel, LoadingPanel } from "@/components/shared/feedback";
import { StatusBadge } from "@/components/shared/status-badge";
import { ApiError, ticketingApi } from "@/lib/api/client";
import type { QueueEntry, Seat } from "@/lib/api/types";
import { formatCurrency } from "@/lib/format";
import { useDemoSession } from "@/lib/session/demo-session";

export function SeatMapView() {
  const params = useParams<{ scheduleId: string }>();
  const router = useRouter();
  const { session, credentials, hydrated, updateSession } = useDemoSession();
  const scheduleId = Number(params.scheduleId);
  const [seats, setSeats] = useState<Seat[] | null>(null);
  const [queueEntry, setQueueEntry] = useState<QueueEntry | null>(null);
  const [selectedSeatId, setSelectedSeatId] = useState<number | null>(null);
  const [loadError, setLoadError] = useState<unknown>(null);
  const [actionError, setActionError] = useState<unknown>(null);
  const [refreshing, setRefreshing] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (!hydrated || !session.queueToken || !Number.isInteger(scheduleId) || scheduleId <= 0) return;
    const controller = new AbortController();
    let active = true;
    setRefreshing(true);
    setLoadError(null);
    Promise.all([
      ticketingApi.listSeats(scheduleId, controller.signal),
      ticketingApi.getQueueEntry(session.queueToken, credentials.user, controller.signal),
    ])
      .then(([nextSeats, nextQueueEntry]) => {
        if (!active) return;
        setSeats(nextSeats);
        setQueueEntry(nextQueueEntry);
        setSelectedSeatId((current) =>
          nextSeats.some((seat) => seat.id === current && seat.status === "AVAILABLE") ? current : null,
        );
      })
      .catch((cause: unknown) => {
        if (active && !controller.signal.aborted) setLoadError(cause);
      })
      .finally(() => {
        if (active) setRefreshing(false);
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [credentials.user, hydrated, revision, scheduleId, session.queueToken]);

  const selectedSeat = seats?.find((seat) => seat.id === selectedSeatId) ?? null;
  const reservable = queueEntry?.status === "ALLOWED" && selectedSeat?.status === "AVAILABLE";

  async function createReservation() {
    if (!selectedSeat || !session.queueToken || !reservable || submitting) return;
    setSubmitting(true);
    setActionError(null);
    try {
      const reservation = await ticketingApi.createReservation(
        session.queueToken,
        selectedSeat.id,
        credentials.user,
      );
      updateSession({
        scheduleId,
        reservationId: reservation.reservationId,
        paymentOrderId: undefined,
      });
      router.push(`/reservations/${reservation.reservationId}`);
    } catch (cause) {
      setActionError(cause);
      if (cause instanceof ApiError && cause.code === "SEAT_NOT_RESERVABLE") {
        setSelectedSeatId(null);
        setRevision((value) => value + 1);
      }
    } finally {
      setSubmitting(false);
    }
  }

  if (!hydrated) {
    return <main className="content-page"><LoadingPanel label="예약 세션을 복구하는 중입니다." /></main>;
  }

  if (!Number.isInteger(scheduleId) || scheduleId <= 0) {
    return <main className="content-page"><ErrorPanel error={new Error("유효하지 않은 스케줄 ID입니다.")} /></main>;
  }

  if (!session.queueToken) {
    return (
      <main className="content-page">
        <EmptyPanel title="좌석 선택 권한이 없습니다" description="대기열 입장 허용 토큰이 필요합니다." />
        <Link className="primary-link page-action" href="/#events">이벤트 선택</Link>
      </main>
    );
  }

  if (!seats && !loadError) {
    return <main className="content-page"><LoadingPanel label="좌석 재고와 대기열 권한을 확인하는 중입니다." /></main>;
  }

  if (!seats && loadError) {
    return (
      <main className="content-page">
        <ErrorPanel error={loadError} onRetry={() => setRevision((value) => value + 1)} />
      </main>
    );
  }

  if (!seats) return null;

  return (
    <main className="content-page seat-page">
      <header className="seat-heading">
        <div>
          <p className="eyebrow">SCHEDULE / {scheduleId}</p>
          <h1>좌석 재고 선택</h1>
          <p>API를 다시 조회할 때마다 HELD와 SOLD 상태가 즉시 반영됩니다.</p>
        </div>
        <div className="seat-heading-meta">
          <StatusBadge status={queueEntry?.status ?? "WAITING"} />
          <button className="secondary-button" type="button" onClick={() => setRevision((value) => value + 1)} disabled={refreshing}>
            {refreshing ? "동기화 중" : "좌석 새로고침"}
          </button>
        </div>
      </header>

      {queueEntry?.status !== "ALLOWED" ? (
        <section className="permission-notice">
          <strong>QUEUE TOKEN / {queueEntry?.status ?? "UNKNOWN"}</strong>
          <p>ALLOWED 상태에서만 좌석 예약을 생성할 수 있습니다.</p>
          <Link href="/queue">대기열 상태 확인 →</Link>
        </section>
      ) : null}

      <div className="seat-workspace">
        <section className="seat-map" aria-label="좌석 배치도">
          <div className="stage-screen"><span>STAGE</span></div>
          <div className="seat-grid">
            {seats.map((seat) => {
              const selected = seat.id === selectedSeatId;
              return (
                <button
                  className={`seat-cell seat-cell-${seat.status.toLowerCase()}${selected ? " seat-cell-selected" : ""}`}
                  type="button"
                  key={seat.id}
                  disabled={seat.status !== "AVAILABLE" || queueEntry?.status !== "ALLOWED"}
                  aria-pressed={selected}
                  aria-label={`${seat.seatNumber} ${seat.grade} ${seat.status}`}
                  onClick={() => setSelectedSeatId(seat.id)}
                >
                  <span>{seat.seatNumber}</span>
                  <small>{seat.grade}</small>
                </button>
              );
            })}
          </div>
          <div className="seat-legend" aria-label="좌석 상태 범례">
            <span><i className="legend-available" />AVAILABLE</span>
            <span><i className="legend-held" />HELD</span>
            <span><i className="legend-sold" />SOLD</span>
          </div>
        </section>

        <aside className="seat-selection" aria-live="polite">
          <p className="control-index">SELECTION</p>
          {selectedSeat ? (
            <>
              <div className="selected-seat-number">{selectedSeat.seatNumber}</div>
              <dl>
                <div><dt>GRADE</dt><dd>{selectedSeat.grade}</dd></div>
                <div><dt>PRICE</dt><dd>{formatCurrency(selectedSeat.price)}</dd></div>
                <div><dt>STATUS</dt><dd><StatusBadge status={selectedSeat.status} /></dd></div>
                <div><dt>USER</dt><dd>#{session.userId}</dd></div>
              </dl>
              <button className="primary-button" type="button" onClick={createReservation} disabled={!reservable || submitting}>
                {submitting ? "좌석 선점 중" : "이 좌석 예약"}
              </button>
            </>
          ) : (
            <div className="selection-empty">
              <strong>—</strong>
              <p>AVAILABLE 좌석을 선택하면 예약 요청 정보가 표시됩니다.</p>
            </div>
          )}
        </aside>
      </div>

      {actionError ? <div className="inline-feedback"><ErrorPanel error={actionError} /></div> : null}
      {loadError ? <div className="inline-feedback"><ErrorPanel error={loadError} onRetry={() => setRevision((value) => value + 1)} /></div> : null}
    </main>
  );
}
