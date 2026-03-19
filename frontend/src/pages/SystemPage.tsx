export function SystemPage() {
  return (
    <section className="stack">
      <section className="hero-card detail-hero">
        <div>
          <p className="eyebrow">System Story</p>
          <h2>StageFlow explains why ticketing needs queue control, locking, and strict state transitions.</h2>
        </div>
        <p className="hero-copy">
          Queue control limits entry traffic, Redis locks protect the same seat from concurrent buyers, and database transactions keep final state consistent.
        </p>
      </section>

      <section className="info-grid">
        <article className="panel feature-panel">
          <p className="eyebrow">Queue</p>
          <h3>Why use a queue?</h3>
          <p>Users enter the queue first, check their position, and move to seat selection only when entry is allowed.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">Lock</p>
          <h3>How the lock works</h3>
          <p>After queue validation, the backend acquires a seat-level lock so only one request can reserve the same seat at a time.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">State</p>
          <h3>State transitions and cache eviction</h3>
          <p>Seats move through AVAILABLE, RESERVED, and SOLD. Reservation changes immediately evict the seat cache to keep reads aligned with writes.</p>
        </article>
      </section>

      <section className="info-grid">
        <article className="panel feature-panel">
          <p className="eyebrow">Concurrency</p>
          <h3>Concurrency test result</h3>
          <p>The test scenario verifies that only one request succeeds when many users race for the same seat.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">k6</p>
          <h3>Load test scenario</h3>
          <p>k6 scripts are included to validate seat reservation contention under increasing virtual-user traffic.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">Failure</p>
          <h3>Failures are part of the design</h3>
          <p>`INVALID_QUEUE_TOKEN`, `SEAT_LOCKED`, and `SEAT_ALREADY_RESERVED` are expected protections, not generic errors.</p>
        </article>
      </section>
    </section>
  );
}
