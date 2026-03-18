# Redis Queue Architecture

이 문서는 StageFlow 티켓팅 시스템의 **대기열(Queue) 시스템 설계**를 설명합니다.

대형 티켓팅 서비스에서는 수만 명의 사용자가 동시에 접속합니다.

예시

```
콘서트 티켓 오픈
동시 접속 100,000명
```

이 상황에서 모든 요청을 서버가 처리하면 다음 문제가 발생합니다.

- 서버 과부하
- DB 과부하
- 서비스 장애

이를 해결하기 위해 **대기열 시스템(Queue System)** 을 사용합니다.

---

# 대기열 시스템 개념

대기열 시스템은 사용자를 **순서대로 처리하기 위한 구조**입니다.

예시

```
100,000명 접속
→ 1,000명씩 처리
```

구조

```mermaid
flowchart TD

Users --> Queue

Queue --> GateServer

GateServer --> TicketServer
```

설명

Users  
사용자 접속

Queue  
대기열 저장

Gate Server  
입장 제어

Ticket Server  
실제 티켓팅 처리

---

# Redis Queue 사용 이유

StageFlow는 Queue 시스템으로 **Redis**를 사용합니다.

선택 이유

- 매우 빠른 처리 속도
- In-memory 구조
- List 자료구조 지원
- 높은 처리량

---

# Queue 데이터 구조

Redis List를 사용합니다.

예시 Key

```
ticket_queue:event_id
```

예시

```
ticket_queue:101
```

사용 명령

```
LPUSH
RPOP
```

---

# Queue 동작 흐름

```mermaid
flowchart TD

UserRequest --> AddQueue

AddQueue --> WaitQueue

WaitQueue --> GateOpen

GateOpen --> EnterService
```

설명

1 사용자가 티켓팅 페이지 접속  
2 Queue에 추가  
3 대기 상태 유지  
4 Gate 서버가 입장 허용  
5 실제 서비스 진입  

---

# Queue 추가

사용자가 접속하면 Queue에 등록됩니다.

예시

```
LPUSH ticket_queue:101 user_id
```

Queue 상태 예시

```
[ user1001
  user1002
  user1003
]
```

---

# 사용자 입장 처리

Gate Server는 일정 간격으로 사용자를 입장시킵니다.

예시

```
초당 100명 입장
```

Redis 명령

```
RPOP ticket_queue:101
```

---

# Queue 처리 Sequence

```mermaid
sequenceDiagram

participant User
participant Queue
participant GateServer
participant TicketServer

User->>Queue: 대기열 등록

Queue-->>User: 대기번호 반환

GateServer->>Queue: 사용자 조회

Queue-->>GateServer: user_id

GateServer->>TicketServer: 입장 허용
```

---

# 대기번호 시스템

사용자는 자신의 대기 순서를 확인할 수 있습니다.

예시 응답

```
{
  "queue_position": 15234,
  "estimated_wait_time": "5 minutes"
}
```

Redis 명령

```
LLEN ticket_queue:101
```

---

# 트래픽 제어 전략

Gate Server는 입장 속도를 제어합니다.

예시

```
초당 100명
```

구조

```mermaid
flowchart TD

Queue --> RateLimiter

RateLimiter --> Gate

Gate --> TicketServer
```

---

# 서버 구조

StageFlow 티켓팅 시스템의 전체 구조입니다.

```mermaid
flowchart TD

Users --> LoadBalancer

LoadBalancer --> QueueServer

QueueServer --> RedisQueue

QueueServer --> GateServer

GateServer --> TicketServer

TicketServer --> Database
```

---

# Queue 장애 대비

Redis 장애에 대비한 전략입니다.

전략

1 Redis Cluster  
2 Multi Node  
3 Failover  

구조

```mermaid
flowchart TD

QueueServer --> RedisMaster

RedisMaster --> RedisReplica
```

---

# 인터파크 대기열 구조 분석

대형 티켓팅 서비스는 대부분 다음 구조를 사용합니다.

```
Queue Server
Gate Server
Ticket Server
```

흐름

```
접속 → Queue → Gate → 티켓팅
```

특징

- 입장 제어
- 트래픽 분산
- 안정성 확보

---

# Queue 시스템 장점

대기열 시스템 도입 효과

서버 보호

```
대량 트래픽 차단
```

서비스 안정성

```
순차 처리
```

사용자 경험 개선

```
대기번호 제공
```

---

# Queue 설계 요약

StageFlow Queue 시스템 핵심 구조

```
Redis Queue
Gate Server
Rate Limiting
```

처리 흐름

```
User → Queue → Gate → Ticket Server
```

목표

- 10만명 동시 접속 대응
- 서버 안정성 확보
- 티켓팅 시스템 확장성 확보