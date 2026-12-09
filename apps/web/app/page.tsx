import Link from "next/link";
import { EventList } from "@/components/event/event-list";

const flow = [
  ["01", "QUEUE", "입장 순서와 예약 권한을 분리합니다."],
  ["02", "HOLD", "좌석은 한 사용자만 임시 선점합니다."],
  ["03", "TRANSITION", "예약과 좌석 상태는 함께 바뀝니다."],
] as const;

export default function HomePage() {
  return (
    <main>
      <section className="home-hero">
        <div className="hero-copy">
          <p className="eyebrow">PHASE 04 / SYSTEMS LAB</p>
          <h1>티켓이 아니라<span>정합성을 예약합니다.</span></h1>
          <p className="hero-body">
            대기열 진입부터 좌석 선점, 확정과 만료까지. 백엔드의 상태 전이를
            브라우저 위에 그대로 드러내는 티켓팅 시스템 데모입니다.
          </p>
          <div className="hero-actions">
            <Link className="primary-link" href="/events/1">데모 시작</Link>
            <Link className="secondary-link" href="/demo/control">운영 제어 보기</Link>
          </div>
        </div>
        <div className="ticket-visual" aria-label="시스템 상태 티켓">
          <div className="ticket-topline"><span>STAGEFLOW LIVE</span><span>SEOUL / 2026</span></div>
          <div className="ticket-number">A-01</div>
          <div className="ticket-state"><span>SEAT</span><strong>AVAILABLE</strong></div>
          <div className="ticket-stripe" aria-hidden="true" />
          <div className="ticket-foot"><span>QUEUE → HOLD → SOLD</span><span>NO. 000301</span></div>
        </div>
      </section>

      <EventList />

      <section className="flow-section" aria-labelledby="flow-title">
        <div className="section-heading">
          <p className="eyebrow">THE PROOF</p>
          <h2 id="flow-title">세 개의 문제, 하나의 흐름</h2>
        </div>
        <div className="flow-grid">
          {flow.map(([index, title, description]) => (
            <article className="flow-card" key={title}>
              <span>{index}</span><h3>{title}</h3><p>{description}</p>
            </article>
          ))}
        </div>
      </section>
    </main>
  );
}
