# StageFlow

StageFlow is a Spring Boot ticketing project that demonstrates queue-based admission control and seat protection with Redis distributed locks.

The goal is not simple CRUD. The project is built to explain and verify a realistic reservation flow.

- Only users who pass the queue can create reservations.
- Concurrent requests for the same seat are protected with Redis locks.
- Reservation create, confirm, cancel, and expire flows keep seat and reservation state consistent.

## Core Flow

1. Browse events
2. View event detail and schedules
3. Join the queue
4. Check queue position
5. Enter when allowed
6. View seats
7. Create a reservation
8. Confirm the reservation
9. Inspect reservation detail
10. View user reservation history

## Tech Stack

- Backend: Java 17, Spring Boot 3.3, Spring Data JPA, Redis, Flyway
- Frontend: React, Vite, TypeScript
- Database: MySQL
- Test: JUnit 5, Spring Boot Test, Mockito, MockMvc

## Main APIs

### Events
- `GET /events`
- `GET /events/{eventId}`
- `GET /events/{eventId}/schedules`

### Queue
- `POST /events/{eventId}/queue?userId={userId}`
- `GET /events/{eventId}/queue/position?queueToken={token}`
- `POST /events/{eventId}/queue/allow?count=1`
- `GET /events/{eventId}/queue/enter?queueToken={token}`

### Seats and Reservations
- `GET /schedules/{scheduleId}/seats`
- `POST /reservations`
- `POST /reservations/{reservationId}/confirm`
- `GET /reservations/{reservationId}`
- `DELETE /reservations/{reservationId}`
- `GET /users/{userId}/reservations`

Reservation create request:

```json
{
  "seatId": 30,
  "userId": 1
}
```

Required header:

```http
X-Queue-Token: <queue-token>
```

## State Transitions

Seat state:
- `AVAILABLE`
- `RESERVED`
- `SOLD`

Reservation state:
- `PENDING`
- `CONFIRMED`
- `CANCELLED`

Implemented transitions:
- Create reservation: `AVAILABLE -> RESERVED`, reservation becomes `PENDING`
- Confirm reservation: `RESERVED -> SOLD`, reservation becomes `CONFIRMED`
- Cancel or expire reservation: `RESERVED -> AVAILABLE`, reservation becomes `CANCELLED`

## Verification

Local verification currently includes:
- `./gradlew.bat test`
- `frontend` -> `npm run build`

Reservation-focused coverage includes:
- service tests for create, confirm, cancel, expire flows
- controller tests for create, confirm, and detail endpoints
- integration tests for confirm, detail, and user reservation history endpoints
- queue validation, seat cache, and cache eviction tests

## Run

### Backend
Prerequisites:
- Java 17
- MySQL
- Redis

Run:

```bash
gradlew.bat bootRun
```

Test:

```bash
gradlew.bat test
```

### Frontend

```bash
cd frontend
npm install
npm run dev
```

Build check:

```bash
npm run build
```

## Documents

- [Project Overview](./docs/01-프로젝트-개요.md)
- [Architecture](./docs/02-아키텍처.md)
- [Domain Model](./docs/03-도메인-모델.md)
- [API Summary](./docs/04-API-요약.md)
- [Reservation Flow](./docs/05-예약-흐름.md)
- [Concurrency Issues](./docs/06-동시성-이슈.md)
- [Verification Summary](./docs/07-검증-요약.md)
- [k6 Guide](./docs/11-k6-실행-가이드.md)
