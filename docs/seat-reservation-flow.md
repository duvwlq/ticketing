# Seat Reservation Flow

이 문서는 StageFlow 티켓팅 시스템의 **좌석 예약 전체 흐름**을 설명합니다.

티켓팅 시스템에서 가장 중요한 로직은 **좌석 예약 처리**입니다.

이 과정에서 다음 문제를 해결해야 합니다.

- 좌석 중복 예약
- 동시 요청 처리
- 결제 실패 처리
- 좌석 상태 관리

StageFlow는 이를 해결하기 위해 **Redis Distributed Lock + DB Transaction** 구조를 사용합니다.

---

# 좌석 예약 전체 흐름

사용자가 좌석을 예약하는 전체 과정입니다.

```mermaid
flowchart TD

User --> SelectSeat

SelectSeat --> RequestReservation

RequestReservation --> SeatLock

SeatLock --> CreateReservation

CreateReservation --> Payment

Payment --> ConfirmReservation

ConfirmReservation --> Finish
```

설명

1 사용자가 좌석 선택  
2 예약 요청 발생  
3 Seat Lock 획득  
4 Reservation 생성  
5 결제 진행  
6 예약 확정  

---

# 좌석 상태

좌석은 다음 상태를 가집니다.

```
AVAILABLE
RESERVED
SOLD
```

상태 설명

AVAILABLE  
예약 가능한 상태

RESERVED  
사용자가 선택하여 결제 진행 중

SOLD  
결제 완료된 상태

---

# 좌석 상태 흐름

좌석 상태는 다음과 같이 변경됩니다.

```mermaid
stateDiagram-v2

AVAILABLE --> RESERVED

RESERVED --> SOLD

RESERVED --> AVAILABLE
```

설명

AVAILABLE → RESERVED  
사용자가 좌석 선택

RESERVED → SOLD  
결제 성공

RESERVED → AVAILABLE  
결제 실패 또는 예약 시간 만료

---

# 좌석 예약 처리 Sequence

좌석 예약 요청의 실제 처리 흐름입니다.

```mermaid
sequenceDiagram

participant User
participant API
participant Redis
participant DB
participant Payment

User->>API: 좌석 예약 요청

API->>Redis: Seat Lock 요청

Redis-->>API: Lock 획득

API->>DB: Reservation 생성

DB-->>API: 성공

API->>Payment: 결제 요청

Payment-->>API: 결제 성공

API->>DB: Seat 상태 변경 (SOLD)

API-->>User: 예약 완료
```

---

# Redis Seat Lock

좌석 중복 예약을 방지하기 위해 Redis Lock을 사용합니다.

예시

```
seat_lock:{seat_id}
```

예시

```
seat_lock:101
```

Lock 동작

```
SET seat_lock:101 user_id NX EX 30
```

설명

NX  
Lock이 없을 때만 생성

EX 30  
30초 TTL

효과

- 좌석 동시 예약 방지
- Lock 자동 해제

---

# Lock 처리 흐름

```mermaid
flowchart TD

Request --> CheckLock

CheckLock -->|Lock 없음| AcquireLock

CheckLock -->|Lock 있음| Fail

AcquireLock --> Reservation

Reservation --> ReleaseLock
```

---

# 결제 실패 처리

결제 실패 시 좌석을 다시 AVAILABLE 상태로 변경합니다.

```mermaid
flowchart TD

Payment --> Success

Payment --> Fail

Success --> SeatSold

Fail --> SeatRelease
```

처리 흐름

1 결제 실패  
2 Reservation 취소  
3 Seat 상태 변경  
4 Lock 해제  

---

# 예약 만료 처리

사용자가 결제를 진행하지 않을 경우 좌석을 자동으로 해제해야 합니다.

예시

```
예약 유지 시간
5분
```

처리 방법

- Redis TTL
- Background Scheduler

좌석 해제 흐름

```mermaid
flowchart TD

ReservedSeat --> Timer

Timer --> Expire

Expire --> SeatAvailable
```

---

# 예약 처리 트랜잭션

좌석 예약은 DB Transaction으로 처리됩니다.

예시

```sql
BEGIN;

UPDATE seats
SET status = 'RESERVED'
WHERE id = ? AND status = 'AVAILABLE';

INSERT INTO reservations (user_id, seat_id, status)
VALUES (?, ?, 'PENDING');

COMMIT;
```

이 구조를 통해 다음을 보장합니다.

- 데이터 일관성
- 중복 예약 방지

---

# 좌석 예약 설계 요약

StageFlow 좌석 예약 시스템의 핵심 전략

Redis Distributed Lock  
좌석 동시 예약 방지

DB Transaction  
데이터 무결성 유지

좌석 상태 관리  
AVAILABLE → RESERVED → SOLD

예약 만료 처리  
TTL 기반 자동 해제

이 구조를 통해 **대규모 트래픽 환경에서도 안정적인 좌석 예약 시스템을 구축할 수 있습니다.**
