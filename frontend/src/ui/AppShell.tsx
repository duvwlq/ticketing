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
          <h1>Queue-Based Ticketing Demo</h1>
        </div>
        <div className="topbar-side">
          <p className="topbar-copy">
            Move through the full flow: event browse, queue entry, seat reservation, and reservation confirmation.
          </p>
          <nav className="topnav">
            <NavLink className="text-link" to="/">
              Events
            </NavLink>
            <NavLink className="text-link" to="/system">
              System
            </NavLink>
            <NavLink className="text-link" to={`/users/${DEMO_USER_ID}/reservations`}>
              My Reservations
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
