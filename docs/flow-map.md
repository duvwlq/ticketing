# StageFlow Knowledge Map

#stageflow

StageFlow 프로젝트의 **전체 설계 구조를 정리한 Knowledge Map**

이 문서는 프로젝트의 핵심 개념과 설계 요소를 연결합니다.

---

# System Architecture

전체 시스템 구조

- [[architecture]]

시스템 확장 전략

- [[system-scaling]]

---

# Ticketing System

티켓팅 핵심 로직

좌석 예약 흐름

- [[seat-reservation-flow]]

동시성 제어

- [[concurrency-control]]

대기열 시스템

- [[redis-queue]]

---

# Database

데이터베이스 설계

- [[erd]]

도메인 모델

- [[domain-design]]

---

# Backend API

백엔드 API 설계

- [[api-spec]]

---

# Performance Testing

시스템 성능 테스트

- [[load-test]]

---

# Service Analysis

실제 서비스 분석

- [[interpark-analysis]]

---

# Interview Preparation

면접 대비 질문

- [[interview-questions]]

---

# StageFlow Concept Map

```mermaid
mindmap
  root((StageFlow))

    System Architecture
      Architecture
      System Scaling

    Ticketing System
      Seat Reservation
      Concurrency Control
      Redis Queue

    Database
      ERD
      Domain Design

    Backend API
      API Spec

    Testing
      Load Test

    Analysis
      Interpark Analysis
```