import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { allowNextUsers, fetchEventDetail, fetchQueueEntry, fetchQueuePosition, joinQueue } from "../lib/api";
import { formatDateTime } from "../lib/format";
import type { ApiError, EventDetail, QueueEntry, QueueJoin, QueuePosition } from "../types";
import { DEMO_USER_ID } from "../types";

export function QueuePage() {
  const navigate = useNavigate();
  const { eventId } = useParams();
  const [searchParams] = useSearchParams();
  const scheduleId = searchParams.get("scheduleId") ?? "";
  const [event, setEvent] = useState<EventDetail | null>(null);
  const [queueJoin, setQueueJoin] = useState<QueueJoin | null>(null);
  const [queuePosition, setQueuePosition] = useState<QueuePosition | null>(null);
  const [entryStatus, setEntryStatus] = useState<QueueEntry | null>(null);
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!eventId) {
      setError("이벤트 ID가 없습니다.");
      setLoading(false);
      return;
    }

    fetchEventDetail(eventId)
      .then(setEvent)
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, [eventId]);

  const selectedSchedule = useMemo(
    () => event?.schedules.find((schedule) => String(schedule.id) === scheduleId) ?? event?.schedules[0] ?? null,
    [event, scheduleId]
  );

  async function handleJoinQueue() {
    if (!eventId) {
      return;
    }

    setActionLoading(true);
    setError(null);
    try {
      const joinResult = await joinQueue(eventId, DEMO_USER_ID);
      const positionResult = await fetchQueuePosition(eventId, joinResult.queueToken);
      setQueueJoin(joinResult);
      setQueuePosition(positionResult);
      setEntryStatus(null);
    } catch (apiError) {
      setError((apiError as ApiError).message);
    } finally {
      setActionLoading(false);
    }
  }

  async function handleRefreshPosition() {
    if (!eventId || !queueJoin) {
      return;
    }

    setActionLoading(true);
    try {
      setQueuePosition(await fetchQueuePosition(eventId, queueJoin.queueToken));
    } catch (apiError) {
      setError((apiError as ApiError).message);
    } finally {
      setActionLoading(false);
    }
  }

  async function handleAllowEntry() {
    if (!eventId) {
      return;
    }

    setActionLoading(true);
    try {
      const allowed = await allowNextUsers(eventId, 1);
      const matched = allowed.find((item) => item.queueToken === queueJoin?.queueToken) ?? null;
      setEntryStatus(matched);
    } catch (apiError) {
      setError((apiError as ApiError).message);
    } finally {
      setActionLoading(false);
    }
  }

  async function handleCheckEntry() {
    if (!eventId || !queueJoin) {
      return;
    }

    setActionLoading(true);
    try {
      setEntryStatus(await fetchQueueEntry(eventId, queueJoin.queueToken));
    } catch (apiError) {
      setError((apiError as ApiError).message);
    } finally {
      setActionLoading(false);
    }
  }

  function handleMoveToSeats() {
    if (!eventId || !selectedSchedule || !queueJoin) {
      return;
    }

    navigate(
      `/events/${eventId}/schedules/${selectedSchedule.id}/seats?queueToken=${encodeURIComponent(queueJoin.queueToken)}&userId=${DEMO_USER_ID}`
    );
  }

  return (
    <section className="stack">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Queue Gate</p>
          <h2>대기열 진입과 입장 허용을 먼저 확인합니다.</h2>
        </div>
        <Link className="text-link" to={eventId ? `/events/${eventId}` : "/"}>
          이벤트 상세로
        </Link>
      </div>

      {loading ? <div className="panel">대기열 정보를 준비하는 중입니다...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}

      <section className="queue-layout">
        <article className="panel queue-panel">
          <h3>예매 컨텍스트</h3>
          <dl className="meta-list compact">
            <div>
              <dt>이벤트</dt>
              <dd>{event?.title ?? "-"}</dd>
            </div>
            <div>
              <dt>사용자</dt>
              <dd>Demo User #{DEMO_USER_ID}</dd>
            </div>
            <div>
              <dt>선택 일정</dt>
              <dd>{selectedSchedule ? formatDateTime(selectedSchedule.showTime) : "없음"}</dd>
            </div>
          </dl>

          <div className="button-row">
            <button className="primary-button" disabled={actionLoading} onClick={handleJoinQueue} type="button">
              {queueJoin ? "다시 대기열 진입" : "대기열 진입"}
            </button>
            <button className="secondary-button" disabled={!queueJoin || actionLoading} onClick={handleRefreshPosition} type="button">
              순번 새로고침
            </button>
          </div>
        </article>

        <article className="panel queue-panel">
          <h3>Queue Status</h3>
          <dl className="meta-list compact">
            <div>
              <dt>큐 토큰</dt>
              <dd className="token-text">{queueJoin?.queueToken ?? "미발급"}</dd>
            </div>
            <div>
              <dt>현재 순번</dt>
              <dd>{queuePosition?.position ?? "-"}</dd>
            </div>
            <div>
              <dt>예상 대기</dt>
              <dd>{queuePosition ? `${queuePosition.estimatedWaitSeconds}초` : "-"}</dd>
            </div>
            <div>
              <dt>입장 가능</dt>
              <dd>{entryStatus?.enterAllowed ? "가능" : "대기 중"}</dd>
            </div>
          </dl>

          <div className="button-row">
            <button className="secondary-button" disabled={!queueJoin || actionLoading} onClick={handleAllowEntry} type="button">
              다음 1명 입장 허용
            </button>
            <button className="secondary-button" disabled={!queueJoin || actionLoading} onClick={handleCheckEntry} type="button">
              입장 상태 확인
            </button>
          </div>

          {entryStatus?.enterAllowed ? (
            <button className="primary-button" onClick={handleMoveToSeats} type="button">
              좌석 선택으로 이동
            </button>
          ) : null}
        </article>
      </section>
    </section>
  );
}
