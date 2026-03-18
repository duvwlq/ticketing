import { NavLink, Outlet } from "react-router-dom";
import { DEMO_USER_ID } from "../types";

export function AppShell() {
  return (
    <div className="app-shell">
      <div className="ambient ambient-left" />
      <div className="ambient ambient-right" />
      <header className="topbar">
        <div>
          <p className="eyebrow">StageFlow</p>
          <h1>대기열 기반 티켓팅 시연</h1>
        </div>
        <div className="topbar-side">
          <p className="topbar-copy">
            이벤트 조회부터 대기열 진입, 입장 허용, 좌석 예약까지 같은 API 흐름으로 보여줍니다.
          </p>
          <nav className="topnav">
            <NavLink className="text-link" to="/">
              이벤트
            </NavLink>
            <NavLink className="text-link" to="/system">
              시스템 소개
            </NavLink>
            <NavLink className="text-link" to={`/users/${DEMO_USER_ID}/reservations`}>
              내 예약
            </NavLink>
          </nav>
        </div>
      </header>
      <main className="page-frame">
        <Outlet />
      </main>
    </div>
  );
}
