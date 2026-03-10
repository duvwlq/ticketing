# Architecture Decisions (ADR)

#stageflow #architecture

이 문서는 StageFlow 시스템 설계 과정에서 **주요 기술 선택 이유**를 기록합니다.

---

# ADR-001 Redis 사용

## Context

티켓팅 시스템에서는 다음 문제가 발생합니다.

```
동시성 문제
대규모 트래픽
빠른 응답 속도
```

특히 좌석 예약에서는 **중복 예약 방지**가 중요합니다.

---

## Decision

다음 기능을 위해 **Redis를 사용하기로 결정했습니다.**

```
Distributed Lock
Queue
Cache
```

---

## Reason

Redis를 선택한 이유

```
메모리 기반으로 매우 빠른 성능
분산 락 구현 가능
Queue 구조 구현 가능
```

---

## Alternatives

대안

```
Database Lock
Message Queue (Kafka / RabbitMQ)
```

하지만 다음 이유로 선택하지 않았습니다.

Database Lock

```
성능 저하 가능성
DB 부하 증가
```

Message Queue

```
프로젝트 규모 대비 과도한 복잡성
```

---

# ADR-002 Redis Queue 사용

## Context

티켓팅 서비스는 특정 시간에 **대량 트래픽이 발생합니다.**

예

```
티켓 오픈
동시 접속 100,000명
```

이 상황에서 서버 과부하가 발생할 수 있습니다.

---

## Decision

**Redis Queue 기반 대기열 시스템**을 사용합니다.

---

## Reason

Queue 시스템을 사용하면

```
서버 부하 분산
사용자 순서 제어
트래픽 제어
```

가 가능합니다.

---

## Architecture

```mermaid
flowchart TD

Users --> Queue

Queue --> GateServer

GateServer --> TicketServer
```

---

# ADR-003 MySQL 선택

## Context

티켓팅 시스템에서는 다음 데이터가 필요합니다.

```
공연
좌석
예약
사용자
```

이 데이터는 **강한 정합성**이 필요합니다.

---

## Decision

데이터베이스로 **MySQL**을 사용합니다.

---

## Reason

```
ACID 보장
트랜잭션 지원
안정적인 RDBMS
```

좌석 예약 시스템에서는 **데이터 정합성**이 중요하기 때문에 RDBMS가 적합합니다.

---

# ADR 정리

StageFlow 시스템은 다음 기술을 기반으로 설계되었습니다.

```
Redis
MySQL
REST API
Horizontal Scaling
```

각 기술 선택은 **성능, 확장성, 단순성**을 고려하여 결정되었습니다.