# StageFlow

StageFlow는 대기열 기반 입장 제어와 Redis Distributed Lock 기반 좌석 예약 보호를 보여주기 위한 Spring Boot 티켓팅 프로젝트입니다.

핵심 목표는 단순 CRUD가 아니라 다음 흐름을 코드와 테스트로 설명하는 것입니다.

- Queue를 통과한 사용자만 예약 요청 가능
- 같은 좌석에 대한 동시 요청을 Redis Lock으로 보호
- 예약 생성, 조회, 취소, 만료 처리까지 데이터 정합성 유지

## 핵심 흐름

1. 이벤트 목록 조회
2. 이벤트 상세 및 스케줄 조회
3. 대기열 진입
4. 대기 순번 조회
5. 입장 허용
6. 좌석 조회
7. 좌석 예약
8. 예약 결과 확인
9. 사용자 예약 목록 조회

## 기술 스택

- Backend: Java 17, Spring Boot 3.3, Spring Data JPA, Redis, Flyway
- Frontend: React, Vite, TypeScript
- Database: MySQL
- Test: JUnit 5, Spring Boot Test, Mockito

## 주요 API

### 이벤트
- `GET /events`
- `GET /events/{eventId}`
- `GET /events/{eventId}/schedules`

### 대기열
- `POST /events/{eventId}/queue?userId={userId}`
- `GET /events/{eventId}/queue/position?queueToken={token}`
- `POST /events/{eventId}/queue/allow?count=1`
- `GET /events/{eventId}/queue/enter?queueToken={token}`

### 좌석 및 예약
- `GET /schedules/{scheduleId}/seats`
- `POST /reservations`
- `GET /reservations/{reservationId}`
- `DELETE /reservations/{reservationId}`
- `GET /users/{userId}/reservations`

예약 생성 요청 예시:

```json
{
  "seatId": 30,
  "userId": 1
}
```

필수 헤더:

```http
X-Queue-Token: <queue-token>
```

## 상태 전이

좌석 상태:
- `AVAILABLE`
- `RESERVED`
- `SOLD`

예약 상태:
- `PENDING`
- `CONFIRMED`
- `CANCELLED`

현재 구현에서는 예약 생성 시 좌석이 `AVAILABLE -> RESERVED`로 바뀌고, 예약 취소 또는 만료 시 `RESERVED -> AVAILABLE`로 돌아갑니다.

## 검증 포인트

- `./gradlew.bat test` 통과
- `frontend`에서 `npm run build` 통과
- 대기열 검증, 좌석 캐시, 예약 흐름, 캐시 무효화 테스트 포함

## 실행 방법

### 백엔드
필수 환경:
- Java 17
- MySQL
- Redis

실행:

```bash
gradlew.bat bootRun
```

테스트:

```bash
gradlew.bat test
```

### 프런트엔드

```bash
cd frontend
npm install
npm run dev
```

빌드 확인:

```bash
npm run build
```

## 문서

- [프로젝트 개요](./docs/01-프로젝트-개요.md)
- [아키텍처](./docs/02-아키텍처.md)
- [도메인 모델](./docs/03-도메인-모델.md)
- [API 요약](./docs/04-API-요약.md)
- [예약 흐름](./docs/05-예약-흐름.md)
- [동시성 이슈](./docs/06-동시성-이슈.md)
- [검증 요약](./docs/07-검증-요약.md)
- [k6 실행 가이드](./docs/11-k6-실행-가이드.md)
