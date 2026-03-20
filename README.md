# StageFlow

StageFlow는 대규모 트래픽 상황을 가정한 한국형 티켓팅 시스템 프로젝트입니다.

이 저장소는 단순 CRUD 예제가 아니라, 실제 예매 서비스에서 중요한 다음 문제를 설명하고 시연하기 위해 구성되어 있습니다.

- 오픈 직후 순간적으로 몰리는 사용자 요청
- 같은 좌석에 대한 동시 예약 경쟁
- 좌석 상태와 예약 상태의 일관성 유지
- 대기열, 분산 락, 트랜잭션, 수평 확장 전략

현재 저장소는 아래 두 가지를 함께 포함합니다.

- Spring Boot 백엔드: Redis Queue, Redis Distributed Lock, MySQL 기반 예약 처리 구조
- Next.js 프론트엔드: 한국어 예매 UX + 시스템 아키텍처 쇼케이스

## 프로젝트 특징

- 대기열을 통과한 사용자만 예약 요청 가능
- 동일 좌석 동시 예약은 Redis 분산 락으로 보호
- 예약 생성, 확정, 취소 흐름에서 좌석 상태와 예약 상태를 함께 관리
- Docker Compose로 프론트, 백엔드, MySQL, Redis를 한 번에 실행 가능
- 포트폴리오/면접 시연용으로 랜딩, 시스템 설명, 예매 플로우까지 포함

## 실행 환경

다른 사람이 최대한 그대로 재현하려면 아래 환경이 필요합니다.

- Docker Desktop 또는 Docker Engine
- Docker Compose

권장 실행 방식은 로컬 수동 실행이 아니라 Docker Compose입니다.

## 빠른 시작

저장소 루트에서 실행합니다.

```bash
docker compose up --build
```

실행 후 접속 주소:

- 프론트엔드: `http://localhost:3000`
- 백엔드 API: `http://localhost:8090`
- MySQL: `localhost:3307`
- Redis: `localhost:6379`

## 현재 데모 동작 방식

프론트엔드는 현재 포트폴리오/데모 시연에 최적화된 상태입니다.

- 화면과 사용자 흐름은 Next.js 프론트엔드에서 동작
- 사용자 전환, 대기열, 좌석 선택, 예약 생성/확정/취소, 예약 내역은 프론트의 데모 스토어로 체험 가능
- 백엔드 API 구조와 Docker 환경은 실제 연결 가능한 형태로 같이 제공
- 즉, 지금은 “시연 가능한 프론트 + 구조가 갖춰진 백엔드” 상태라고 보면 됩니다

중요:

- `docker compose up --build`로 백엔드와 DB/Redis도 같이 뜹니다
- 프론트는 현재 데모 스토어 중심이라 API가 없어도 흐름 체험이 가능하도록 설계돼 있습니다
- 이후 실제 API 연동으로 확장하기 쉽도록 구조를 분리해 두었습니다

## 데모 사용자

상단 헤더에서 데모 사용자를 바꿔가며 예매 흐름을 테스트할 수 있습니다.

- `김민서 · 일반 예매`
- `이도윤 · 팬클럽 선예매`
- `박서준 · 테스트 사용자`

추천 데모 흐름:

1. 메인 랜딩 페이지 확인
2. `예매 데모` 진입
3. 공연 상세에서 회차 선택
4. 대기실 진입
5. 좌석 선택
6. 예약 요청
7. 예약 완료 또는 취소 처리
8. 예약 내역 확인
9. `시스템 구조` 페이지에서 아키텍처 설명 확인

## 주요 화면

- 프로젝트 소개 랜딩 페이지
- 공연 목록 / 공연 상세 페이지
- 대기실(Queue / Waiting Room)
- 좌석 선택 페이지
- 예약 결과 페이지
- 예약 내역 페이지
- 시스템 구조 설명 페이지

## 기술 스택

### Frontend
- Next.js 15
- TypeScript
- Tailwind CSS
- Framer Motion

### Backend
- Java 17
- Spring Boot 3
- Spring Data JPA
- Redis
- Flyway

### Infra
- Docker
- Docker Compose
- MySQL 8.4
- Redis 7.4
- Nginx 시나리오를 고려한 구조

## 핵심 API 구조

현재 백엔드는 다음과 같은 티켓팅 API 구조를 기준으로 설계되어 있습니다.

### Events
- `GET /events`
- `GET /events/{eventId}`
- `GET /events/{eventId}/schedules`

### Queue
- `POST /events/{eventId}/queue?userId={userId}`
- `GET /events/{eventId}/queue/position?queueToken={token}`
- `POST /events/{eventId}/queue/allow?count=1`
- `GET /events/{eventId}/queue/enter?queueToken={token}`

### Seats / Reservations
- `GET /schedules/{scheduleId}/seats`
- `POST /reservations`
- `POST /reservations/{reservationId}/confirm`
- `GET /reservations/{reservationId}`
- `DELETE /reservations/{reservationId}`
- `GET /users/{userId}/reservations`

예시 요청 바디:

```json
{
  "seatId": 30,
  "userId": 1
}
```

필요 헤더:

```http
X-Queue-Token: <queue-token>
```

## 상태 전이

### Seat State
- `AVAILABLE`
- `RESERVED`
- `SOLD`

### Reservation State
- `PENDING`
- `CONFIRMED`
- `CANCELLED`

구현 흐름:

- 예약 생성: `AVAILABLE -> RESERVED`, 예약은 `PENDING`
- 예약 확정: `RESERVED -> SOLD`, 예약은 `CONFIRMED`
- 예약 취소/만료: `RESERVED -> AVAILABLE`, 예약은 `CANCELLED`

## 검증

현재 확인된 검증 항목:

### Backend
```bash
./gradlew.bat test
```

### Frontend
```bash
cd frontend
npm run typecheck
npm run build
```

## 포트 및 충돌 주의사항

기본 포트는 아래와 같습니다.

- 프론트엔드: `3000`
- 백엔드: `8090`
- MySQL: `3307`
- Redis: `6379`

주의:

- `3306` 대신 `3307`을 사용하는 이유는 로컬 MySQL과 충돌을 피하기 위해서입니다
- `8090`은 로컬 `8080` 포트 충돌 가능성을 피하기 위해 사용 중입니다
- 다른 프로그램이 같은 포트를 사용 중이면 Docker 실행 전에 포트를 비워야 합니다

## 디렉터리 구조

```text
.
├─ src/                      # Spring Boot backend
├─ frontend/                 # Next.js frontend
├─ docs/                     # project docs
├─ Dockerfile                # backend Dockerfile
├─ docker-compose.yml        # full stack compose
└─ README.md
```

## 프론트엔드 문서

프론트엔드 상세 문서는 아래 파일을 참고하세요.

- [frontend/README.md](./frontend/README.md)

## 문서

- [Project Overview](./docs/01-프로젝트-개요.md)
- [Architecture](./docs/02-아키텍처.md)
- [Domain Model](./docs/03-도메인-모델.md)
- [API Summary](./docs/04-API-요약.md)
- [Reservation Flow](./docs/05-예약-흐름.md)
- [Concurrency Issues](./docs/06-동시성-이슈.md)
- [Verification Summary](./docs/07-검증-요약.md)
- [k6 Guide](./docs/11-k6-실행-가이드.md)