import { useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { fetchUserReservations } from "../lib/api";
import { formatDateTime } from "../lib/format";
import type { ApiError, ReservationSummary } from "../types";

const reservationLabel: Record<ReservationSummary["reservationStatus"], string> = {
  PENDING: "Pending",
  CONFIRMED: "Confirmed",
  CANCELLED: "Cancelled"
};

const seatLabel: Record<ReservationSummary["seatStatus"], string> = {
  AVAILABLE: "Available",
  RESERVED: "Reserved",
  SOLD: "Sold"
};

export function UserReservationsPage() {
  const { userId } = useParams();
  const [reservations, setReservations] = useState<ReservationSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const numericUserId = Number(userId);
    if (!numericUserId) {
      setError("User ID is invalid.");
      setLoading(false);
      return;
    }

    fetchUserReservations(numericUserId)
      .then(setReservations)
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, [userId]);

  const hasConfirmedReservation = useMemo(() => {
    return reservations.some((reservation) => reservation.reservationStatus === "CONFIRMED");
  }, [reservations]);

  return (
    <section className="stack">
      <div className="page-heading">
        <div>
          <p className="eyebrow">My Reservations</p>
          <h2>Review reservation state and seat state together.</h2>
        </div>
        <Link className="text-link" to="/">
          Back to events
        </Link>
      </div>

      {loading ? <div className="panel">Loading reservations...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}
      {!loading && !error ? (
        <div className="panel">
          {hasConfirmedReservation
            ? "Confirmed reservations are already tied to SOLD seats in this view."
            : "Reservations are listed in reverse chronological order so pending items stay visible."}
        </div>
      ) : null}

      <section className="info-grid">
        {reservations.map((reservation) => (
          <article className="panel" key={reservation.reservationId}>
            <h3>{reservation.seatNumber}</h3>
            <dl className="meta-list compact">
              <div>
                <dt>Reservation ID</dt>
                <dd>{reservation.reservationId}</dd>
              </div>
              <div>
                <dt>Show Time</dt>
                <dd>{formatDateTime(reservation.showTime)}</dd>
              </div>
              <div>
                <dt>Reservation Status</dt>
                <dd>{reservationLabel[reservation.reservationStatus]}</dd>
              </div>
              <div>
                <dt>Seat Status</dt>
                <dd>{seatLabel[reservation.seatStatus]}</dd>
              </div>
            </dl>
            <div className="result-actions">
              <Link className="secondary-button" to={`/reservations/${reservation.reservationId}`}>
                View detail
              </Link>
            </div>
          </article>
        ))}

        {!loading && !error && reservations.length === 0 ? (
          <div className="panel">No reservations yet.</div>
        ) : null}
      </section>
    </section>
  );
}
