# StageFlow

StageFlow is a ticketing backend project built to solve the failure points of high-concurrency reservation systems, not to demonstrate simple CRUD. The project focuses on three practical problems: controlling request inflow before reservation, preventing duplicate seat booking under concurrent access, and keeping reservation state and seat state consistent across create, confirm, cancel, and expiration flows.

## 프로젝트 소개

대부분의 예약 프로젝트는 "예약 생성 API"까지는 쉽게 만들 수 있지만, 실제 티켓팅 시스템이 어려운 이유는 요청이 한순간에 몰릴 때부터 시작됩니다. StageFlow는 이 지점을 기준으로 설계한 Spring Boot 기반 백엔드 프로젝트입니다.

- 사용자를 예약 API로 바로 통과시키지 않고 `Queue`로 진입량을 조절
- 동일 좌석에 대한 동시 요청을 `Redis Distributed Lock`으로 직렬화
- `Reservation`과 `Seat` 상태 전이를 한 흐름으로 묶어 정합성 유지
- 읽기 병목이 되는 좌석 조회를 `Caffeine + JSON response cache`로 최적화
- 성능 개선을 계측과 부하 테스트로 검증

포트폴리오 관점에서 이 프로젝트의 핵심은 "무엇을 만들었는가"보다 "경쟁 상황에서 어떤 문제가 발생하고, 어떤 설계로 막았는가"를 보여주는 데 있습니다.

## 주요 기능

### 1. 대기열 기반 예약 진입 제어

예약 시스템은 비싼 트랜잭션 구간에 모든 요청을 동시에 통과시키면 먼저 무너집니다. StageFlow는 Redis ZSet 기반 대기열을 두고, 허용된 사용자에게만 입장 토큰을 발급해 예약 API 진입을 통제합니다.

- `POST /events/{eventId}/queue`
- `GET /events/{eventId}/queue/position`
- `POST /events/{eventId}/queue/allow`
- `GET /events/{eventId}/queue/enter`

### 2. 좌석 단위 동시성 제어

같은 좌석을 여러 사용자가 동시에 선택하는 순간이 티켓팅 시스템의 핵심 경쟁 구간입니다. StageFlow는 좌석 ID 기반 락 키(`seat_lock:{seatId}`)를 사용해 한 번에 하나의 요청만 좌석 상태를 변경하도록 보호합니다.

- `SEAT_LOCKED`
- `SEAT_ALREADY_RESERVED`

### 3. 상태 전이 중심 예약 흐름

예약 생성은 단순 insert가 아니라 상태 전이의 시작점입니다. StageFlow는 생성, 결제 확정, 결제 실패, 취소, 만료를 각각 따로 보지 않고 하나의 일관된 도메인 흐름으로 처리합니다.

- Seat: `AVAILABLE -> RESERVED -> SOLD`
- Reservation: `PENDING -> CONFIRMED / CANCELLED`

### 4. 좌석 조회 성능 최적화

좌석 조회는 읽기 비중이 가장 높기 때문에, DB보다 먼저 병목이 됩니다. StageFlow는 `scheduleSeats`를 로컬 Caffeine 캐시로 유지하고, 이후에는 JSON 응답 자체를 캐시해 직렬화 비용까지 hot path에서 제거했습니다.

### 5. 예약 만료 자동 복구

결제를 완료하지 않은 예약이 좌석을 계속 점유하면 실제 판매 가능한 좌석 수가 줄어듭니다. 스케줄러가 만료 대상을 주기적으로 정리하고, 좌석을 다시 `AVAILABLE`로 복구합니다.

## 기술 스택

### Backend

- `Java 17`
- `Spring Boot 3.3`
- `Spring Data JPA`
- `Spring Validation`
- `Spring Cache`
- `Micrometer / Actuator`

선택 이유:
- Spring Boot는 예약, 만료 스케줄링, 예외 처리, 캐시, 계측을 하나의 일관된 애플리케이션 구조로 가져가기 적합했습니다.
- JPA는 단순 생산성 때문이 아니라 `Reservation`, `Seat`, `Schedule`, `Event` 간 상태 관계를 도메인 중심으로 다루기 위해 선택했습니다.
- Actuator와 Micrometer는 성능 개선을 체감이 아니라 수치로 검증하기 위해 사용했습니다.

### Data / Infra

- `Redis`
- `MySQL`
- `H2`
- `Flyway`
- `Docker Compose`

선택 이유:
- Redis는 캐시만이 아니라 대기열, 입장 토큰 TTL, 좌석 락까지 처리할 수 있어 고경쟁 구간 제어에 적합했습니다.
- MySQL은 예약 정합성과 관계형 쿼리 최적화에 유리했습니다.
- H2는 테스트와 로컬 검증 속도를 높이기 위한 보조 DB로 사용했습니다.
- Flyway는 인덱스와 스키마 변경 이력을 코드와 함께 관리하기 위해 도입했습니다.

### Cache

- `Caffeine`

선택 이유:
- 좌석 조회는 read-heavy API라서 Redis 원격 캐시보다 로컬 메모리 캐시가 더 짧은 응답 경로를 제공했습니다.
- 이후 JSON 응답 캐시를 추가해 Jackson 직렬화 비용까지 제거했습니다.

## 아키텍처

```text
Client
  -> Queue API
  -> Reservation API
  -> Seat Query API

Spring Boot
  -> Controller
  -> Service
  -> Repository
  -> Domain

Redis
  -> Queue(ZSet)
  -> Entry Token(TTL)
  -> Seat Lock

Cache
  -> scheduleSeats (Caffeine)
  -> scheduleSeatsJson (Caffeine)

MySQL
  -> events
  -> schedules
  -> seats
  -> reservations
  -> users
```

설계 의도:
- Controller는 HTTP 계약만 처리하고, 상태 전이와 트랜잭션은 Service에 집중
- Seat와 Reservation을 분리해 "판매 가능 상태"와 "사용자 예약 이력" 책임 분리
- Redis를 Queue/Lock 계층으로 사용해 다중 인스턴스 확장 여지 확보
- 조회 캐시와 상태 변경 로직을 분리하되, write-through 갱신으로 stale data 최소화

## 핵심 문제 해결

### 1. 예약 API 앞단 제어 없이 요청이 몰리면 시스템이 먼저 과부하된다

문제:
- 공연 오픈 시점에는 예약 로직보다 "예약 진입 제어"가 먼저 필요합니다.

해결:
- Redis ZSet으로 이벤트별 대기열을 구성
- 입장 허용 시 토큰 발급
- 예약 API에서 `X-Queue-Token` 검증 강제

결과:
- 모든 요청을 트랜잭션 구간으로 넣지 않고, 처리 가능한 사용자만 통과시키는 구조를 만들었습니다.

### 2. 같은 좌석에 대한 동시 요청은 중복 예약을 만든다

문제:
- 두 사용자가 거의 동시에 같은 좌석을 선택하면 둘 다 `AVAILABLE` 상태를 읽을 수 있습니다.

해결:
- `seat_lock:{seatId}` 기준 Redis 락 적용
- 락 획득 후 상태 재확인
- 실패 원인을 `SEAT_LOCKED`, `SEAT_ALREADY_RESERVED`로 분리

결과:
- 좌석 상태 변경 구간을 직렬화해 중복 예약 가능성을 구조적으로 차단했습니다.

### 3. 좌석 조회는 읽기 병목이 먼저 발생한다

문제:
- 캐시 hit 상황에서도 Redis round-trip, 역직렬화, JSON 직렬화 비용이 남아 있었습니다.

해결:
- `scheduleSeats`를 로컬 Caffeine 캐시로 전환
- `scheduleSeatsJson` 캐시를 추가해 JSON 응답 문자열 자체를 재사용
- Micrometer 메트릭으로 cache hit/miss, serialization 비용 계측

결과:
- 100 VUs 기준 평균 응답시간 `25.93ms -> 7.35ms`
- p95 `133.81ms -> 27.31ms`
- 처리량은 유지하면서 지연시간을 크게 줄였습니다.

### 4. 결제 이탈이 좌석을 유령 점유 상태로 남긴다

문제:
- 사용자가 결제를 끝내지 않고 이탈하면 좌석이 `RESERVED` 상태로 남을 수 있습니다.

해결:
- 예약 만료 스케줄러 도입
- 만료 대상 예약 조회 후 좌석별 락 재획득
- `PENDING + RESERVED` 상태만 복구

결과:
- 미완료 예약이 좌석 가용성을 계속 잠식하는 문제를 방지했습니다.

### 5. 캐시가 빨라져도 상태 정합성을 해치면 의미가 없다

문제:
- 예약 생성/취소/만료 이후 캐시가 이전 좌석 상태를 유지하면 사용자에게 stale data가 노출됩니다.

해결:
- 상태 변경 시 `SeatService.updateSeatCache(...)`로 write-through 갱신
- 객체 캐시와 JSON 캐시를 함께 갱신

결과:
- 읽기 최적화와 상태 일관성을 동시에 유지했습니다.

## 면접관 관점에서 본 이 프로젝트의 강점

- 단순 CRUD가 아니라 `트래픽 제어`, `동시성`, `상태 정합성`, `캐시 병목`을 중심으로 설계했다는 점에서 실무형 프로젝트로 보일 수 있습니다.
- `왜 Redis를 썼는지`, `왜 로컬 캐시로 바꿨는지`, `왜 상태 전이를 함께 관리했는지`를 설명할 근거가 코드와 문서에 있습니다.
- 성능 개선을 k6와 Micrometer로 수치화해, "최적화했다"가 아니라 "어디가 병목이었고 얼마나 줄였는지"를 말할 수 있습니다.

## 현재 부족한 부분과 보완 방향

### 면접관 관점 평가

#### 1. 실무 경험처럼 보이는지

강점:
- 락, 캐시, 만료 스케줄링, 예외 코드 구분까지 포함되어 있어 단순 학습용 CRUD보다는 실무형 구조에 가깝습니다.

부족한 점:
- 실제 인증/인가가 빠져 있어 "운영 사용자 보호" 관점이 약합니다.
- 외부 결제 시스템 연동, 비동기 이벤트, 운영 장애 대응까지는 아직 연결되지 않았습니다.

#### 2. 기술 깊이가 충분한지

강점:
- Redis Lock과 Queue를 분리해서 설명할 수 있고, 캐시 병목을 계측으로 확인한 점은 깊이로 평가될 수 있습니다.

부족한 점:
- 락 재시도 정책, 분산 환경에서의 캐시 동기화, 장애 복구 전략까지 설명하려면 한 단계 더 필요합니다.

#### 3. 경쟁자 대비 강점이 있는지

강점:
- 대부분의 포트폴리오가 기능 나열에 머무는 반면, 이 프로젝트는 경쟁 상황과 상태 정합성 문제를 중심으로 설명할 수 있습니다.

부족한 점:
- 인증, 결제, 메시징, 운영 관측성, CI/CD가 빠져 있어 "서비스 운영 경험"까지는 아직 덜 보입니다.

#### 4. 부족한 부분이 무엇인지

- 사용자 인증/인가 부재
- 외부 결제 시스템 또는 결제 상태 비동기 처리 부재
- 다중 인스턴스 캐시 일관성 전략 부재
- 재시도/보상 처리 같은 실패 복구 전략 부재
- 운영 관점 로그 상관관계, tracing, 알림 체계 부재

### 부족한 부분 보완을 위한 개선 기능 5개

#### 1. JWT 기반 인증/인가 도입

왜 필요한가:
- 현재는 `userId`를 요청에 직접 넣는 방식이라 실제 서비스 기준으로는 취약합니다.
- 면접관 입장에서는 "실제 사용자 인증이 빠진 예약 시스템"을 미완성으로 볼 가능성이 큽니다.

구현 방향:
- Spring Security + JWT Access/Refresh Token 구성
- 예약/내역 조회는 인증 사용자 기준으로만 허용
- 관리자용 대기열 제어 API는 Role 기반 인가 분리

#### 2. 결제 상태 비동기 처리

왜 필요한가:
- 현재 결제 확정/실패는 내부 API 호출 흐름에 가깝습니다.
- 실무에서는 PG 콜백 지연, 중복 콜백, 결제 승인 후 후처리 실패를 다뤄야 합니다.

구현 방향:
- `payment_transactions` 테이블과 idempotency key 추가
- 결제 요청/승인/실패를 별도 엔티티로 분리
- 결제 웹훅 수신 후 reservation 상태 변경

#### 3. 멀티 인스턴스 캐시 동기화

왜 필요한가:
- 현재 Caffeine 로컬 캐시는 단일 인스턴스에서는 빠르지만, 서버가 여러 대면 좌석 상태가 엇갈릴 수 있습니다.
- 이 지점을 설명하지 못하면 캐시 전략이 데모 수준으로 보일 수 있습니다.

구현 방향:
- L1: Caffeine, L2: Redis 구조로 계층화
- 상태 변경 시 Redis pub/sub 또는 stream으로 invalidation event 전파
- 인스턴스별 local cache evict 처리

#### 4. 예약 재시도 및 보상 처리

왜 필요한가:
- 락 실패, 결제 실패, 만료 직전 충돌 같은 상황은 실서비스에서 자주 발생합니다.
- 현재는 실패를 반환하는 수준이라, 운영 관점의 복구 전략이 부족합니다.

구현 방향:
- `SEAT_LOCKED`에 대한 bounded retry 정책 도입
- 결제 승인 후 후속 처리 실패 시 보상 트랜잭션 정의
- 실패 원인별 재처리 가능/불가 정책 분리

#### 5. 운영 관측성 고도화

왜 필요한가:
- 지금도 메트릭은 있지만, 요청 단위 추적과 장애 분석 체계까지는 부족합니다.
- 면접에서는 "문제가 생기면 어떻게 찾을 것인가" 질문이 자주 나옵니다.

구현 방향:
- Trace ID / Reservation ID 기반 구조화 로그 도입
- OpenTelemetry + Tempo/Jaeger 연동
- 예약 실패율, 락 충돌률, 대기열 체류시간 알림 설정

## 실행 방법

### 1. 전체 스택 실행

```bash
docker compose up --build
```

서비스 주소:

- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8090`
- MySQL: `localhost:3307`
- Redis: `localhost:6379`

### 2. 백엔드 테스트

```bash
.\gradlew.bat test
```

### 3. 프론트엔드 검증

```bash
cd frontend
npm run build
```

## 참고 문서

- [Project Overview](./docs/01-프로젝트-개요.md)
- [Architecture](./docs/02-아키텍처.md)
- [Domain Model](./docs/03-도메인-모델.md)
- [API Summary](./docs/04-API-요약.md)
- [Reservation Flow](./docs/05-예약-흐름.md)
- [Concurrency Issues](./docs/06-동시성-이슈.md)
- [Troubleshooting](./docs/07-트러블슈팅.md)
