import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { fetchUserReservations } from "../lib/api";
import { formatDateTime } from "../lib/format";
import type { ApiError, ReservationSummary } from "../types";

export function UserReservationsPage() {
  const { userId } = useParams();
  const [reservations, setReservations] = useState<ReservationSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const numericUserId = Number(userId);
    if (!numericUserId) {
      setError("사용자 ID가 올바르지 않습니다.");
      setLoading(false);
      return;
    }

    fetchUserReservations(numericUserId)
      .then(setReservations)
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, [userId]);

  return (
    <section className="stack">
      <div className="page-heading">
        <div>
          <p className="eyebrow">My Reservations</p>
          <h2>사용자별 예약 내역을 그대로 조회합니다.</h2>
        </div>
        <Link className="text-link" to="/">
          이벤트로 이동
        </Link>
      </div>

      {loading ? <div className="panel">예약 목록을 불러오는 중입니다...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}

      <section className="info-grid">
        {reservations.map((reservation) => (
          <article className="panel" key={reservation.reservationId}>
            <h3>{reservation.seatNumber}</h3>
            <dl className="meta-list compact">
              <div>
                <dt>예약 ID</dt>
                <dd>{reservation.reservationId}</dd>
              </div>
              <div>
                <dt>스케줄</dt>
                <dd>{formatDateTime(reservation.showTime)}</dd>
              </div>
              <div>
                <dt>예약 상태</dt>
                <dd>{reservation.reservationStatus}</dd>
              </div>
              <div>
                <dt>좌석 상태</dt>
                <dd>{reservation.seatStatus}</dd>
              </div>
            </dl>
          </article>
        ))}

        {!loading && !error && reservations.length === 0 ? (
          <div className="panel">아직 예약 내역이 없습니다.</div>
        ) : null}
      </section>
    </section>
  );
}
