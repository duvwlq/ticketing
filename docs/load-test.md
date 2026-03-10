# Load Test (Stress Test)

이 문서는 StageFlow 티켓팅 시스템의 **부하 테스트 설계**를 설명합니다.

티켓팅 서비스는 특정 시간에 매우 높은 트래픽이 발생합니다.

예시

```
콘서트 티켓 오픈
동시 접속 100,000명
```

이 상황에서 시스템이 안정적으로 동작하는지 검증하기 위해 **부하 테스트를 수행합니다.**

---

# 테스트 목표

부하 테스트 목표

```
대규모 동시 접속 처리 능력 확인
API 응답 시간 측정
시스템 병목 확인
```

테스트 시나리오

```
동시 사용자 10,000명
좌석 조회 API 호출
좌석 예약 API 호출
```

---

# 테스트 도구

부하 테스트 도구

```
k6
```

선택 이유

```
가벼움
스크립트 기반 테스트
클라우드 환경 친화적
```

---

# 테스트 환경

테스트 환경 구성

```
API Server 3대
Redis 1대
MySQL 1대
Load Balancer
```

아키텍처

```mermaid
flowchart TD

TestUsers --> LoadBalancer

LoadBalancer --> API1
LoadBalancer --> API2
LoadBalancer --> API3

API1 --> Redis
API2 --> Redis
API3 --> Redis

API1 --> MySQL
API2 --> MySQL
API3 --> MySQL
```

---

# 테스트 시나리오

테스트 단계

1 좌석 조회  
2 좌석 예약 요청  
3 Redis Lock 처리  
4 DB 예약 생성  

테스트 흐름

```mermaid
flowchart TD

User --> SeatAPI

SeatAPI --> RedisLock

RedisLock --> DBReservation

DBReservation --> Response
```

---

# k6 테스트 스크립트

예시 테스트 코드

```javascript
import http from 'k6/http'
import { sleep } from 'k6'

export const options = {
  vus: 1000,
  duration: '30s'
}

export default function () {

  http.get('http://localhost:8080/api/seats')

  sleep(1)

}
```

설명

```
vus
가상 사용자 수

duration
테스트 실행 시간
```

---

# 좌석 예약 테스트

좌석 예약 API 테스트

```javascript
import http from 'k6/http'
import { sleep } from 'k6'

export const options = {
  vus: 500,
  duration: '30s'
}

export default function () {

  const payload = JSON.stringify({
    seatId: 101
  })

  http.post(
    'http://localhost:8080/api/reservations',
    payload,
    {
      headers: {
        'Content-Type': 'application/json'
      }
    }
  )

  sleep(1)
}
```

---

# 테스트 결과 예시

테스트 결과

```
Virtual Users: 1000
Duration: 30s
Requests: 30,000
```

응답 시간

```
Average Response Time: 120ms
P95 Response Time: 240ms
```

에러율

```
Error Rate: 0.2%
```

---

# 병목 분석

부하 테스트 결과 다음 병목이 확인될 수 있습니다.

가능한 병목

```
Database
Redis
API Server
```

분석 방법

```
CPU 사용률
DB Query Time
Redis Latency
```

---

# 성능 개선 전략

병목 해결 방법

Database

```
Index 추가
Read Replica
```

Redis

```
Redis Cluster
```

API Server

```
Horizontal Scaling
```

---

# 대규모 트래픽 대응 전략

StageFlow는 다음 구조로 확장 가능합니다.

```
Redis Queue
Gate Server
Horizontal Scaling
CDN
```

확장 구조

```mermaid
flowchart TD

Users --> CDN

CDN --> LoadBalancer

LoadBalancer --> API1
LoadBalancer --> API2
LoadBalancer --> API3
LoadBalancer --> API4

API --> RedisCluster

API --> DBMaster

DBMaster --> DBReplica
```

---

# 부하 테스트 정리

StageFlow 부하 테스트 목표

```
대규모 트래픽 대응 검증
API 응답 시간 측정
시스템 병목 분석
```

핵심 전략

```
Redis Lock
Redis Queue
Horizontal Scaling
DB Replication
```

이러한 구조를 통해 **대규모 트래픽 환경에서도 안정적인 티켓팅 시스템을 구축할 수 있습니다.**