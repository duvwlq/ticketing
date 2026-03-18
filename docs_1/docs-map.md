# StageFlow Documentation

StageFlow 티켓팅 시스템 설계 문서 모음

이 문서는 프로젝트의 모든 설계 문서를 **한 곳에서 탐색할 수 있는 허브 문서입니다.**

---

# 프로젝트 개요

프로젝트 설명

```
대규모 트래픽 환경에서 동작하는 티켓팅 시스템 아키텍처 설계
```

핵심 문제

```
동시성 제어
대기열 시스템
좌석 중복 예약 방지
대규모 트래픽 처리
```

---

# 시스템 설계

시스템 전체 구조

- [[architecture]]

도메인 설계

- [[domain-design]]

데이터베이스 구조

- [[erd]]

---

# 예약 시스템

좌석 예약 처리 흐름

- [[seat-reservation-flow]]

동시성 처리 전략

- [[concurrency-control]]

---

# 대기열 시스템

대규모 트래픽을 처리하기 위한 대기열 구조

- [[redis-queue]]

---

# 확장 전략

시스템 확장 설계

- [[system-scaling]]

기술 선택 분석

- [[trade-offs]]

---

# 실제 서비스 분석

티켓팅 서비스 구조 분석

- [[interpark-analysis]]

---

# API 설계

백엔드 API 설계 문서

- [[api-spec]]

---

# 테스트

부하 테스트 설계

- [[load-test]]

---

# 면접 준비

예상 면접 질문 정리

- [[interview-questions]]

---

# 문서 관계도

```mermaid
flowchart TD

Architecture --> Domain
Architecture --> Scaling

Domain --> ERD

ReservationFlow --> Concurrency
Concurrency --> RedisQueue

API --> ReservationFlow

LoadTest --> Scaling
```

---

# 정리

StageFlow 문서는 다음 구조로 구성됩니다.

```
Architecture
Domain
Database
Reservation
Concurrency
Queue
Scaling
API
Testing
```

이 문서를 통해 **전체 프로젝트 문서를 한 번에 탐색할 수 있습니다.**