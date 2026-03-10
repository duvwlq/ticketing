# Ticketing System Analysis (Interpark / Yes24)

이 문서는 실제 티켓팅 서비스인 **인터파크 티켓**과 **예스24 티켓**의 구조를 분석하고  
StageFlow 시스템 설계와 비교한 내용을 설명합니다.

티켓팅 서비스는 특정 시간에 매우 높은 트래픽이 발생하는 **High Concurrency System**입니다.

예시

```
콘서트 티켓 오픈
동시 접속 100,000 ~ 1,000,000
```

이러한 상황에서도 안정적인 서비스 제공이 필요합니다.

---

# 티켓팅 서비스 핵심 문제

대형 티켓팅 서비스가 해결해야 하는 문제는 다음과 같습니다.

```
동시 접속 처리
좌석 중복 예약 방지
대규모 트래픽 분산
서비스 안정성 확보
```

이를 위해 대부분의 티켓팅 서비스는 **대기열 시스템 + 분산 아키텍처**를 사용합니다.

---

# 인터파크 티켓 구조

인터파크 티켓은 대기열 기반 구조를 사용합니다.

구조

```mermaid
flowchart TD

Users --> QueueSystem

QueueSystem --> GateServer

GateServer --> TicketServer

TicketServer --> Database
```

구성 요소

Users

```
사용자 접속
```

Queue System

```
대기열 시스템
```

Gate Server

```
입장 제어
```

Ticket Server

```
실제 티켓팅 처리
```

---

# 인터파크 대기열 시스템

인터파크 티켓은 접속 시 **대기열 페이지**를 제공합니다.

사용자 경험

```
현재 접속 대기 중
대기 번호 15324
예상 대기 시간 7분
```

대기열 흐름

```mermaid
flowchart TD

User --> WaitingQueue

WaitingQueue --> GateControl

GateControl --> TicketPage
```

설명

1 사용자가 티켓팅 페이지 접속  
2 대기열에 등록  
3 순서가 되면 입장 허용  
4 티켓팅 페이지 이동  

---

# 인터파크 트래픽 제어

인터파크는 Gate Server를 통해 **입장 속도를 제어합니다.**

예시

```
초당 100명 입장
```

구조

```mermaid
flowchart TD

Queue --> GateServer

GateServer --> TicketServer
```

이 구조를 통해 서버 과부하를 방지합니다.

---

# 예스24 티켓 구조

예스24도 비슷한 구조를 사용합니다.

```mermaid
flowchart TD

Users --> QueueSystem

QueueSystem --> AccessControl

AccessControl --> TicketService
```

특징

```
대기열 시스템
접속 제어
트래픽 분산
```

---

# 실제 티켓팅 시스템 특징

대형 티켓팅 시스템의 공통 특징

대기열 시스템

```
사용자 순차 처리
```

좌석 Lock 시스템

```
중복 예약 방지
```

분산 서버 구조

```
트래픽 분산
```

캐시 시스템

```
Redis 사용
```

---

# StageFlow 시스템 비교

StageFlow는 실제 티켓팅 서비스 구조를 참고하여 설계되었습니다.

StageFlow 구조

```mermaid
flowchart TD

Users --> RedisQueue

RedisQueue --> GateServer

GateServer --> TicketAPI

TicketAPI --> RedisLock

TicketAPI --> Database
```

구성 요소

Redis Queue

```
대기열 처리
```

Gate Server

```
입장 제어
```

Redis Lock

```
좌석 Lock
```

Database

```
예약 데이터 저장
```

---

# StageFlow 개선 방향

실제 서비스 수준으로 발전시키기 위해 다음 개선이 가능합니다.

Kafka Queue

```
대규모 이벤트 처리
```

Redis Cluster

```
확장성 개선
```

Microservice Architecture

```
서비스 분리
```

CDN

```
정적 리소스 캐싱
```

---

# 분석 요약

인터파크 및 예스24 티켓팅 시스템 핵심 구조

```
대기열 시스템
입장 제어 서버
좌석 Lock
분산 서버 아키텍처
```

StageFlow는 이러한 구조를 참고하여 다음 시스템을 구현했습니다.

```
Redis Queue
Gate Server
Redis Distributed Lock
MySQL
```

이를 통해 **대규모 트래픽 환경에서도 안정적인 티켓팅 시스템 설계를 목표로 했습니다.**
