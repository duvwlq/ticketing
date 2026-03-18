export function SystemPage() {
  return (
    <section className="stack">
      <section className="hero-card detail-hero">
        <div>
          <p className="eyebrow">System Story</p>
          <h2>StageFlow가 단순 예약 앱이 아니라는 근거를 한 화면에 모았습니다.</h2>
        </div>
        <p className="hero-copy">
          Queue로 트래픽을 제어하고, Redis Lock으로 동시성을 제어하고, DB 트랜잭션으로 최종 정합성을 보장하는 구조입니다.
        </p>
      </section>

      <section className="info-grid">
        <article className="panel feature-panel">
          <p className="eyebrow">Queue</p>
          <h3>왜 Queue가 필요한가</h3>
          <p>사용자는 먼저 대기열에 진입하고 순번과 예상 대기 시간을 확인한 뒤, 입장 허용된 경우에만 좌석 예약 화면으로 이동합니다.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">Lock</p>
          <h3>Lock 동작 설명</h3>
          <p>예약 요청은 Queue 통과 여부를 검증한 뒤 좌석 단위 Lock을 획득하고, 같은 좌석에 대한 동시 요청은 하나만 성공하도록 처리합니다.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">State</p>
          <h3>상태 전이와 캐시 무효화</h3>
          <p>좌석은 AVAILABLE, RESERVED, SOLD를 유지하고 예약·결제·만료 처리 시 좌석 캐시를 바로 비워 일관성을 맞춥니다.</p>
        </article>
      </section>

      <section className="info-grid">
        <article className="panel feature-panel">
          <p className="eyebrow">Concurrency</p>
          <h3>동시성 테스트 결과</h3>
          <p>코드 레벨 테스트에서는 같은 좌석에 대한 20개 동시 요청 중 1개만 성공하는 시나리오를 통과합니다. 반대로 Lock이 없으면 중복 성공이 발생할 수 있는 실패 케이스도 함께 재현합니다.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">k6</p>
          <h3>부하 테스트 시나리오</h3>
          <p>동일 좌석에 대한 예약 요청을 50 / 100 / 200 VUs로 늘려가며 검증할 수 있는 k6 스크립트를 포함합니다. 중요한 것은 높은 성공률이 아니라, 단 하나의 예약만 성공하고 정합성이 유지되는가입니다.</p>
        </article>

        <article className="panel feature-panel">
          <p className="eyebrow">Failure</p>
          <h3>실패도 설계 결과로 본다</h3>
          <p>`INVALID_QUEUE_TOKEN`, `SEAT_LOCKED`, `SEAT_ALREADY_RESERVED`는 오류가 아니라 보호 로직이 정상적으로 동작했다는 증거입니다.</p>
        </article>
      </section>
    </section>
  );
}
