"use client";

import { useParams, useRouter } from "next/navigation";
import { type FormEvent, useEffect, useState } from "react";
import { ErrorPanel, LoadingPanel } from "@/components/shared/feedback";
import { ticketingApi } from "@/lib/api/client";
import type { EventDetail } from "@/lib/api/types";
import { formatDateTime } from "@/lib/format";
import { SEED_USERS, useDemoSession } from "@/lib/session/demo-session";

export function EventDetailView() {
  const params = useParams<{ eventId: string }>();
  const router = useRouter();
  const { session, credentials, hydrated, setUserCredential, updateSession } = useDemoSession();
  const eventId = Number(params.eventId);
  const [event, setEvent] = useState<EventDetail | null>(null);
  const [selectedScheduleId, setSelectedScheduleId] = useState<number | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (!Number.isInteger(eventId) || eventId <= 0) return;
    const controller = new AbortController();
    setError(null);
    ticketingApi.getEvent(eventId, controller.signal)
      .then((detail) => {
        setEvent(detail);
        setSelectedScheduleId(detail.schedules[0]?.id ?? null);
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setError(cause);
      });
    return () => controller.abort();
  }, [eventId, revision]);

  async function enterQueue(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!selectedScheduleId || submitting) return;
    const form = new FormData(e.currentTarget);
    const username = String(form.get("username") ?? "");
    const password = String(form.get("password") ?? "");
    const selectedUser = SEED_USERS.find((user) => user.username === username);
    if (!selectedUser) return;
    const credential = { username, password };
    setSubmitting(true);
    setError(null);
    try {
      const entry = await ticketingApi.createQueueEntry(eventId, credential);
      setUserCredential(credential);
      updateSession({
        userId: selectedUser.userId,
        eventId,
        scheduleId: selectedScheduleId,
        queueToken: entry.token,
        reservationId: undefined,
        paymentOrderId: undefined,
      });
      router.push("/queue");
    } catch (cause) {
      setError(cause);
    } finally {
      setSubmitting(false);
    }
  }

  if (!Number.isInteger(eventId) || eventId <= 0) {
    return <main className="content-page"><ErrorPanel error={new Error("유효하지 않은 이벤트 ID입니다.")} /></main>;
  }

  if (!event && !error) {
    return <main className="content-page"><LoadingPanel label="이벤트와 회차를 불러오는 중입니다." /></main>;
  }

  if (!event && error) {
    return (
      <main className="content-page">
        <ErrorPanel error={error} onRetry={() => setRevision((value) => value + 1)} />
      </main>
    );
  }

  if (!event) return null;
  if (!hydrated) {
    return <main className="content-page"><LoadingPanel label="인증 세션을 복구하는 중입니다." /></main>;
  }

  const selectedUsername = credentials.user?.username
    ?? SEED_USERS.find((user) => user.userId === session.userId)?.username
    ?? SEED_USERS[0].username;

  return (
    <main className="content-page event-detail-page">
      <header className="detail-header">
        <div>
          <p className="eyebrow">EVENT / {String(event.id).padStart(2, "0")}</p>
          <h1>{event.title}</h1>
          <p className="detail-location">{event.venue}</p>
        </div>
        <div className="booking-window-card">
          <span>BOOKING OPEN</span>
          <strong>{formatDateTime(event.bookingOpenAt)}</strong>
          <span>BOOKING CLOSE</span>
          <strong>{formatDateTime(event.bookingCloseAt)}</strong>
        </div>
      </header>

      <form className="queue-entry-form" onSubmit={enterQueue}>
        <section aria-labelledby="schedule-title">
          <div className="step-label"><span>01</span><h2 id="schedule-title">회차 선택</h2></div>
          <div className="schedule-list">
            {event.schedules.map((schedule) => (
              <label className="schedule-option" key={schedule.id}>
                <input
                  type="radio"
                  name="schedule"
                  value={schedule.id}
                  checked={selectedScheduleId === schedule.id}
                  onChange={() => setSelectedScheduleId(schedule.id)}
                />
                <span className="schedule-date">{formatDateTime(schedule.startsAt)}</span>
                <span>Schedule #{schedule.id}</span>
                <small>예매 시작 {formatDateTime(schedule.bookingStartAt)}</small>
              </label>
            ))}
          </div>
        </section>

        <section aria-labelledby="user-title">
          <div className="step-label"><span>02</span><h2 id="user-title">대기열 진입</h2></div>
          <div className="user-entry-panel">
            <label htmlFor="user-principal">USER PRINCIPAL</label>
            <select id="user-principal" name="username" defaultValue={selectedUsername}>
              {SEED_USERS.map((user) => (
                <option key={user.username} value={user.username}>
                  {user.username} / domain user #{user.userId}
                </option>
              ))}
            </select>
            <label htmlFor="user-password">USER PASSWORD</label>
            <input
              id="user-password"
              name="password"
              type="password"
              autoComplete="current-password"
              defaultValue={credentials.user?.password ?? ""}
            />
            <p>credential은 이 browser tab의 sessionStorage에만 유지되며 request body에는 user ID를 보내지 않습니다.</p>
            <button className="primary-button" type="submit" disabled={!selectedScheduleId || submitting}>
              {submitting ? "진입 요청 중" : "대기열 진입"}
            </button>
          </div>
        </section>
      </form>

      {error ? <div className="inline-feedback"><ErrorPanel error={error} /></div> : null}
    </main>
  );
}
