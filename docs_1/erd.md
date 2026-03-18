# ERD (Entity Relationship Diagram)

이 문서는 StageFlow 티켓팅 시스템의 데이터베이스 구조를 설명합니다.

데이터베이스 설계는 다음 목표를 기반으로 합니다.

- 데이터 무결성 유지
- 좌석 조회 성능 최적화
- 예약 처리 안정성 확보
- 확장 가능한 구조

---

# 데이터베이스 선택

StageFlow는 **MySQL**을 사용합니다.

선택 이유

- 안정적인 트랜잭션 처리
- ACID 보장
- 널리 사용되는 RDBMS
- Spring Boot와 높은 호환성

---

# 전체 ERD

```mermaid
erDiagram

USER ||--o{ RESERVATION : makes
EVENT ||--o{ SCHEDULE : has
SCHEDULE ||--o{ SEAT : contains
SEAT ||--o{ RESERVATION : reserved_by

USER {
  bigint id
  varchar email
  varchar name
  datetime created_at
}

EVENT {
  bigint id
  varchar title
  varchar venue
  text description
  datetime created_at
}

SCHEDULE {
  bigint id
  bigint event_id
  datetime show_time
  datetime created_at
}

SEAT {
  bigint id
  bigint schedule_id
  varchar seat_number
  int price
  varchar status
}

RESERVATION {
  bigint id
  bigint user_id
  bigint seat_id
  varchar status
  datetime created_at
}
```

---

# USER 테이블

사용자 정보를 저장합니다.

```sql
CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(255) UNIQUE NOT NULL,
  name VARCHAR(100) NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
```

설명

email은 로그인 및 사용자 식별에 사용됩니다.

---

# EVENT 테이블

공연 정보를 저장합니다.

```sql
CREATE TABLE events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(255) NOT NULL,
  venue VARCHAR(255),
  description TEXT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
```

예시 데이터

```
뮤지컬 레미제라블
뮤지컬 위키드
콘서트 아이유
```

---

# SCHEDULE 테이블

공연 일정 정보를 저장합니다.

하나의 공연(Event)은 여러 Schedule을 가질 수 있습니다.

```sql
CREATE TABLE schedules (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id BIGINT NOT NULL,
  show_time DATETIME NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (event_id) REFERENCES events(id)
);
```

예시

```
2025-06-01 19:00
2025-06-02 19:00
2025-06-03 14:00
```

---

# SEAT 테이블

좌석 정보를 저장합니다.

좌석은 **공연 일정(Schedule) 기준으로 생성됩니다.**

```sql
CREATE TABLE seats (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  schedule_id BIGINT NOT NULL,
  seat_number VARCHAR(20),
  price INT,
  status VARCHAR(20),
  FOREIGN KEY (schedule_id) REFERENCES schedules(id)
);
```

좌석 상태

```
AVAILABLE
RESERVED
SOLD
```

예시

```
A1
A2
A3
B1
B2
```

---

# RESERVATION 테이블

좌석 예약 정보를 저장합니다.

```sql
CREATE TABLE reservations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  seat_id BIGINT NOT NULL,
  status VARCHAR(20),
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (seat_id) REFERENCES seats(id)
);
```

예약 상태

```
PENDING
CONFIRMED
CANCELLED
```

---

# 좌석 조회 성능 최적화

티켓팅 시스템에서는 **좌석 조회가 매우 자주 발생합니다.**

예시

```
특정 공연 좌석 조회
```

쿼리

```sql
SELECT *
FROM seats
WHERE schedule_id = ?
```

이를 위해 다음 인덱스를 추가합니다.

```sql
CREATE INDEX idx_seat_schedule
ON seats(schedule_id);
```

효과

- 좌석 조회 속도 향상
- DB 부하 감소

---

# 예약 조회 인덱스

사용자의 예약 내역 조회를 위해 인덱스를 추가합니다.

```sql
CREATE INDEX idx_reservation_user
ON reservations(user_id);
```

---

# 좌석 중복 예약 방지

좌석 중복 예약을 방지하기 위해 **Unique Constraint**를 사용할 수 있습니다.

```sql
ALTER TABLE reservations
ADD CONSTRAINT unique_seat_reservation
UNIQUE(seat_id);
```

이 제약 조건을 통해 **하나의 좌석은 하나의 예약만 가질 수 있습니다.**

---

# 데이터베이스 설계 요약

StageFlow 데이터베이스 설계 특징

공연 중심 구조

```
Event → Schedule → Seat
```

예약 중심 흐름

```
Seat → Reservation
```

성능 최적화

- 좌석 조회 인덱스
- 예약 조회 인덱스

데이터 무결성

- Foreign Key
- Unique Constraint

이 구조를 통해 **안정적인 티켓 예약 시스템을 구축할 수 있습니다.**
