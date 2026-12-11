import Link from "next/link";
import type { ReactNode } from "react";

export function SiteShell({ children }: { children: ReactNode }) {
  return (
    <div className="site-shell">
      <header className="site-header">
        <Link className="wordmark" href="/" aria-label="StageFlow 홈">
          <span className="wordmark-mark">SF</span>
          <span>
            <strong>StageFlow</strong>
            <small>Ticketing systems lab</small>
          </span>
        </Link>
        <nav className="site-nav" aria-label="주요 메뉴">
          <Link href="/">Events</Link>
          <Link href="/queue">Queue</Link>
          <Link href="/demo/control">Control</Link>
        </nav>
      </header>
      {children}
      <footer className="site-footer">
        <p>Queue. Lock. Transition. Prove.</p>
        <p>Backend behavior, made visible.</p>
      </footer>
    </div>
  );
}
