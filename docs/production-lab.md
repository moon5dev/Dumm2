# Dumm2 작업지시·실적 실습

> `docker compose` 명령이 처음이라면 [Compose 기초](basics/02-compose.md)부터 읽는다. 모르는 말은 [용어집](glossary.md)에 있다.

## 1. 시작과 검사

README의 [앱 모니터링](../README.md#앱-모니터링) 절차로 로컬 비밀번호를 만들고 `docker compose up --build -d`를 실행합니다. `docker compose ps`에서 `postgres`가 healthy이고 `nginx`, `app`, `erp-sender`가 Up인지 확인합니다.

8080의 모의 ERP 화면을 열고 `demo`와 `.env`의 `DUMM2_DEMO_PASSWORD` 값으로 로그인합니다. Compose에서는 `erp-sender`가 ERP 화면의 요청을 받아 Spring의 MES 수신 API를 호출합니다. 5173은 `npm run dev`로 프론트를 개발할 때 사용하는 주소입니다. [모의 ERP](http://127.0.0.1:8080/erp/orders) · [Nginx 실습](lessons/06-nginx.md)

### 정상 흐름을 화면에서 확인하기

한 사용자가 ERP에서 생산오더를 전송하는 담당자와 MES에서 실적을 등록하는 작업자를 모두 실습합니다. 실제 생산 과정은 대표 토크 하나를 입력해 지시 수량 전체를 판정하는 것으로 모사합니다.

| 순서 | 누를 버튼과 입력값 | 바로 확인할 결과 |
|---|---|---|
| 1 | **모의 ERP**에서 DM-100 100개를 **MES로 전송**하고 **MES 작업지시 열기** | **작업지시 접수** 화면에 ERP 주문번호와 토크 입력란이 보입니다. 새 DB는 DM-100 Rev. 1의 `0.3 ~ 0.45 N·m`를 적용합니다. |
| 2 | **측정 토크**에 `0.320`을 넣고 **실적 등록** | 제목이 **작업지시 완료**로 바뀌고 양품 100개, 불량 0개와 ERP 전송 상태가 보입니다. |
| 3 | **모의 ERP**에서 새 주문번호로 같은 품목·수량을 전송하고 `0.200`으로 **실적 등록** | 작업지시가 완료되고 양품 0개, 불량 100개가 보입니다. |
| 4 | 각 지시의 상세에서 ERP 상태를 확인 | 기본 ERP에서는 잠시 후 **전송 완료**가 됩니다. 대기 중 상태는 2초마다 자동 조회합니다. |

이미 지시를 만들었다면 작업지시 목록에서 각 ID를 눌러 실적 등록부터 진행합니다. 다른 품목이나 리비전을 사용했다면 지시 상세에 표시된 규격을 확인하고 합격값과 불합격값을 고릅니다. 주문을 중복 전송하는 실습은 [ERP 생산오더 접수 수업](lessons/07-erp-order-intake.md#직접-재현하기)에 있습니다.

**작업지시 완료**는 해당 지시의 실적을 확정했다는 뜻입니다. 양품·불량 수량으로 품질 판정을 보고, ERP 상태로 그 실적의 외부 전송 여부를 확인합니다. 정상 동작을 봤다면 이어서 [2절의 장애 실습](#2-erp-실패와-복구)으로 갑니다.

## 2. ERP 실패와 복구

기본 WireMock 시나리오는 시작 후 첫 발송에 한 번 503을 반환하고, 이후 발송에는 202를 반환합니다. 앱이 자동으로 재시도하므로 정상 실습에서 계속 **ERP 전송 완료**가 보이는 것이 예상 동작입니다.

### 첫 발송의 503은 어디에 보이나

503 뒤 1초 만에 재시도가 성공하므로, 화면에는 503이 거의 남지 않습니다. 성공하면 마지막 오류 칸도 비워집니다. 흔적이 남는 곳은 세 군데입니다.

| 어디서 | 무엇이 보이나 |
|---|---|
| 작업지시 상세 | WireMock을 띄운 뒤 첫 지시만 **ERP 전송 완료 · 시도 2회**이고, 그다음 지시부터는 **시도 1회**입니다. 재시도를 기다리는 약 1초 동안 **ERP 대기 · 시도 1회** 옆에 `HTTP 503`이 붙지만, 화면은 2초마다 조회하므로 대개 놓칩니다. |
| 앱 로그 | 같은 `eventId`로 WARN `ERP result delivery failed`(attempt 1, reason `HTTP 503`)가 찍히고, 약 1초 뒤 INFO `ERP result delivered`(attempt 2)가 찍힙니다. |
| WireMock 요청 기록 | 같은 `Idempotency-Key`로 들어온 요청 두 건이 보입니다. 첫 건은 503, 둘째 건은 202입니다. |

앱 로그는 JSON 한 줄씩 찍히므로 jq로 ERP 발송 줄만 고릅니다.

```bash
docker compose logs --no-log-prefix app | jq -R -c 'fromjson? | select((.message // "") | startswith("ERP result")) | {ts: ."@timestamp", message, eventId, attempt, reason}'
```

정상이면 지시 두 건을 완료한 뒤 이렇게 보입니다. ID와 시각은 실행할 때마다 다르고, 아래에는 줄여서 적었습니다.

```text
{"ts":"2026-11-12T00:32:33.181Z","message":"ERP result delivery failed","eventId":"8230ef0b-…","attempt":1,"reason":"HTTP 503"}
{"ts":"2026-11-12T00:32:34.206Z","message":"ERP result delivered","eventId":"8230ef0b-…","attempt":2,"reason":null}
{"ts":"2026-11-12T00:32:39.260Z","message":"ERP result delivered","eventId":"62fab9af-…","attempt":1,"reason":null}
```

ERP 쪽에서 받은 요청은 WireMock 관리 API로 봅니다. 오래된 요청부터 나오도록 뒤집었습니다.

```bash
curl -s http://127.0.0.1:8089/__admin/requests | jq -c '.requests | reverse | .[] | {at: .request.loggedDateString, status: .response.status, key: .request.headers["Idempotency-Key"]}'
```

`key`가 로그의 `eventId`와 같습니다. MES는 재시도할 때도 키를 바꾸지 않으므로, ERP가 이 키로 중복을 걸러 낼 수 있습니다.

503을 다시 보고 싶으면 시나리오를 처음 상태로 되돌린 뒤 새 지시를 완료합니다. 정상이면 `200`이 출력됩니다. WireMock 컨테이너를 재시작해도 시나리오는 처음 상태로 돌아갑니다. 그래서 아래 실패 실습에서 WireMock을 다시 켜고 재전송하면, 그 재전송도 한 번 503을 받은 뒤 성공해 **시도 2회**로 끝납니다.

```bash
curl -s -o /dev/null -w '%{http_code}\n' -X POST http://127.0.0.1:8089/__admin/scenarios/reset
```

### WireMock을 멈춰 실패 상태 만들기

이번에는 ERP 실적 수신기를 멈춰 **MES에는 실적이 저장됐고 ERP 전송은 실패한 상태**를 유지합니다. 아래 명령은 회사 PC의 저장소 루트에서 실행합니다.

1. `docker compose stop wiremock`으로 ERP 실적 수신기를 멈춥니다. `erp-sender`는 계속 실행됩니다.
2. **모의 ERP**에서 새 주문번호로 DM-100 100개를 보냅니다. MES 접수를 확인한 뒤 상세에서 토크 `0.320`으로 **실적 등록**합니다.
3. 상세에서 **작업지시 완료**, 양품 100개와 ERP 상태를 봅니다. 자동 재시도 동안 기다려 **ERP 실패 · 시도 3회**와 **ERP 재전송** 버튼이 보이면 다음으로 갑니다. 이 실습에서는 대략 10~20초 안에 확인할 수 있으며, 이미 쌓인 전송 대기 건이 있으면 더 걸릴 수 있습니다.
4. 새로고침해 같은 작업지시의 실적이 조회되는지 확인하고, 화면에 보이는 **이벤트 ID**를 적습니다.
5. `docker compose start wiremock`으로 ERP를 복구합니다. 해당 작업지시 상세에서 **ERP 재전송**을 누릅니다. 실패 상태의 발송은 이 버튼으로 다시 요청합니다.
6. **ERP 전송 완료**를 확인하고 전후 양품·불량 수량과 이벤트 ID를 비교합니다. 실적 수량과 이벤트 ID는 같고, 발송 상태가 성공으로 바뀝니다. 다시 켠 WireMock이 첫 요청에 503을 한 번 돌려주므로 시도 횟수는 **2회**입니다. [503이 보이는 곳](#첫-발송의-503은-어디에-보이나)

같은 작업지시의 실적을 DB에서도 확인하고 싶다면 아래 조회를 실행합니다. 여러 지시가 있으면 작업지시 ID와 화면의 앞 8자리를 맞춰 봅니다.

```bash
docker compose exec postgres psql -U dumm2 -d dumm2 -c "select r.work_order_id, r.good_quantity, r.bad_quantity, e.id as event_id, e.status, e.attempts from production_result r left join erp_outbox e on e.work_order_id = r.work_order_id order by r.completed_at desc limit 5;"
```

### 응답 코드를 바꾸며 실습하기

위 복구 실습을 끝낸 뒤, 계속 503을 돌려주는 테스트 스텁으로 같은 실패를 재현할 수 있습니다. WireMock이 실행 중인 상태에서 아래 명령을 실행한 뒤 새 작업지시를 완료합니다. 3회 실패하면 상세 화면에 **ERP 재전송** 버튼이 나옵니다. 타임아웃을 연습하려면 응답에 `"fixedDelayMilliseconds":3500`을 추가합니다. 아래 curl 명령은 Bash에서 실행합니다. Windows에서는 Git Bash를 사용할 수 있습니다.

```bash
curl -fsS http://127.0.0.1:8089/__admin/mappings --json '{
  "id":"4fb6096b-8f81-4b11-9fb9-5310c26d77a4",
  "priority":1,
  "request":{"method":"POST","urlPath":"/production-results"},
  "response":{"status":503}
}'
```

스텁을 제거한 뒤 화면에서 **ERP 재전송**을 누르고 전송 완료를 확인합니다.

```bash
curl -fsS -X DELETE \
  http://127.0.0.1:8089/__admin/mappings/4fb6096b-8f81-4b11-9fb9-5310c26d77a4
```

발송 작업은 DB에서 먼저 전송권을 얻은 뒤 HTTP 요청을 보냅니다. 잠금 만료 후 다른 발송 작업이 이어받을 수 있고, 전송권 토큰으로 결과를 갱신합니다. 모든 재시도는 같은 `Idempotency-Key`를 보냅니다. 실제 ERP는 그 키를 기준으로 이미 처리한 이벤트의 결과를 돌려줘야 합니다. [첫 수업의 코드 읽기](lessons/01-completion-and-outbox.md#코드-따라-읽기)

### 코드와 테스트로 확인하기

작업지시는 ERP 주문번호와 접수 시점의 관리계획서 ID, 리비전, 토크 하한·상한을 보관합니다. 완료 트랜잭션이 작업지시 행을 잠그고 실적과 Outbox를 같이 저장합니다. 같은 작업지시에 같은 요청 ID와 토크가 들어오면 기존 실적을 반환합니다. 완료 후 값이나 요청 ID가 달라지면 409를 반환합니다.

```bash
cd backend
./gradlew test postgresTest
```

`test`는 H2로 빠르게 실행합니다. `postgresTest`는 Docker에서 별도 PostgreSQL을 띄우고 V1 데이터 보존, 동시 접수와 동시 완료, PostgreSQL 첨부파일, ERP 타임아웃 및 재전송을 검사합니다.

## 3. Grafana에서 요청 따라가기

[앱 운영 대시보드](http://127.0.0.1:3000/d/dumm2-board/dumm2)에서 mini-MES를 선택합니다. 라우트별 p95 그래프의 표본 점에서 Tempo로 이동하거나, Grafana Explore의 **Dumm2 Tempo**에서 서비스 `dumm2`의 트레이스를 검색합니다. ERP 생산오더 접수에는 `mes.erp.order.receive`, 완료 요청에는 `mes.complete.transaction`, 이력 조회에는 `mes.production-history.query`가 표시됩니다. 비동기 ERP 발송에는 별도의 `mes.erp.publish` 트레이스와 HTTP 클라이언트 스팬이 생깁니다.

```bash
docker compose logs --no-log-prefix app | jq -R 'fromjson? | select(.eventId != null)'
```

ERP 발송 로그에는 이벤트 ID와 시도 횟수, 트레이스 ID가 있습니다. 화면의 이벤트 ID로 재전송을 찾아 같은 트레이스 ID를 Tempo에서 열어볼 수 있습니다. `DUMM2_TRACE_SAMPLE_RATE`로 로컬 샘플링 비율을 조정합니다.

## 4. 조회 부하와 SQL 계획

아래 시드는 실제 작업과 구분되는 과거 예제 5만 건을 PostgreSQL에 넣습니다. 같은 DB에 다시 실행해도 시드가 중복되지 않습니다.

```bash
docker compose exec -T postgres psql -U dumm2 -d dumm2 < performance/seed.sql
docker compose exec -T postgres psql -U dumm2 -d dumm2 < performance/explain.sql
docker compose --profile load run --rm --no-deps k6
```

실행계획은 같은 조회를 인덱스 사용 시와 해당 트랜잭션에서 인덱스 스캔을 비활성화했을 때로 나눠 보여줍니다. k6는 Nginx를 거쳐 두 품목의 이력 API에서 응답이 50건인지 검사하고, p95 300ms와 실패율 1% 미만을 로컬 실습 기준으로 삼습니다.

## 5. CI와 이미지 롤백

[GitHub Actions](../.github/workflows/ci.yml)는 PR과 main 변경에서 Git 이력의 비밀값 검사, 프론트 빌드, 단위·H2·PostgreSQL 테스트, Compose 기동과 k6 스모크 테스트를 실행합니다. CI의 DB 비밀번호는 매 실행마다 생성합니다.

Compose 전체가 실행 중인 상태에서 스키마와 호환되는 앱 이미지 두 개를 태그해두면 백엔드만 교체하면서 롤백을 연습할 수 있습니다. 새 마이그레이션을 적용하기 전에 백업과 이미지 태그를 남기고, 구버전이 현재 스키마와 Flyway 이력을 처리할 수 있는지 별도 DB에서 확인합니다.

```bash
DUMM2_IMAGE=dumm2-app:lab-v1 docker compose build app
DUMM2_IMAGE=dumm2-app:lab-v1 docker compose up -d --no-build app
# 앱 코드를 수정한 뒤 다음 버전을 빌드합니다.
DUMM2_IMAGE=dumm2-app:lab-v2 docker compose build app
DUMM2_IMAGE=dumm2-app:lab-v2 docker compose up -d --no-build app
# 이전 이미지로 복귀합니다.
DUMM2_IMAGE=dumm2-app:lab-v1 docker compose up -d --no-build app
```

프론트와 백엔드를 함께 배포할 때는 `DUMM2_NGINX_IMAGE`, `DUMM2_IMAGE`, `DUMM2_ERP_SENDER_IMAGE`로 서로 호환되는 이미지 태그를 기록합니다. 롤백 후 8080에서 화면과 API를 각각 확인합니다.

## 6. 기존 데이터와 비밀번호 관리

### 예전 H2 데이터 확인

Compose의 PostgreSQL 데이터는 Docker 볼륨에서 관리합니다. 예전 H2 볼륨이 있으면 기존 앱이나 아래 명령으로 별도 확인할 수 있습니다. Docker Desktop의 기존 H2 앱이 같은 볼륨을 사용하는 경우에는 먼저 해당 앱을 중지합니다. 아래의 Spring 이미지로 실행한 뒤 8081의 API에서 데이터를 조회합니다.

```bash
docker run --rm -p 127.0.0.1:8081:8080 \
  -e SERVER_ADDRESS=0.0.0.0 -e SPRING_FLYWAY_ENABLED=false -e SPRING_JPA_HIBERNATE_DDL_AUTO=update \
  -v dumm2_app-data:/app/data dumm2-app:local
```

예전 H2 파일에는 Flyway 이력이 없으므로, 확인할 때만 Flyway를 끄고 예전처럼 Hibernate가 테이블을 맞추게 합니다. 게시글 조회용 절차이며 MES 화면은 동작하지 않을 수 있습니다. 볼륨을 계속 쓸 데이터라면 PostgreSQL로 옮기고, 지금 앱의 H2 단독 실행은 Flyway로 새로 만든 `backend/data/`를 사용합니다. [스키마 수업](lessons/09-schema-migration.md)

[기존 게시글 API](http://127.0.0.1:8081/api/board/posts)

### 로컬 비밀번호 교체

PostgreSQL 이미지는 빈 볼륨을 처음 초기화할 때 환경변수의 비밀번호를 적용합니다. 이미 만든 볼륨에서는 DB 계정 비밀번호도 함께 교체해야 합니다. `.env`의 `DUMM2_DB_PASSWORD`를 새 값으로 갱신하고, 아래 명령으로 같은 값을 두 번 입력한 뒤 컨테이너를 재시작합니다.

```bash
docker compose exec postgres psql -U dumm2 -d dumm2 -c '\password dumm2'
docker compose up -d --force-recreate postgres app
```

Compose는 로컬 값을 필요한 서비스에 파일로 마운트합니다. Spring Boot는 `configtree:`로, PostgreSQL 이미지는 `POSTGRES_PASSWORD_FILE`로 읽습니다. 설정을 확인할 때는 `docker compose config --quiet`를 사용하고, `.env`가 Git에서 제외되는지는 `git check-ignore .env`로 확인합니다. 저장소에 실제 비밀번호가 들어갔다면 먼저 해당 계정의 값을 교체합니다. [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/) · [GitHub의 비밀 노출 대응](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)
