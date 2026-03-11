# 🎟️ StageFlow - Scalable Ticketing System

대규모 트래픽 환경에서도 안정적으로 동작하는 **티켓팅 시스템 백엔드 아키텍처 프로젝트**

StageFlow는 실제 티켓팅 서비스(인터파크 / 예스24)의 구조를 참고하여  
**동시성 제어, 대기열 시스템, 확장 가능한 아키텍처**를 설계하고 구현하는 것을 목표로 합니다.

---

# 🚨 Problem

티켓팅 서비스는 특정 시간에 **매우 높은 트래픽이 집중되는 시스템**입니다.

예시

```
콘서트 티켓 오픈
동시 접속 100,000 ~ 1,000,000
```

이 상황에서 다음 문제가 발생합니다.

- 좌석 **중복 예약**
- 서버 **과부하**
- 데이터베이스 **병목**
- 트래픽 폭주로 인한 **서비스 장애**

---

# 💡 Solution

StageFlow는 다음 전략을 통해 문제를 해결합니다.

### 1️⃣ Queue 기반 트래픽 제어

모든 사용자를 동시에 처리하지 않고 **대기열 기반 순차 처리**

```
User → Queue → Gate → Ticket Server
```

### 2️⃣ Redis Distributed Lock

좌석 단위 Lock을 통해 **중복 예약 방지**

```
seat_lock:{seat_id}
```

### 3️⃣ Stateless API + Horizontal Scaling

서버 상태를 저장하지 않는 구조로  
**서버 수평 확장 가능**

### 4️⃣ Cache 전략

Redis Cache로 **DB 부하 감소**

---

# 🏗 System Architecture

```mermaid
flowchart TD

Users --> CDN

CDN --> LoadBalancer

LoadBalancer --> API1
LoadBalancer --> API2
LoadBalancer --> API3

API1 --> Redis
API2 --> Redis
API3 --> Redis

API1 --> Database
API2 --> Database
API3 --> Database
```

구성 요소

```
CDN
Load Balancer
Stateless API Servers
Redis (Queue / Cache / Lock)
MySQL
```

---

# 🚦 Queue System

대규모 트래픽을 처리하기 위해 **Redis Queue 기반 대기열 시스템**을 사용합니다.

```mermaid
flowchart TD

Users --> RedisQueue

RedisQueue --> GateServer

GateServer --> TicketServer
```

동작 흐름

```
사용자 접속
→ Queue 등록
→ 대기번호 발급
→ Gate Server 입장 제어
→ 티켓팅 서비스 진입
```

장점

- 서버 보호
- 트래픽 제어
- 사용자 순차 처리

---

# 🔒 Concurrency Control

좌석 중복 예약을 방지하기 위해 **Redis Distributed Lock**을 사용합니다.

```mermaid
sequenceDiagram

participant User
participant API
participant Redis
participant DB

User->>API: 좌석 예약 요청

API->>Redis: Seat Lock 요청

Redis-->>API: Lock 획득

API->>DB: Reservation 생성

API-->>User: 예약 성공
```

Lock Key

```
seat_lock:{seat_id}
```

예시

```
seat_lock:101
```

---

# 🎫 Reservation Flow

좌석 예약 전체 흐름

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

좌석 상태

```
AVAILABLE
RESERVED
SOLD
```

상태 흐름

```
AVAILABLE → RESERVED → SOLD
```

결제 실패 시

```
RESERVED → AVAILABLE
```

---

# 🗄 Database Design

```mermaid
erDiagram

USER ||--o{ RESERVATION : makes
EVENT ||--o{ SCHEDULE : has
SCHEDULE ||--o{ SEAT : contains
SEAT ||--o{ RESERVATION : reserved_by
```

핵심 테이블

```
users
events
schedules
seats
reservations
```

도메인 구조

```
Event → Schedule → Seat → Reservation
```

---

# 🔗 API Design

공연 목록 조회

```
GET /events
```

공연 상세 조회

```
GET /events/{eventId}
```

좌석 조회

```
GET /schedules/{scheduleId}/seats
```

좌석 예약

```
POST /reservations
```

예약 조회

```
GET /reservations/{reservationId}
```

---

# 📈 Load Test

대규모 트래픽 환경을 가정한 **k6 기반 부하 테스트**

테스트 시나리오

```
동시 사용자 1,000 ~ 10,000
좌석 조회 API
좌석 예약 API
```

예시 결과

```
Virtual Users: 1000
Requests: 30,000

Average Response Time: 120ms
P95 Response Time: 240ms
Error Rate: 0.2%
```

---

# 📊 Scaling Strategy

대규모 트래픽 대응 전략

```
Load Balancer
Horizontal Scaling
Redis Cluster
Database Replication
CDN
```

확장 구조

```mermaid
flowchart TD

Users --> LoadBalancer

LoadBalancer --> API1
LoadBalancer --> API2
LoadBalancer --> API3
LoadBalancer --> API4
```

---

# 🛠 Tech Stack

Backend

```
Spring Boot
Java
Spring Data JPA
```

Database

```
MySQL
```

Cache / Queue

```
Redis
```

Infrastructure

```
Docker
Nginx
```

Testing

```
k6
```

---

# 📚 Documentation

```
docs/architecture.md
docs/domain-design.md
docs/erd.md
docs/seat-reservation-flow.md
docs/concurrency-control.md
docs/redis-queue.md
docs/system-scaling.md
docs/load-test.md
docs/interpark-analysis.md
```

---

# 🎯 Key Takeaways

StageFlow는 다음 문제를 해결하기 위해 설계되었습니다.

```
좌석 중복 예약 문제
대규모 트래픽 처리
서버 과부하 방지
확장 가능한 티켓팅 시스템 설계
```

핵심 기술

```
Redis Queue
Redis Distributed Lock
MySQL Transaction
Horizontal Scaling
```

이를 통해 **대규모 트래픽 환경에서도 안정적으로 동작하는 티켓팅 시스템을 설계했습니다.**