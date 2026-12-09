"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { EmptyPanel, ErrorPanel, LoadingPanel } from "@/components/shared/feedback";
import { ticketingApi } from "@/lib/api/client";
import type { EventSummary } from "@/lib/api/types";
import { formatDateTime } from "@/lib/format";

export function EventList() {
  const [events, setEvents] = useState<EventSummary[] | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setError(null);
    ticketingApi.listEvents(controller.signal)
      .then(setEvents)
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setError(cause);
      });
    return () => controller.abort();
  }, [revision]);

  return (
    <section className="event-catalog" id="events" aria-labelledby="events-title">
      <div className="section-heading section-heading-dark">
        <p className="eyebrow">NOW BOOKING</p>
        <h2 id="events-title">백엔드에서 도착한 이벤트</h2>
        <p>정적 카드가 아니라 실제 `/api/events` 응답을 표시합니다.</p>
      </div>
      <div className="event-catalog-content">
        {error ? <ErrorPanel error={error} onRetry={() => setRevision((value) => value + 1)} /> : null}
        {!error && events === null ? <LoadingPanel label="이벤트 재고를 동기화하는 중입니다." /> : null}
        {!error && events?.length === 0 ? (
          <EmptyPanel title="예약 가능한 이벤트가 없습니다" description="API seed와 이벤트 상태를 확인해 주세요." />
        ) : null}
        {events?.map((event) => (
          <article className="event-row" key={event.id}>
            <div className="event-row-index">EV.{String(event.id).padStart(2, "0")}</div>
            <div>
              <p className="event-venue">{event.venue}</p>
              <h3>{event.title}</h3>
            </div>
            <div className="event-window">
              <span>BOOKING WINDOW</span>
              <strong>{formatDateTime(event.bookingOpenAt)}</strong>
              <span>— {formatDateTime(event.bookingCloseAt)}</span>
            </div>
            <Link className="row-link" href={`/events/${event.id}`}>
              상세 보기 <span aria-hidden="true">↗</span>
            </Link>
          </article>
        ))}
      </div>
    </section>
  );
}
