# Domain Design

StageFlow 티켓팅 시스템의 도메인 모델을 설명합니다.

티켓팅 서비스는 일반적인 CRUD 서비스와 다르게 **예약 중심의 도메인 구조**를 가지고 있습니다.

이 문서에서는 다음 내용을 설명합니다.

- 주요 도메인 객체
- 도메인 관계
- 티켓팅 도메인 흐름

---

# 도메인 설계 목표

StageFlow의 도메인 설계 목표는 다음과 같습니다.

1. 공연(Event) 중심 구조
2. 공연 일정(Schedule) 기반 좌석 관리
3. 좌석 예약(Reservation) 중심 설계
4. 데이터 무결성 유지

---

# 주요 도메인

StageFlow의 핵심 도메인은 다음과 같습니다.

```
User
Event
Schedule
Seat
Reservation
```

각 도메인의 역할을 설명합니다.

---

# User

사용자는 티켓을 구매하는 고객입니다.

사용자는 다음 행동을 수행할 수 있습니다.

- 공연 조회
- 공연 일정 조회
- 좌석 선택
- 좌석 예약
- 결제

예시 필드

```
id
email
name
created_at
```

---

# Event

Event는 공연 정보를 나타냅니다.

예시

- 뮤지컬
- 콘서트
- 연극

예시 필드

```
id
title
description
venue
created_at
```

---

# Schedule

Schedule은 공연 일정입니다.

하나의 공연(Event)은 여러 공연 일정(Schedule)을 가질 수 있습니다.

예시

뮤지컬 A

```
5월 1일 19:00
5월 2일 19:00
5월 3일 14:00
```

예시 필드

```
id
event_id
date
time
```

---

# Seat

Seat는 공연 좌석입니다.

좌석은 **Schedule 기준으로 생성됩니다.**

즉 공연 일정마다 좌석 상태가 다릅니다.

예시

```
A1
A2
A3
B1
B2
```

예시 필드

```
id
schedule_id
seat_number
price
status
```

좌석 상태

```
AVAILABLE
RESERVED
SOLD
```

---

# Reservation

Reservation은 좌석 예약 정보입니다.

좌석 예약이 성공하면 Reservation이 생성됩니다.

예시 필드

```
id
user_id
seat_id
status
created_at
```

예약 상태

```
PENDING
CONFIRMED
CANCELLED
```

---

# 도메인 관계

StageFlow 도메인 관계입니다.

```mermaid
erDiagram

USER ||--o{ RESERVATION : makes
EVENT ||--o{ SCHEDULE : has
SCHEDULE ||--o{ SEAT : contains
SEAT ||--o{ RESERVATION : reserved_by

USER {
  int id
  string email
  string name
}

EVENT {
  int id
  string title
  string venue
}

SCHEDULE {
  int id
  int event_id
  datetime date
}

SEAT {
  int id
  int schedule_id
  string seat_number
  int price
  string status
}

RESERVATION {
  int id
  int user_id
  int seat_id
  string status
}
```

---

# 티켓팅 도메인 흐름

티켓 예약 과정에서 도메인은 다음 순서로 사용됩니다.

```mermaid
flowchart LR

User --> Event

Event --> Schedule

Schedule --> Seat

Seat --> Reservation
```

예약 흐름 설명

1. 사용자가 공연(Event)을 선택
2. 공연 일정(Schedule)을 선택
3. 좌석(Seat)을 선택
4. 예약(Reservation) 생성

---

# 예약 상태 흐름

예약은 다음 상태를 가집니다.

```mermaid
stateDiagram-v2

AVAILABLE --> RESERVED

RESERVED --> SOLD

RESERVED --> AVAILABLE
```

설명

AVAILABLE  
예약 가능 상태

RESERVED  
좌석 선택 후 결제 대기 상태

SOLD  
결제 완료 상태

---

# 도메인 설계 요약

StageFlow 도메인 구조는 다음 특징을 가집니다.

Event 중심 설계

공연(Event) → 공연 일정(Schedule) → 좌석(Seat)

예약 중심 흐름

Seat → Reservation

상태 기반 관리

Seat Status  
Reservation Status

이 구조를 통해 **좌석 상태 관리와 예약 처리 로직을 명확하게 분리할 수 있습니다.**
