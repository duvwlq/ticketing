# API Specification

이 문서는 StageFlow 티켓팅 시스템의 API 설계를 설명합니다.

API는 **RESTful 구조**로 설계되었습니다.

---

# Base URL

```
http://localhost:8080/api
```

---

# API 목록

```
GET    /events
GET    /events/{eventId}

GET    /schedules/{scheduleId}/seats

POST   /reservations

GET    /reservations/{reservationId}
```

---

# 공연 목록 조회

### Request

```
GET /events
```

### Response

```json
{
  "events": [
    {
      "id": 1,
      "title": "IU Concert",
      "venue": "Olympic Stadium"
    }
  ]
}
```

---

# 공연 상세 조회

### Request

```
GET /events/{eventId}
```

### Response

```json
{
  "id": 1,
  "title": "IU Concert",
  "venue": "Olympic Stadium",
  "description": "2026 Concert Tour"
}
```

---

# 좌석 조회

특정 공연 일정의 좌석 정보를 조회합니다.

### Request

```
GET /schedules/{scheduleId}/seats
```

### Response

```json
{
  "seats": [
    {
      "id": 101,
      "row": "A",
      "number": 1,
      "status": "AVAILABLE"
    },
    {
      "id": 102,
      "row": "A",
      "number": 2,
      "status": "RESERVED"
    }
  ]
}
```

좌석 상태

```
AVAILABLE
RESERVED
SOLD
```

---

# 좌석 예약

좌석 예약을 요청합니다.

### Request

```
POST /reservations
```

### Request Body

```json
{
  "seatId": 101,
  "userId": 1
}
```

### Response

```json
{
  "reservationId": 1001,
  "seatId": 101,
  "status": "RESERVED"
}
```

---

# 예약 조회

### Request

```
GET /reservations/{reservationId}
```

### Response

```json
{
  "reservationId": 1001,
  "seatId": 101,
  "status": "RESERVED"
}
```

---

# 좌석 예약 처리 흐름

좌석 예약 API는 다음 흐름으로 처리됩니다.

```mermaid
sequenceDiagram

participant User
participant API
participant Redis
participant DB

User->>API: POST /reservations

API->>Redis: Seat Lock 요청

Redis-->>API: Lock 획득

API->>DB: Reservation 생성

API-->>User: 예약 성공
```

---

# 에러 응답

API 에러는 다음 형식으로 반환됩니다.

### Response

```json
{
  "error": "SEAT_ALREADY_RESERVED"
}
```

에러 코드

```
SEAT_ALREADY_RESERVED
SEAT_NOT_FOUND
INVALID_REQUEST
INTERNAL_SERVER_ERROR
```

---

# 인증 (확장 가능)

현재 프로젝트에서는 인증을 단순화했지만 실제 서비스에서는 다음 구조를 사용할 수 있습니다.

```
JWT Authentication
OAuth2
Session
```

예시

```
Authorization: Bearer TOKEN
```

---

# API 설계 원칙

StageFlow API는 다음 원칙을 따릅니다.

```
RESTful API 구조
명확한 Resource 기반 URL
Stateless 요청 처리
표준 HTTP Method 사용
```

HTTP Method

```
GET
POST
PUT
DELETE
```

---

# 정리

StageFlow API는 다음 기능을 제공합니다.

```
공연 조회
좌석 조회
좌석 예약
예약 조회
```

이 API 구조는 **대규모 티켓팅 시스템을 고려한 설계**입니다.