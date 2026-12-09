"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { EmptyPanel, ErrorPanel, LoadingPanel } from "@/components/shared/feedback";
import { StatusBadge } from "@/components/shared/status-badge";
import { ticketingApi } from "@/lib/api/client";
import type { QueueEntry } from "@/lib/api/types";
import { formatCompactTime } from "@/lib/format";
import { useDemoSession } from "@/lib/session/demo-session";

const statusCopy = {
  WAITING: "입장 순서를 기다리고 있습니다. 운영 제어에서 admission을 실행해 보세요.",
  ALLOWED: "예약 API 진입이 허용됐습니다. 토큰이 만료되기 전에 좌석을 선택하세요.",
  EXPIRED: "대기열 토큰이 만료됐습니다. 이벤트에서 다시 진입해야 합니다.",
  CONSUMED: "이 토큰은 예약 생성에 사용됐습니다.",
} as const;

export function QueueStatusView() {
  const { session, credentials, hydrated } = useDemoSession();
  const [entry, setEntry] = useState<QueueEntry | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (!hydrated || !session.queueToken) return;
    let active = true;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const controller = new AbortController();

    async function poll() {
      try {
        const next = await ticketingApi.getQueueEntry(
          session.queueToken!,
          credentials.user,
          controller.signal,
        );
        if (!active) return;
        setEntry(next);
        setError(null);
        if (next.status === "WAITING") {
          timer = setTimeout(poll, 1000);
        }
      } catch (cause) {
        if (active && !controller.signal.aborted) setError(cause);
      }
    }

    void poll();
    return () => {
      active = false;
      controller.abort();
      if (timer) clearTimeout(timer);
    };
  }, [credentials.user, hydrated, revision, session.queueToken]);

  if (!hydrated) {
    return <main className="content-page"><LoadingPanel label="브라우저 세션을 복구하는 중입니다." /></main>;
  }

  if (!session.queueToken) {
    return (
      <main className="content-page">
        <EmptyPanel title="진행 중인 대기열이 없습니다" description="이벤트를 선택하고 대기열에 먼저 진입해 주세요." />
        <Link className="primary-link page-action" href="/#events">이벤트 선택</Link>
      </main>
    );
  }

  if (!entry && !error) {
    return <main className="content-page"><LoadingPanel label="대기열 상태를 동기화하는 중입니다." /></main>;
  }

  if (!entry && error) {
    return (
      <main className="content-page">
        <ErrorPanel error={error} onRetry={() => setRevision((value) => value + 1)} />
      </main>
    );
  }

  if (!entry) return null;

  return (
    <main className="content-page queue-page">
      <header className="queue-heading">
        <div>
          <p className="eyebrow">LIVE QUEUE / EVENT {entry.eventId}</p>
          <h1>예약 진입 대기열</h1>
        </div>
        <StatusBadge status={entry.status} />
      </header>

      <section className={`queue-board queue-board-${entry.status.toLowerCase()}`} aria-live="polite">
        <div className="queue-position">
          <span>YOUR POSITION</span>
          <strong>{String(entry.position).padStart(2, "0")}</strong>
        </div>
        <div className="queue-detail">
          <p>{statusCopy[entry.status]}</p>
          <dl>
            <div><dt>USER</dt><dd>#{entry.userId}</dd></div>
            <div><dt>EXPIRES</dt><dd>{formatCompactTime(entry.expiresAt)}</dd></div>
            <div><dt>POLLING</dt><dd>{entry.status === "WAITING" ? "1 SEC" : "STOPPED"}</dd></div>
            <div><dt>TOKEN</dt><dd>••••{entry.token.slice(-8)}</dd></div>
          </dl>
        </div>
      </section>

      <div className="queue-actions">
        {entry.status === "WAITING" ? (
          <Link className="primary-link" href="/demo/control">Admission 실행</Link>
        ) : null}
        {entry.status === "ALLOWED" && session.scheduleId ? (
          <Link className="primary-link" href={`/schedules/${session.scheduleId}/seats`}>좌석 선택</Link>
        ) : null}
        {entry.status === "EXPIRED" ? (
          <Link className="primary-link" href={`/events/${entry.eventId}`}>대기열 재진입</Link>
        ) : null}
        <Link className="secondary-link" href="/">이벤트 목록</Link>
      </div>

      {error ? <div className="inline-feedback"><ErrorPanel error={error} onRetry={() => setRevision((value) => value + 1)} /></div> : null}
    </main>
  );
}
