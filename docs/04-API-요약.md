# API 요약

이 문서는 현재 StageFlow 코드 기준으로 실제 구현된 API만 정리합니다.

## 이벤트

### `GET /events`
이벤트 목록을 조회합니다.

응답 예시:

```json
[
  {
    "eventId": 1,
    "title": "StageFlow Spring Concert",
    "venue": "Blue Square Hall",
    "description": "A sample concert event for ticket reservation practice.",
    "schedules": [
      {
        "scheduleId": 1,
        "showTime": "2026-04-10T19:00:00"
      }
    ]
  }
]
```

### `GET /events/{eventId}`
이벤트 상세와 연결된 스케줄 정보를 조회합니다.

### `GET /events/{eventId}/schedules`
이벤트에 속한 스케줄 목록만 별도로 조회합니다.

## 대기열

### `POST /events/{eventId}/queue?userId={userId}`
대기열에 진입합니다.

응답 예시:

```json
{
  "queueToken": "8af8...",
  "userId": 1,
  "eventId": 1,
  "position": 3
}
```

### `GET /events/{eventId}/queue/position?queueToken={token}`
현재 대기 순번과 예상 대기 시간을 조회합니다.

### `POST /events/{eventId}/queue/allow?count=1`
대기열 상위 사용자에게 입장 토큰을 발급합니다.

### `GET /events/{eventId}/queue/enter?queueToken={token}`
해당 토큰이 현재 입장 가능한 상태인지 조회합니다.

## 좌석

### `GET /schedules/{scheduleId}/seats`
스케줄별 좌석 목록을 조회합니다.

응답 예시:

```json
[
  {
    "id": 1,
    "scheduleId": 1,
    "seatNumber": "A-01",
    "price": 120000,
    "status": "AVAILABLE"
  }
]
```

좌석 상태:
- `AVAILABLE`
- `RESERVED`
- `SOLD`

## 예약

### `POST /reservations`
예약을 생성합니다.

요청 본문:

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

응답 예시:

```json
{
  "reservationId": 100,
  "userId": 1,
  "seatId": 30,
  "reservationStatus": "PENDING",
  "reservedAt": "2026-03-18T21:00:00"
}
```

### `POST /reservations/{reservationId}/confirm`
예약을 확정합니다.

확정 시 상태 전이:
- `Reservation: PENDING -> CONFIRMED`
- `Seat: RESERVED -> SOLD`

응답 예시:

```json
{
  "reservationId": 100,
  "userId": 1,
  "seatId": 30,
  "reservationStatus": "CONFIRMED",
  "reservedAt": "2026-03-18T21:00:00"
}
```

### `GET /reservations/{reservationId}`
예약 상세 정보를 조회합니다.

### `DELETE /reservations/{reservationId}`
예약을 취소합니다.

### `GET /users/{userId}/reservations`
사용자 예약 목록을 조회합니다.

## 주요 예외 코드

- `EVENT_NOT_FOUND`
- `SCHEDULE_NOT_FOUND`
- `SEAT_NOT_FOUND`
- `USER_NOT_FOUND`
- `RESERVATION_NOT_FOUND`
- `RESERVATION_ALREADY_CANCELLED`
- `RESERVATION_ALREADY_CONFIRMED`
- `INVALID_QUEUE_TOKEN`
- `SEAT_ALREADY_RESERVED`
- `SEAT_LOCKED`
- `INVALID_REQUEST`

## 설계 포인트

- 대기열 토큰을 통과한 사용자만 예약 생성 가능
- 좌석 보호는 Redis Lock으로 처리
- 예약 확정 시 예약/좌석 상태가 함께 전이됨
- 좌석 목록은 캐시를 사용하고, 예약 상태 변경 시 캐시를 무효화
