import { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams, useParams } from "react-router-dom";
import { fetchEventDetail } from "../lib/api";
import { formatDateTime } from "../lib/format";
import type { ApiError, EventDetail } from "../types";

export function EventDetailPage() {
  const { eventId } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const [event, setEvent] = useState<EventDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!eventId) {
      setError("이벤트 ID가 없습니다.");
      setLoading(false);
      return;
    }

    fetchEventDetail(eventId)
      .then((data) => {
        setEvent(data);
        if (!searchParams.get("scheduleId") && data.schedules[0]) {
          setSearchParams({ scheduleId: String(data.schedules[0].id) }, { replace: true });
        }
      })
      .catch((apiError: ApiError) => setError(apiError.message))
      .finally(() => setLoading(false));
  }, [eventId, searchParams, setSearchParams]);

  const selectedScheduleId = searchParams.get("scheduleId");
  const selectedSchedule = useMemo(
    () => event?.schedules.find((schedule) => String(schedule.id) === selectedScheduleId) ?? event?.schedules[0] ?? null,
    [event, selectedScheduleId]
  );

  return (
    <section className="stack">
      {loading ? <div className="panel">이벤트 상세를 불러오는 중입니다...</div> : null}
      {error ? <div className="panel panel-error">{error}</div> : null}

      {event ? (
        <>
          <section className="hero-card detail-hero">
            <div>
              <p className="eyebrow">Event Detail</p>
              <h2>{event.title}</h2>
            </div>
            <p className="hero-copy">{event.description}</p>
          </section>

          <section className="detail-grid">
            <article className="panel">
              <h3>공연 정보</h3>
              <dl className="meta-list compact">
                <div>
                  <dt>공연장</dt>
                  <dd>{event.venue}</dd>
                </div>
                <div>
                  <dt>이벤트 ID</dt>
                  <dd>{event.id}</dd>
                </div>
                <div>
                  <dt>선택 일정</dt>
                  <dd>{selectedSchedule ? formatDateTime(selectedSchedule.showTime) : "없음"}</dd>
                </div>
              </dl>
            </article>

            <article className="panel">
              <div className="panel-header-row">
                <div>
                  <p className="eyebrow">Schedules</p>
                  <h3>예매할 회차 선택</h3>
                </div>
                <Link className="text-link" to="/">
                  이벤트 목록
                </Link>
              </div>
              <div className="schedule-list">
                {event.schedules.map((schedule) => {
                  const selected = schedule.id === selectedSchedule?.id;

                  return (
                    <button
                      key={schedule.id}
                      className={`schedule-button ${selected ? "is-selected" : ""}`}
                      onClick={() => setSearchParams({ scheduleId: String(schedule.id) })}
                      type="button"
                    >
                      <strong>{formatDateTime(schedule.showTime)}</strong>
                      <span>스케줄 ID {schedule.id}</span>
                    </button>
                  );
                })}
              </div>
              <Link
                className="primary-button"
                to={`/events/${event.id}/queue?scheduleId=${selectedSchedule?.id ?? ""}`}
              >
                대기열 진입으로 이동
              </Link>
            </article>
          </section>
        </>
      ) : null}
    </section>
  );
}
