# Architecture Trade-offs

이 문서는 StageFlow 티켓팅 시스템을 설계하면서 고려했던 **기술 선택과 트레이드오프**를 설명합니다.

시스템 설계에서는 항상 여러 선택지가 존재합니다.  
각 기술은 장단점이 있으며, 상황에 맞는 선택이 중요합니다.

StageFlow는 다음 기준으로 기술을 선택했습니다.

- 성능
- 확장성
- 구현 복잡도
- 운영 안정성

---

# Queue 시스템 선택

티켓팅 시스템에서는 대규모 트래픽을 처리하기 위해 **대기열 시스템**이 필요합니다.

가능한 선택지

```
Redis Queue
Kafka
RabbitMQ
```

---

## Redis Queue

StageFlow는 대기열 시스템으로 **Redis Queue**를 선택했습니다.

구현 방식

```
Redis List
LPUSH
RPOP
```

장점

- 매우 빠른 처리 속도
- 구현 단순
- 운영 복잡도 낮음

단점

- 메시지 내구성 낮음
- 대규모 메시지 시스템에는 부적합

---

## Kafka

Kafka는 대규모 이벤트 스트리밍 시스템입니다.

장점

- 높은 처리량
- 메시지 내구성
- 이벤트 스트리밍

단점

- 운영 복잡도 매우 높음
- 티켓팅 Queue에는 과한 시스템

---

## 선택 이유

StageFlow는 **Redis Queue**를 선택했습니다.

선택 이유

```
구현 단순성
빠른 처리 속도
운영 부담 감소
```

---

# Lock 전략 선택

좌석 중복 예약을 방지하기 위해 Lock 전략이 필요합니다.

가능한 선택지

```
DB Pessimistic Lock
Optimistic Lock
Redis Distributed Lock
```

---

## DB Pessimistic Lock

DB Row Lock을 사용하는 방식입니다.

예시

```sql
SELECT *
FROM seats
WHERE id = ?
FOR UPDATE
```

장점

- 데이터 무결성 강력

단점

- DB 병목 발생
- 대규모 트래픽에 취약

---

## Optimistic Lock

버전 기반 동시성 제어입니다.

장점

- 높은 성능
- Lock 대기 없음

단점

- 충돌 발생 시 재시도 필요
- 경쟁 환경에서 충돌 빈번

---

## Redis Distributed Lock

Redis를 이용한 분산 Lock입니다.

예시

```
SET seat_lock:101 user_id NX EX 30
```

장점

- 빠른 Lock 처리
- DB 부하 감소
- 분산 환경 지원

단점

- Redis 장애 시 영향
- 구현 복잡도 증가

---

## 선택 이유

StageFlow는 **Redis Distributed Lock**을 선택했습니다.

선택 이유

```
대규모 동시 요청 처리
DB 부하 감소
높은 확장성
```

---

# Database 선택

티켓팅 시스템에서 사용할 데이터베이스 선택입니다.

가능한 선택지

```
MySQL
PostgreSQL
NoSQL
```

---

## MySQL

StageFlow는 **MySQL**을 선택했습니다.

장점

- 안정적인 트랜잭션 처리
- ACID 보장
- 널리 사용되는 RDBMS

단점

- 수평 확장 어려움

---

## NoSQL

예시

```
MongoDB
DynamoDB
```

장점

- 높은 확장성

단점

- 트랜잭션 제한
- 관계 데이터 처리 어려움

---

## 선택 이유

티켓팅 시스템은 다음 특징을 가집니다.

```
강한 데이터 일관성 필요
트랜잭션 중요
```

따라서 **RDBMS(MySQL)** 를 선택했습니다.

---

# Cache 전략

좌석 조회 및 공연 정보 조회를 위해 캐시 전략을 사용합니다.

가능한 선택지

```
Application Cache
Redis Cache
CDN
```

---

## Redis Cache

StageFlow는 **Redis Cache**를 사용합니다.

캐싱 대상

```
공연 정보
좌석 정보
```

효과

- DB 부하 감소
- 빠른 응답 속도

---

# 시스템 설계 요약

StageFlow 아키텍처 핵심 기술 선택

```
Queue → Redis Queue
Lock → Redis Distributed Lock
Database → MySQL
Cache → Redis
```

설계 목표

```
대규모 트래픽 대응
데이터 무결성 유지
확장 가능한 구조
```

이러한 기술 선택을 통해 **안정적인 티켓팅 시스템 아키텍처를 구축할 수 있습니다.**
