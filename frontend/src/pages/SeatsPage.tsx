import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { createReservation, fetchSeats } from "../lib/api";
import { formatPrice } from "../lib/format";
import type { ApiError, Seat } from "../types";
import { DEMO_USER_ID } from "../types";

const statusLabel: Record<Seat["status"], string> = {
  AVAILABLE: "예약 가능",
  RESERVED: "예약 중",
  SOLD: "판매 완료"
};

export function SeatsPage() {
  const navigate = useNavigate();
  const { eventId, scheduleId } = useParams();
  const [searchParams] = useSearchParams();
  const queueToken = searchParams.get("queueToken") ?? "";
  const userId = Number(searchParams.get("userId") ?? DEMO_USER_ID);
  const [seats, setSeats] = useState<Seat[]>([]);
  const [selectedSeatId, setSelectedSeatId] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!scheduleId) {
      setError("스케줄 ID가 없습니다.");
      setLoading(false);
      return;
    }

    if (!queueToken) {
      setError("대기열 입장 토큰이 없습니다. 먼저 대기열을 통과해 주세요.");
      setLoading(false);
      return;
    }

    fetchSeats(scheduleId)
      .then((data) => {
        setSeats(data);
        const firstAvailableSeat = data.find((seat) => seat.status === "AVAILABLE");
        setSelectedSeatId(firstAvailableSeat?.id ?? null);
      })
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, [queueToken, scheduleId]);

  const selectedSeat = useMemo(
    () => seats.find((seat) => seat.id === selectedSeatId) ?? null,
    [seats, selectedSeatId]
  );

  async function handleReserve() {
    if (!selectedSeat || !queueToken) {
      return;
    }

    setSubmitting(true);
    setError(null);

    try {
      const result = await createReservation(selectedSeat.id, userId, queueToken);
      navigate("/reservation/result", {
        state: {
          type: "success",
          eventId,
          scheduleId,
          seat: selectedSeat,
          reservation: result
        }
      });
    } catch (apiError) {
      navigate("/reservation/result", {
        state: {
          type: "error",
          eventId,
          scheduleId,
          seat: selectedSeat,
          error: apiError as ApiError
        }
      });
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="stack">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Seat Reservation</p>
          <h2>입장 허용된 사용자만 좌석 예약을 진행합니다.</h2>
        </div>
        <Link className="text-link" to={eventId ? `/events/${eventId}/queue?scheduleId=${scheduleId ?? ""}` : "/"}>
          대기열 화면으로
        </Link>
      </div>

      {loading ? <div className="panel">좌석 정보를 불러오는 중입니다...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}

      <section className="seat-layout">
        <div className="seat-map panel">
          <div className="stage-banner">STAGE</div>
          <div className="seat-grid">
            {seats.map((seat) => {
              const disabled = seat.status !== "AVAILABLE";
              const selected = seat.id === selectedSeatId;

              return (
                <button
                  key={seat.id}
                  className={`seat-button seat-${seat.status.toLowerCase()} ${selected ? "is-selected" : ""}`}
                  disabled={disabled}
                  onClick={() => setSelectedSeatId(seat.id)}
                  type="button"
                >
                  <span>{seat.seatNumber}</span>
                  <small>{statusLabel[seat.status]}</small>
                </button>
              );
            })}
          </div>
        </div>

        <aside className="reservation-panel panel">
          <p className="eyebrow">선택 정보</p>
          <h3>{selectedSeat ? selectedSeat.seatNumber : "선택 가능한 좌석 없음"}</h3>
          <p className="selection-copy">
            예약 요청은 `X-Queue-Token` 헤더와 함께 전송되어 대기열 통과 여부를 검증합니다.
          </p>

          <dl className="meta-list compact">
            <div>
              <dt>사용자 ID</dt>
              <dd>{userId}</dd>
            </div>
            <div>
              <dt>큐 토큰</dt>
              <dd className="token-text">{queueToken || "-"}</dd>
            </div>
            <div>
              <dt>좌석 가격</dt>
              <dd>{selectedSeat ? `${formatPrice(selectedSeat.price)}원` : "-"}</dd>
            </div>
          </dl>

          <div className="legend">
            <span className="legend-item">
              <i className="legend-chip chip-available" />
              예약 가능
            </span>
            <span className="legend-item">
              <i className="legend-chip chip-reserved" />
              예약 중
            </span>
            <span className="legend-item">
              <i className="legend-chip chip-sold" />
              판매 완료
            </span>
          </div>

          <button
            className="primary-button"
            disabled={!selectedSeat || submitting || !queueToken}
            onClick={handleReserve}
            type="button"
          >
            {submitting ? "예약 요청 중..." : "이 좌석 예약하기"}
          </button>
        </aside>
      </section>
    </section>
  );
}
