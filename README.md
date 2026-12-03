# StageFlow Ticketing

Spring Boot 백엔드에서 공연 대기열, 좌석 선점, 미결제 예약 취소를 다루는 프로젝트입니다. 현재 예약 계약은 `apps/api`의 MySQL(InnoDB) 구현입니다.

- 생성: 대기열 행 → 좌석 행 순서로 잠그고, 좌석 `HELD`·예약 `PENDING`·토큰 `CONSUMED`를 한 트랜잭션에서 커밋합니다.
- 중복 방지: `PENDING`에만 값이 있는 generated column 두 개에 고유 키를 걸어 좌석과 사용자 각각의 중복을 막습니다.
- 미결제 취소: 예약 행 → 좌석 행 순서로 잠그고, 예약을 `CANCELLED`, 좌석을 `AVAILABLE`로 바꿉니다.

## 빠른 시작

JDK 17과 저장소의 Gradle Wrapper를 사용합니다. 다음은 메모리 데모로, MySQL과 외부 인증 공급자를 사용하지 않습니다.

```sh
export TICKETING_USER_PASSWORD='choose-a-local-demo-password'
export TICKETING_OPERATOR_PASSWORD='choose-a-different-local-demo-password'
sh ./gradlew :apps:api:bootRun --args='--spring.profiles.active=memory,demo,identity-harness'
# 다른 터미널에서:
curl -fsS http://localhost:8090/api/events
```

Windows에서는 환경변수를 `$env:변수명`으로 설정하고 `sh ./gradlew` 대신 `.\gradlew.bat`을 사용합니다.
`db` 프로필은 **별도의 빈 MySQL 8.4 스키마**에 `TICKETING_DB_URL`, `TICKETING_DB_USERNAME`, `TICKETING_DB_PASSWORD`를 설정해 실행합니다. Flyway V1–V5는 신규 스키마를 만들며, Redis 버전의 DB를 위한 인플레이스 업그레이드가 아닙니다. 예약 브라우징에는 별도의 이벤트·좌석 데이터가 필요합니다.

### 프론트 연결 경계

이 변경에는 동작하는 Next.js 데모를 포함하지 않습니다. 기존 `frontend/`의 설정 파일은 변경하지 않았고, 새 API와 연결된 것으로 보지 않습니다. 연동할 때 이벤트·좌석 조회는 공개 GET, 대기열·예약 요청은 인증된 사용자로 호출합니다. `POST /api/queue/entries`로 받은 토큰이 `ALLOWED`일 때 `POST /api/reservations`에 `X-Queue-Token`과 `{"seatId": …}`를 전달합니다. 사용자는 요청 본문이 아니라 인증 principal에서 결정됩니다. `/api/demo`의 수동 승인·만료는 데모 운영자 제어이며 운영 API가 아닙니다.

## 검증

`sh ./gradlew :apps:api:test`는 기본 백엔드 테스트를 실행합니다. 이 작업에는 Docker를 쓰는 Testcontainers 테스트가 포함됩니다. 별도 `mysqlAtomicityTest` 작업은 외부 MySQL 집중 검증만 실행합니다.

```sh
# 반드시 새로 만든, 삭제해도 되는 테스트 DB만 사용. 스위트가 테이블의 행을 초기화합니다.
docker run --rm -d --name stageflow-atomicity-demo \
  -p 127.0.0.1::3306 -e MYSQL_DATABASE=ticketing_atomicity \
  -e MYSQL_USER=atomicity -e MYSQL_PASSWORD=disposable-test-only \
  -e MYSQL_RANDOM_ROOT_PASSWORD=yes mysql:8.4.8
docker port stageflow-atomicity-demo 3306/tcp
# MySQL 시작 완료 후, 위 결과의 호스트 포트를 PORT에 넣습니다.
export TICKETING_ATOMICITY_DB_URL="jdbc:mysql://127.0.0.1:PORT/ticketing_atomicity?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
export TICKETING_ATOMICITY_DB_USERNAME=atomicity
export TICKETING_ATOMICITY_DB_PASSWORD=disposable-test-only
sh ./gradlew :apps:api:mysqlAtomicityTest --no-daemon --rerun-tasks
docker stop stageflow-atomicity-demo
```

[검증 워크플로](.github/workflows/verify-backend.yml)는 PR의 head SHA에 MySQL 8.4.8 서비스 컨테이너를 연결하고, 5개 시나리오의 최종 행을 JUnit XML에 남깁니다. 대기열 전이 실패는 저장소가 변경된 행을 반환하지 않는 상황을 모의하고, 롤백 결과는 실제 MySQL에서 읽습니다. 이는 부하·운영 검증과 다릅니다.

이전 Redis 좌석 잠금 구현과 그 Docker/Compose 실행 방식은 [이전 공개 스냅샷](https://github.com/duvwlq/ticketing/tree/a3eb9ffe1110568c7beac45a3273f6e4bbb2d663)에 남아 있습니다. 기존 문서 및 k6 시나리오는 그 버전의 기록이며 새 API의 실행 가이드가 아닙니다.
