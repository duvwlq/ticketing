import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { fetchEvents } from "../lib/api";
import { formatDateTime } from "../lib/format";
import type { ApiError, EventItem } from "../types";

export function EventsPage() {
  const [events, setEvents] = useState<EventItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchEvents()
      .then(setEvents)
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, []);

  return (
    <section className="stack">
      <section className="hero-card hero-grid">
        <div>
          <p className="eyebrow">StageFlow Flow</p>
          <h2>대기열을 통과한 사용자만 좌석 예약까지 진입할 수 있습니다.</h2>
        </div>
        <div className="hero-points">
          <span>1. 이벤트 선택</span>
          <span>2. 대기열 진입</span>
          <span>3. 입장 허용</span>
          <span>4. 좌석 예약</span>
        </div>
      </section>

      {loading ? <div className="panel">이벤트를 불러오는 중입니다...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}

      <section className="event-grid">
        {events.map((event) => {
          const primarySchedule = event.schedules[0];

          return (
            <article className="event-card" key={event.id}>
              <div className="event-card-header">
                <span className="status-dot" />
                <span>{primarySchedule ? "대기열 오픈" : "일정 준비 중"}</span>
              </div>

              <div className="event-card-body">
                <h3>{event.title}</h3>
                <p>{event.description}</p>
              </div>

              <dl className="meta-list">
                <div>
                  <dt>공연장</dt>
                  <dd>{event.venue}</dd>
                </div>
                <div>
                  <dt>가장 빠른 일정</dt>
                  <dd>{primarySchedule ? formatDateTime(primarySchedule.showTime) : "등록된 일정 없음"}</dd>
                </div>
                <div>
                  <dt>스케줄 수</dt>
                  <dd>{event.schedules.length}개</dd>
                </div>
              </dl>

              <Link className="primary-button" to={`/events/${event.id}`}>
                대기열 흐름 보기
              </Link>
            </article>
          );
        })}
      </section>
    </section>
  );
}
