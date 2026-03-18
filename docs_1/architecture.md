# System Architecture

StageFlow 시스템의 전체 구조와 데이터 흐름을 설명합니다.

티켓팅 서비스는 특정 시간에 트래픽이 집중되는 특징이 있기 때문에 일반적인 웹 서비스보다 **확장성, 안정성, 트래픽 제어 전략**이 중요합니다.

이 문서에서는 다음 내용을 설명합니다.

- 전체 시스템 구조
- 구성 요소 역할
- 데이터 흐름
- 확장 전략

---

# 시스템 설계 목표

StageFlow 아키텍처는 다음 목표를 기반으로 설계되었습니다.

1. 대규모 동시 접속 처리
2. 서버 확장 가능 구조
3. 좌석 예약 동시성 문제 해결
4. 트래픽 제어
5. 빠른 응답 속도

---

# 전체 시스템 아키텍처

```mermaid
flowchart TD

User[User Browser]

User --> CDN

CDN --> LoadBalancer

LoadBalancer --> API1[Spring API Server 1]
LoadBalancer --> API2[Spring API Server 2]
LoadBalancer --> API3[Spring API Server 3]

API1 --> Redis
API2 --> Redis
API3 --> Redis

API1 --> MySQL
API2 --> MySQL
API3 --> MySQL
```

---

# 아키텍처 구성 요소

## Client

사용자의 웹 브라우저 또는 모바일 앱입니다.

사용자는 다음 요청을 보냅니다.

- 공연 목록 조회
- 공연 상세 조회
- 좌석 조회
- 좌석 예약

---

## CDN

정적 리소스를 캐싱하여 빠르게 전달합니다.

예시

- 이미지
- JS
- CSS

효과

- 서버 부하 감소
- 응답 속도 개선

---

## Load Balancer

Load Balancer는 사용자 요청을 여러 API 서버로 분산합니다.

목적

- 트래픽 분산
- 서버 부하 감소
- 고가용성 확보

예시

```
100,000 Users
        │
        ▼
 Load Balancer
   │   │   │
   ▼   ▼   ▼
 API1 API2 API3
```

---

## API Server

Spring Boot 기반 API 서버입니다.

주요 역할

- 비즈니스 로직 처리
- 예약 처리
- 좌석 조회
- 사용자 인증

API 서버는 **Stateless 구조**로 설계됩니다.

즉

서버 내부에 상태를 저장하지 않습니다.

장점

- 서버 확장 용이
- 로드 밸런싱 가능

---

# Redis 역할

Redis는 다음 3가지 역할을 수행합니다.

1. Queue
2. Cache
3. Distributed Lock

---

## Redis Queue

티켓 오픈 시 모든 사용자가 동시에 예약 페이지에 접근하면 서버가 과부하 상태가 됩니다.

이를 해결하기 위해 **대기열 시스템을 사용합니다.**

```mermaid
flowchart LR

User --> JoinQueue

JoinQueue --> WaitingQueue

WaitingQueue --> ActiveUsers

ActiveUsers --> ReservationPage
```

동작 방식

1 사용자 접속  
2 Redis Queue 등록  
3 대기 순번 부여  
4 순서 도달 시 예약 페이지 진입

---

## Redis Cache

자주 조회되는 데이터를 캐싱합니다.

예시

- 공연 목록
- 공연 상세
- 좌석 정보

효과

- DB 부하 감소
- 응답 속도 향상

---

## Redis Distributed Lock

좌석 중복 예약을 방지하기 위해 사용됩니다.

예시 상황

User A → Seat A1  
User B → Seat A1

두 요청이 동시에 발생할 경우

```mermaid
sequenceDiagram

participant UserA
participant UserB
participant API
participant Redis
participant DB

UserA->>API: Seat A1 예약
API->>Redis: Lock 요청
Redis-->>API: Lock 획득

UserB->>API: Seat A1 예약
API->>Redis: Lock 요청
Redis-->>API: Lock 실패
```

User B 요청은 실패합니다.

---

# Database

StageFlow는 MySQL을 사용합니다.

데이터베이스 역할

- 공연 정보 저장
- 좌석 정보 저장
- 예약 정보 저장

DB는 **영구 데이터 저장소**입니다.

---

# 데이터 흐름

좌석 예약 요청의 전체 흐름입니다.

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

DB-->>API: 성공

API-->>User: 예약 완료
```

---

# 확장 전략

대규모 트래픽 환경에서는 서버 확장이 필수입니다.

StageFlow는 **수평 확장 구조**를 사용합니다.

```mermaid
flowchart LR

Users --> LoadBalancer

LoadBalancer --> API1
LoadBalancer --> API2
LoadBalancer --> API3
LoadBalancer --> API4
LoadBalancer --> API5
```

서버를 추가하면 처리 가능한 트래픽이 증가합니다.

---

# 장애 대응

대규모 서비스에서는 장애 대응이 중요합니다.

대응 전략

Redis 장애 대응

- Retry 전략
- Failover

DB 장애 대응

- Transaction 관리
- Backup

서버 장애 대응

- Load Balancer 트래픽 재분배

---

# 아키텍처 설계 요약

StageFlow 아키텍처는 다음 핵심 전략을 기반으로 설계되었습니다.

대기열 시스템  
Redis Queue 기반 트래픽 제어

동시성 제어  
Redis Distributed Lock

캐싱 전략  
Redis Cache

확장성  
Stateless API + Load Balancer

이 구조를 통해 **대규모 트래픽 환경에서도 안정적인 티켓 예약 시스템을 운영할 수 있습니다.**