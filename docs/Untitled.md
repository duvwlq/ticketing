# 🎟️ 티켓팅 서비스 프로젝트 README

## 프로젝트 개요
목표: 대규모 트래픽이 아니더라도 안정적이고 효율적인 티켓팅 서비스 제공

핵심 기능:
- 티켓 예약 처리
- Redis 기반 큐 시스템으로 동시성 처리
- AI 추천 및 지도 기반 이벤트 검색 (팀 프로젝트에서 제외 가능)

---

## 아키텍처 개요
전체적인 요청 → CDN → LoadBalancer → API 서버 → Redis/Database → 사용자 응답 흐름

---

## 시퀀스 다이어그램 및 구조

### 1. 티켓 예약 처리
사용자 → 서버: 예약 요청  
서버 → Redis: 예약 데이터 큐잉  
Redis → 서버: 처리 완료 신호  
서버 → DB: 예약 정보 저장  
DB → 서버: 저장 완료  
서버 → 사용자: 예약 완료 응답

### 2. 티켓 결제 처리
사용자 → 서버: 결제 요청  
서버 → 결제 게이트웨이: 결제 승인 요청  
결제 게이트웨이 → 서버: 결제 결과  
서버 → 사용자: 결제 완료/실패 알림

### 3. 티켓 취소/환불 처리
사용자 → 서버: 취소 요청  
서버 → DB: 예약 정보 조회  
DB → 서버: 예약 정보 반환  
서버 → 환불 게이트웨이: 환불 요청  
환불 게이트웨이 → 서버: 환불 완료  
서버 → 사용자: 취소/환불 완료

---

## 기술 스택
- Backend: FastAPI
- DB: PostgreSQL
- Queue: Redis
- CI/CD: GitHub Actions (선택)

---

## Mermaid 다이어그램 통합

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
