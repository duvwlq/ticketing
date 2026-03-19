import { useMemo, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { confirmReservation } from "../lib/api";
import { formatPrice } from "../lib/format";
import type { ApiError, ReservationSuccess, Seat } from "../types";

type SuccessState = {
  type: "success";
  seat: Seat;
  reservation: ReservationSuccess;
};

type ErrorState = {
  type: "error";
  seat: Seat | null;
  error: ApiError;
};

type ReservationResultState = SuccessState | ErrorState;

export function ReservationResultPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const initialState = location.state as ReservationResultState | null;
  const [state, setState] = useState<ReservationResultState | null>(initialState);
  const [confirming, setConfirming] = useState(false);
  const [confirmError, setConfirmError] = useState<ApiError | null>(null);

  const isConfirmable = useMemo(() => {
    return state?.type === "success" && state.reservation.status === "PENDING";
  }, [state]);

  async function handleConfirm() {
    if (state?.type !== "success" || state.reservation.status !== "PENDING") {
      return;
    }

    setConfirming(true);
    setConfirmError(null);

    try {
      const confirmed = await confirmReservation(state.reservation.reservationId);
      setState({
        ...state,
        seat: {
          ...state.seat,
          status: "SOLD"
        },
        reservation: confirmed
      });
    } catch (error) {
      setConfirmError(error as ApiError);
    } finally {
      setConfirming(false);
    }
  }

  if (!state) {
    return (
      <section className="panel">
        <h2>Reservation result not found.</h2>
        <p>Go back to the event list and start the flow again.</p>
        <Link className="primary-button" to="/">
          Back to events
        </Link>
      </section>
    );
  }

  const isSuccess = state.type === "success";

  return (
    <section className={`result-card ${isSuccess ? "result-success" : "result-error"}`}>
      <p className="eyebrow">{isSuccess ? "Reservation Created" : "Reservation Failed"}</p>
      <h2>
        {isSuccess
          ? "The reservation request was accepted."
          : "The reservation request could not be completed."}
      </h2>
      <p className="result-copy">
        {isSuccess
          ? "A successful reservation starts in PENDING state. Use confirm to simulate payment success and finish the ticketing flow."
          : "The backend error payload is shown as-is so failure cases are easy to inspect."}
      </p>

      <div className="result-grid">
        <article className="panel">
          <h3>Seat</h3>
          <dl className="meta-list compact">
            <div>
              <dt>Seat</dt>
              <dd>{state.seat?.seatNumber ?? "-"}</dd>
            </div>
            <div>
              <dt>Price</dt>
              <dd>{state.seat ? `${formatPrice(state.seat.price)} KRW` : "-"}</dd>
            </div>
            <div>
              <dt>Status</dt>
              <dd>{state.seat?.status ?? "-"}</dd>
            </div>
          </dl>
        </article>

        <article className="panel">
          <h3>{isSuccess ? "Reservation" : "Error"}</h3>
          <dl className="meta-list compact">
            {isSuccess ? (
              <>
                <div>
                  <dt>Reservation ID</dt>
                  <dd>{state.reservation.reservationId}</dd>
                </div>
                <div>
                  <dt>User ID</dt>
                  <dd>{state.reservation.userId}</dd>
                </div>
                <div>
                  <dt>Status</dt>
                  <dd>{state.reservation.status}</dd>
                </div>
              </>
            ) : (
              <>
                <div>
                  <dt>Code</dt>
                  <dd>{state.error.code}</dd>
                </div>
                <div>
                  <dt>Message</dt>
                  <dd>{state.error.message}</dd>
                </div>
                <div>
                  <dt>HTTP Status</dt>
                  <dd>{state.error.status}</dd>
                </div>
              </>
            )}
          </dl>
        </article>
      </div>

      {confirmError ? (
        <div className="panel panel-error">
          Confirm failed: {confirmError.code} - {confirmError.message}
        </div>
      ) : null}

      <div className="result-actions">
        {isConfirmable ? (
          <button className="primary-button" disabled={confirming} onClick={handleConfirm} type="button">
            {confirming ? "Confirming..." : "Confirm Reservation"}
          </button>
        ) : null}
        {isSuccess ? (
          <Link className="secondary-button" to={`/reservations/${state.reservation.reservationId}`}>
            View reservation detail
          </Link>
        ) : null}
        <Link className="primary-button" to="/">
          View events
        </Link>
        <button className="secondary-button" onClick={() => navigate(-1)} type="button">
          Go back
        </button>
      </div>
    </section>
  );
}
