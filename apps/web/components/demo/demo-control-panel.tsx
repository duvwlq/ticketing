"use client";

import Link from "next/link";
import { type FormEvent, useState } from "react";
import { ErrorPanel, LoadingPanel } from "@/components/shared/feedback";
import { ticketingApi } from "@/lib/api/client";
import type { AdmissionResult, ExpirationResult } from "@/lib/api/types";
import { formatCompactTime } from "@/lib/format";
import { useDemoSession } from "@/lib/session/demo-session";

export function DemoControlPanel() {
  const {
    session,
    credentials,
    hydrated,
    setOperatorCredential,
    resetSession,
  } = useDemoSession();
  const [eventId, setEventId] = useState(session.eventId ?? 1);
  const [limit, setLimit] = useState(10);
  const [result, setResult] = useState<AdmissionResult | null>(null);
  const [expirationResult, setExpirationResult] = useState<ExpirationResult | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);

  async function admit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      setResult(await ticketingApi.admitQueue(eventId, limit, credentials.operator));
    } catch (cause) {
      setError(cause);
    } finally {
      setSubmitting(false);
    }
  }

  async function expireReservations() {
    if (submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      setExpirationResult(await ticketingApi.expireReservations(credentials.operator));
    } catch (cause) {
      setError(cause);
    } finally {
      setSubmitting(false);
    }
  }

  if (!hydrated) {
    return <main className="content-page"><LoadingPanel label="운영자 인증 세션을 복구하는 중입니다." /></main>;
  }

  const operatorCredential = credentials.operator ?? { username: "operator", password: "" };

  return (
    <main className="content-page control-page">
      <header className="control-heading">
        <div>
          <p className="eyebrow">DEMO PROFILE ONLY</p>
          <h1>운영 제어실</h1>
          <p>공개 MVP 계약과 분리된 내부 job 실행 경계를 관찰합니다.</p>
        </div>
        <div className="control-warning">NOT FOR PRODUCTION</div>
      </header>

      <section className="operator-credential-panel" aria-labelledby="operator-credential-title">
        <div>
          <p className="control-index">AUTHORIZATION / OPERATOR</p>
          <h2 id="operator-credential-title">Demo control credential</h2>
          <p>demo API에만 전송하며 현재 browser tab의 sessionStorage에만 유지합니다.</p>
        </div>
        <div className="control-fields">
          <label htmlFor="operator-username">
            OPERATOR USERNAME
            <input
              id="operator-username"
              value={operatorCredential.username}
              onChange={(e) => setOperatorCredential({
                username: e.target.value,
                password: operatorCredential.password,
              })}
            />
          </label>
          <label htmlFor="operator-password">
            OPERATOR PASSWORD
            <input
              id="operator-password"
              type="password"
              autoComplete="current-password"
              value={operatorCredential.password}
              onChange={(e) => setOperatorCredential({
                username: operatorCredential.username,
                password: e.target.value,
              })}
            />
          </label>
        </div>
      </section>

      <div className="control-grid">
        <form className="control-card" onSubmit={admit}>
          <span className="control-index">CONTROL / 01</span>
          <h2>Queue Admission</h2>
          <p>FIFO 순서로 WAITING 엔트리를 ALLOWED 상태로 전환합니다.</p>
          <div className="control-fields">
            <label>EVENT ID<input type="number" min="1" value={eventId} onChange={(e) => setEventId(Number(e.target.value))} /></label>
            <label>LIMIT<input type="number" min="1" max="10" value={limit} onChange={(e) => setLimit(Number(e.target.value))} /></label>
          </div>
          <button className="primary-button" type="submit" disabled={submitting}>
            {submitting ? "JOB 실행 중" : "ADMISSION 실행"}
          </button>
        </form>

        <section className="control-card">
          <span className="control-index">CONTROL / 02</span>
          <h2>Hold Expiration</h2>
          <p>만료 시각이 지난 PENDING 예약을 EXPIRED로 전환하고 HELD 좌석을 복구합니다.</p>
          <button className="primary-button" type="button" disabled={submitting} onClick={expireReservations}>
            {submitting ? "JOB 실행 중" : "EXPIRATION 실행"}
          </button>
        </section>

        <section className="control-card control-session">
          <span className="control-index">BROWSER / SESSION</span>
          <h2>Demo Session</h2>
          <dl>
            <div><dt>USER</dt><dd>{credentials.user?.username ?? `#${session.userId}`}</dd></div>
            <div><dt>OPERATOR</dt><dd>{credentials.operator?.username ?? "NOT SET"}</dd></div>
            <div><dt>EVENT</dt><dd>{session.eventId ?? "—"}</dd></div>
            <div><dt>SCHEDULE</dt><dd>{session.scheduleId ?? "—"}</dd></div>
            <div><dt>QUEUE TOKEN</dt><dd>{session.queueToken ? `••••${session.queueToken.slice(-8)}` : "—"}</dd></div>
          </dl>
          <button className="secondary-button" type="button" onClick={resetSession}>세션 초기화</button>
        </section>
      </div>

      {result ? (
        <section className="job-result" aria-live="polite">
          <div><span>ALLOWED</span><strong>{result.allowedCount}</strong></div>
          <p>Event #{result.eventId} · {formatCompactTime(result.processedAt)} 처리</p>
          <Link className="primary-link" href="/queue">대기열 상태 확인</Link>
        </section>
      ) : null}

      {expirationResult ? (
        <section className="job-result job-result-expiration" aria-live="polite">
          <div><span>EXPIRED</span><strong>{expirationResult.expiredCount}</strong></div>
          <p>
            {formatCompactTime(expirationResult.processedAt)} 처리 · 예약 ID {expirationResult.expiredReservationIds.length > 0
              ? expirationResult.expiredReservationIds.join(", ")
              : "없음"}
          </p>
          {session.reservationId ? <Link className="primary-link" href={`/reservations/${session.reservationId}`}>예약 상태 확인</Link> : null}
        </section>
      ) : null}

      {error ? <div className="inline-feedback"><ErrorPanel error={error} /></div> : null}
    </main>
  );
}
