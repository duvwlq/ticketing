import { Link, useLocation, useNavigate } from "react-router-dom";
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
  const state = location.state as ReservationResultState | null;

  if (!state) {
    return (
      <section className="panel">
        <h2>예약 결과 정보가 없습니다.</h2>
        <p>이벤트 목록으로 돌아가 다시 진행해 주세요.</p>
        <Link className="primary-button" to="/">
          이벤트 목록으로
        </Link>
      </section>
    );
  }

  const isSuccess = state.type === "success";

  return (
    <section className={`result-card ${isSuccess ? "result-success" : "result-error"}`}>
      <p className="eyebrow">{isSuccess ? "예약 완료" : "예약 실패"}</p>
      <h2>{isSuccess ? "예약 요청이 정상적으로 접수되었습니다." : "해당 좌석의 예약 요청이 실패했습니다."}</h2>
      <p className="result-copy">
        {isSuccess
          ? "대기열 토큰 검증을 통과한 뒤 생성된 예약 응답을 그대로 표시합니다."
          : "에러 응답 구조를 그대로 노출해 실패 케이스와 방어 로직을 함께 설명할 수 있습니다."}
      </p>

      <div className="result-grid">
        <article className="panel">
          <h3>좌석 정보</h3>
          <dl className="meta-list compact">
            <div>
              <dt>좌석</dt>
              <dd>{state.seat?.seatNumber ?? "-"}</dd>
            </div>
            <div>
              <dt>가격</dt>
              <dd>{state.seat ? `${formatPrice(state.seat.price)}원` : "-"}</dd>
            </div>
            <div>
              <dt>상태</dt>
              <dd>{state.seat?.status ?? "-"}</dd>
            </div>
          </dl>
        </article>

        <article className="panel">
          <h3>{isSuccess ? "예약 응답" : "에러 응답"}</h3>
          <dl className="meta-list compact">
            {isSuccess ? (
              <>
                <div>
                  <dt>예약 ID</dt>
                  <dd>{state.reservation.reservationId}</dd>
                </div>
                <div>
                  <dt>사용자 ID</dt>
                  <dd>{state.reservation.userId}</dd>
                </div>
                <div>
                  <dt>상태</dt>
                  <dd>{state.reservation.status}</dd>
                </div>
              </>
            ) : (
              <>
                <div>
                  <dt>코드</dt>
                  <dd>{state.error.code}</dd>
                </div>
                <div>
                  <dt>메시지</dt>
                  <dd>{state.error.message}</dd>
                </div>
                <div>
                  <dt>HTTP 상태</dt>
                  <dd>{state.error.status}</dd>
                </div>
              </>
            )}
          </dl>
        </article>
      </div>

      <div className="result-actions">
        <Link className="primary-button" to="/">
          다른 이벤트 보기
        </Link>
        <button className="secondary-button" onClick={() => navigate(-1)} type="button">
          이전 화면으로
        </button>
      </div>
    </section>
  );
}
