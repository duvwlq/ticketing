# Concurrency Control

이 문서는 StageFlow 티켓팅 시스템에서 발생할 수 있는 **동시성 문제**와 이를 해결하기 위한 전략을 설명합니다.

티켓팅 시스템에서는 수많은 사용자가 **동시에 같은 좌석을 예약하려는 상황**이 발생합니다.

예시

```
좌석 A1
동시에 500명이 클릭
```

이 경우 다음 문제가 발생할 수 있습니다.

- 좌석 중복 예약
- 데이터 불일치
- 결제 충돌

이를 해결하기 위해 다양한 **동시성 제어 전략**이 존재합니다.

---

# 동시성 문제 예시

다음은 좌석 예약 시 발생할 수 있는 Race Condition 입니다.

```mermaid
sequenceDiagram

participant User1
participant User2
participant Server
participant DB

User1->>Server: Seat A1 예약 요청
User2->>Server: Seat A1 예약 요청

Server->>DB: Seat 상태 조회
Server->>DB: Seat 상태 조회

DB-->>Server: AVAILABLE
DB-->>Server: AVAILABLE

Server->>DB: 예약 생성
Server->>DB: 예약 생성
```

결과

```
Seat A1
중복 예약 발생
```

---

# 동시성 제어 전략

티켓팅 시스템에서 사용할 수 있는 대표적인 전략은 다음과 같습니다.

1 DB Pessimistic Lock  
2 Optimistic Lock  
3 Redis Distributed Lock  

---

# 1 Pessimistic Lock

DB에서 **행 단위 Lock**을 사용하는 방식입니다.

```sql
SELECT *
FROM seats
WHERE id = 101
FOR UPDATE;
```

설명

- 해당 Row를 Lock
- 다른 트랜잭션 접근 차단

흐름

```mermaid
flowchart TD

Request --> DBLock

DBLock --> UpdateSeat

UpdateSeat --> Commit
```

장점

- 데이터 무결성 강력
- 구현 단순

단점

- DB 부하 증가
- 대규모 트래픽에 취약
- Lock 대기 발생

---

# 2 Optimistic Lock

버전 정보를 이용한 동시성 제어 방식입니다.

테이블 예시

```sql
ALTER TABLE seats
ADD COLUMN version INT;
```

예약 처리

```sql
UPDATE seats
SET status = 'RESERVED',
version = version + 1
WHERE id = 101
AND version = 1;
```

흐름

```mermaid
flowchart TD

ReadSeat --> CheckVersion

CheckVersion --> UpdateSeat

UpdateSeat --> Success
```

장점

- DB Lock 없음
- 높은 성능

단점

- 충돌 발생 시 재시도 필요
- 티켓팅 같은 경쟁 환경에 부적합

---

# 3 Redis Distributed Lock

Redis를 사용하여 **분산 Lock**을 구현하는 방식입니다.

예시 Key

```
seat_lock:101
```

Lock 획득

```
SET seat_lock:101 user_id NX EX 30
```

설명

NX

```
Lock이 없을 때만 생성
```

EX 30

```
30초 TTL
```

흐름

```mermaid
flowchart TD

Request --> RedisLock

RedisLock -->|성공| Reservation

RedisLock -->|실패| Retry
```

장점

- 빠른 Lock 처리
- DB 부하 감소
- 분산 환경 지원

단점

- Redis 장애 시 문제
- 구현 복잡도 증가

---

# 전략 비교

| 전략 | 성능 | 안정성 | 확장성 |
|-----|-----|-----|-----|
| Pessimistic Lock | 낮음 | 높음 | 낮음 |
| Optimistic Lock | 높음 | 중간 | 높음 |
| Redis Lock | 높음 | 높음 | 매우 높음 |

---

# StageFlow 선택 전략

StageFlow는 **Redis Distributed Lock**을 선택했습니다.

선택 이유

1 높은 동시 요청 처리
2 DB 부하 감소
3 빠른 Lock 처리
4 확장성 확보

구조

```mermaid
flowchart TD

UserRequest --> API

API --> RedisLock

RedisLock --> DBTransaction

DBTransaction --> Reservation
```

---

# Lock Key 설계

좌석별 Lock을 생성합니다.

예시

```
seat_lock:{seat_id}
```

예시 Key

```
seat_lock:101
seat_lock:102
seat_lock:103
```

이 구조를 통해 **좌석 단위 Lock**을 구현합니다.

---

# Lock Timeout 전략

Lock이 영구적으로 유지되는 문제를 방지하기 위해 TTL을 설정합니다.

예시

```
TTL = 30초
```

만약 서버 장애가 발생해도 Lock은 자동 해제됩니다.

---

# Retry 전략

Lock 획득 실패 시 재시도를 수행합니다.

예시 전략

```
최대 3회 재시도
재시도 간격 100ms
```

흐름

```mermaid
flowchart TD

LockFail --> Retry

Retry --> RedisLock

RedisLock --> Success
```

---

# Concurrency Control 요약

StageFlow 동시성 제어 전략

Redis Distributed Lock

목표

- 좌석 중복 예약 방지
- DB 부하 감소
- 대규모 트래픽 대응

핵심 전략

```
좌석 단위 Redis Lock
DB Transaction
Retry 전략
Lock TTL
```

이 구조를 통해 **안정적인 티켓팅 시스템 동시성 제어를 구현할 수 있습니다.**