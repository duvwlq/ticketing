import { useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { fetchReservationDetail } from "../lib/api";
import { formatDateTime } from "../lib/format";
import type { ApiError, ReservationDetail } from "../types";

const reservationLabel: Record<ReservationDetail["reservationStatus"], string> = {
  PENDING: "Pending",
  CONFIRMED: "Confirmed",
  CANCELLED: "Cancelled"
};

const seatLabel: Record<ReservationDetail["seatStatus"], string> = {
  AVAILABLE: "Available",
  RESERVED: "Reserved",
  SOLD: "Sold"
};

export function ReservationDetailPage() {
  const { reservationId } = useParams();
  const [detail, setDetail] = useState<ReservationDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!reservationId) {
      setError("Reservation ID is missing.");
      setLoading(false);
      return;
    }

    fetchReservationDetail(reservationId)
      .then(setDetail)
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, [reservationId]);

  const headline = useMemo(() => {
    if (!detail) {
      return "Reservation Detail";
    }

    return `${reservationLabel[detail.reservationStatus]} reservation for ${detail.seatNumber}`;
  }, [detail]);

  return (
    <section className="stack">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Reservation Detail</p>
          <h2>{headline}</h2>
        </div>
        <Link className="text-link" to={detail ? `/users/${detail.userId}/reservations` : "/"}>
          {detail ? "Back to my reservations" : "Back to events"}
        </Link>
      </div>

      {loading ? <div className="panel">Loading reservation detail...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}

      {detail ? (
        <>
          <section className="info-grid">
            <article className="panel">
              <h3>Reservation</h3>
              <dl className="meta-list compact">
                <div>
                  <dt>Reservation ID</dt>
                  <dd>{detail.reservationId}</dd>
                </div>
                <div>
                  <dt>User</dt>
                  <dd>{detail.userName} #{detail.userId}</dd>
                </div>
                <div>
                  <dt>Reserved At</dt>
                  <dd>{formatDateTime(detail.reservedAt)}</dd>
                </div>
                <div>
                  <dt>Reservation Status</dt>
                  <dd>{reservationLabel[detail.reservationStatus]}</dd>
                </div>
              </dl>
            </article>

            <article className="panel">
              <h3>Seat</h3>
              <dl className="meta-list compact">
                <div>
                  <dt>Seat ID</dt>
                  <dd>{detail.seatId}</dd>
                </div>
                <div>
                  <dt>Seat Number</dt>
                  <dd>{detail.seatNumber}</dd>
                </div>
                <div>
                  <dt>Seat Status</dt>
                  <dd>{seatLabel[detail.seatStatus]}</dd>
                </div>
                <div>
                  <dt>Schedule</dt>
                  <dd>{formatDateTime(detail.scheduleStartAt)}</dd>
                </div>
              </dl>
            </article>
          </section>

          <section className="panel">
            <p className="eyebrow">Event</p>
            <h3>{detail.eventTitle}</h3>
            <p>This payload comes directly from `GET /reservations/{'{'}reservationId{'}'}` and shows reservation state together with seat and event context.</p>
            <div className="result-actions">
              <Link className="primary-button" to={`/events/${detail.eventId}`}>
                View event
              </Link>
              <Link className="secondary-button" to={`/users/${detail.userId}/reservations`}>
                Back to list
              </Link>
            </div>
          </section>
        </>
      ) : null}
    </section>
  );
}
