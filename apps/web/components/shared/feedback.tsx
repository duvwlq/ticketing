"use client";

import { ApiError } from "@/lib/api/client";
import { useEffect, useState } from "react";

export function LoadingPanel({ label = "상태를 불러오는 중입니다." }: { label?: string }) {
  return (
    <div className="feedback-panel" role="status" aria-live="polite">
      <span className="loading-orbit" aria-hidden="true" />
      <div>
        <p className="feedback-kicker">SYNCING</p>
        <p>{label}</p>
      </div>
    </div>
  );
}

export function EmptyPanel({ title, description }: { title: string; description: string }) {
  return (
    <div className="feedback-panel">
      <span className="feedback-index" aria-hidden="true">00</span>
      <div>
        <p className="feedback-kicker">EMPTY</p>
        <h2>{title}</h2>
        <p>{description}</p>
      </div>
    </div>
  );
}

export function ErrorPanel({
  error,
  onRetry,
}: {
  error: unknown;
  onRetry?: () => void;
}) {
  const detail = toErrorDetail(error);
  const initialCooldown = error instanceof ApiError ? error.retryAfterSeconds ?? 0 : 0;
  const [cooldown, setCooldown] = useState(initialCooldown);

  useEffect(() => {
    setCooldown(initialCooldown);
  }, [initialCooldown]);

  useEffect(() => {
    if (cooldown <= 0) {
      return;
    }
    const timer = window.setTimeout(() => setCooldown((current) => Math.max(0, current - 1)), 1000);
    return () => window.clearTimeout(timer);
  }, [cooldown]);

  return (
    <div className="feedback-panel feedback-panel-error" role="alert">
      <span className="feedback-index" aria-hidden="true">!</span>
      <div>
        <p className="feedback-kicker">REQUEST FAILED</p>
        <h2>{detail.title}</h2>
        <p>{detail.message}</p>
        <code>{detail.code}</code>
        {onRetry ? (
          <button
            className="text-button"
            type="button"
            onClick={onRetry}
            disabled={cooldown > 0}
          >
            {cooldown > 0 ? `${cooldown}초 후 다시 시도` : "다시 시도"}
          </button>
        ) : null}
      </div>
    </div>
  );
}

function toErrorDetail(error: unknown) {
  if (error instanceof ApiError) {
    return {
      title: error.status === 0
        ? "API 연결 실패"
        : error.status === 429
          ? "요청이 잠시 제한되었습니다"
        : error.status === 401
          ? "인증 정보가 필요합니다"
          : error.status === 403
            ? "이 작업을 수행할 권한이 없습니다"
            : error.status === 404
              ? "요청한 리소스를 확인할 수 없습니다"
              : "요청을 완료하지 못했습니다",
      message: error.message,
      code: error.code,
    };
  }
  if (error instanceof Error) {
    return { title: "예상하지 못한 오류", message: error.message, code: "CLIENT_ERROR" };
  }
  return { title: "예상하지 못한 오류", message: "잠시 후 다시 시도해 주세요.", code: "UNKNOWN" };
}
