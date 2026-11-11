# Dumm2 작업지시·실적 실습

## 1. 시작과 검사

README의 [앱 모니터링](../README.md#앱-모니터링) 절차로 로컬 비밀번호를 만들고 `docker compose up --build -d`를 실행합니다. `docker compose ps`에서 `postgres`가 healthy이고 `nginx`와 `app`이 Up인지 확인합니다.

8080의 작업지시 화면을 열고 `demo`와 `.env`의 `DUMM2_DEMO_PASSWORD` 값으로 로그인합니다. Compose에서는 Nginx가 React 화면을 제공하고 `/api/` 요청을 Spring으로 전달합니다. 5173은 `npm run dev`로 프론트를 개발할 때 사용하는 주소입니다. [작업지시·실적](http://127.0.0.1:8080/#/mes/orders) · [Nginx 실습](lessons/06-nginx.md)

### 정상 흐름을 화면에서 확인하기

한 사용자가 작업지시를 발행하는 담당자와 실적을 등록하는 작업자를 모두 실습합니다. **발행**과 **실적 등록**은 각각 별도 요청입니다. 실제 생산 과정은 대표 토크 하나를 입력해 지시 수량 전체를 판정하는 것으로 모사합니다.

| 순서 | 누를 버튼과 입력값 | 바로 확인할 결과 |
|---|---|---|
| 1 | **작업지시 발행**에서 DM-100 Rev. 1, 수량 100을 선택하고 **발행** | 상세 제목이 **작업지시 발행**이고 토크 기준과 입력란이 보입니다. 새 DB의 기본 규격은 `0.3 ~ 0.45 N·m`이며, 판정에는 해당 지시 상세에 표시된 기준을 사용합니다. |
| 2 | **측정 토크**에 `0.320`을 넣고 **실적 등록** | 제목이 **작업지시 완료**로 바뀌고 양품 100개, 불량 0개와 ERP 전송 상태가 보입니다. |
| 3 | **← 작업지시**로 돌아가 같은 품목·수량의 지시를 새로 발행하고 `0.200`으로 **실적 등록** | 작업지시가 완료되고 양품 0개, 불량 100개가 보입니다. |
| 4 | 각 지시의 상세에서 ERP 상태를 확인 | 기본 ERP에서는 잠시 후 **전송 완료**가 됩니다. 대기 중 상태는 2초마다 자동 조회합니다. |

이미 두 지시를 발행했다면 작업지시 목록에서 각 ID를 눌러 2번과 3번의 실적 등록부터 진행합니다. DM-200으로 발행한 지시는 상세에 표시된 규격으로 판정합니다.

**작업지시 완료**는 해당 지시의 실적을 확정했다는 뜻입니다. 양품·불량 수량으로 품질 판정을 보고, ERP 상태로 그 실적의 외부 전송 여부를 확인합니다. 정상 동작을 봤다면 이어서 [2절의 장애 실습](#2-erp-실패와-복구)으로 갑니다.

## 2. ERP 실패와 복구

기본 WireMock 시나리오는 시작 후 첫 발송에 한 번 503을 반환하고, 이후 발송에는 202를 반환합니다. 앱이 자동으로 재시도하므로 정상 실습에서 계속 **ERP 전송 완료**가 보이는 것이 예상 동작입니다.

이번에는 모의 ERP를 멈춰 **MES에는 실적이 저장됐고 ERP 전송은 실패한 상태**를 유지합니다. 아래 명령은 회사 PC의 저장소 루트에서 실행합니다.

1. `docker compose stop wiremock`으로 모의 ERP를 멈춥니다.
2. **새** DM-100 Rev. 1 작업지시를 100개 발행하고 토크 `0.320`으로 **실적 등록**합니다. 이미 전송 완료된 작업의 발송은 끝난 상태이므로 새 실적을 만들어 관찰합니다.
3. 상세에서 **작업지시 완료**, 양품 100개와 ERP 상태를 봅니다. 자동 재시도 동안 기다려 **ERP 실패 · 시도 3회**와 **ERP 재전송** 버튼이 보이면 다음으로 갑니다. 이 실습에서는 대략 10~20초 안에 확인할 수 있으며, 이미 쌓인 전송 대기 건이 있으면 더 걸릴 수 있습니다.
4. 새로고침해 같은 작업지시의 실적이 조회되는지 확인하고, 화면에 보이는 **이벤트 ID**를 적습니다.
5. `docker compose start wiremock`으로 ERP를 복구합니다. 해당 작업지시 상세에서 **ERP 재전송**을 누릅니다. 실패 상태의 발송은 이 버튼으로 다시 요청합니다.
6. **ERP 전송 완료**를 확인하고 전후 양품·불량 수량과 이벤트 ID를 비교합니다. 실적 수량과 이벤트 ID는 같고, 발송 상태가 성공으로 바뀝니다.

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

작업지시는 발행 시점의 관리계획서 ID와 리비전, 토크 하한·상한을 보관합니다. 완료 트랜잭션이 작업지시 행을 잠그고 실적과 Outbox를 같이 저장합니다. 같은 작업지시에 같은 요청 ID와 토크가 들어오면 기존 실적을 반환합니다. 완료 후 값이나 요청 ID가 달라지면 409를 반환합니다.

```bash
cd backend
./gradlew test postgresTest
```

`test`는 H2로 빠르게 실행합니다. `postgresTest`는 Docker에서 별도 PostgreSQL을 띄우고 V1 데이터 보존, 동시 완료, PostgreSQL 첨부파일, ERP 타임아웃 및 재전송을 검사합니다.

## 3. Grafana에서 요청 따라가기

[앱 운영 대시보드](http://127.0.0.1:3000/d/dumm2-board/dumm2)에서 mini-MES를 선택합니다. 라우트별 p95 그래프의 표본 점에서 Tempo로 이동하거나, Grafana Explore의 **Dumm2 Tempo**에서 서비스 `dumm2`의 트레이스를 검색합니다. 완료 요청에는 `mes.complete.transaction`, 이력 조회에는 `mes.production-history.query`가 표시됩니다. 비동기 ERP 발송에는 별도의 `mes.erp.publish` 트레이스와 HTTP 클라이언트 스팬이 생깁니다.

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

프론트와 백엔드를 함께 배포할 때는 `DUMM2_NGINX_IMAGE`와 `DUMM2_IMAGE`로 서로 호환되는 이미지 태그를 기록합니다. 롤백 후 8080에서 화면과 API를 각각 확인합니다.

## 6. 기존 데이터와 비밀번호 관리

### 예전 H2 데이터 확인

Compose의 PostgreSQL 데이터는 Docker 볼륨에서 관리합니다. 예전 H2 볼륨이 있으면 기존 앱이나 아래 명령으로 별도 확인할 수 있습니다. Docker Desktop의 기존 H2 앱이 같은 볼륨을 사용하는 경우에는 먼저 해당 앱을 중지합니다. 아래의 Spring 이미지로 실행한 뒤 8081의 API에서 데이터를 조회합니다.

```bash
docker run --rm -p 127.0.0.1:8081:8080 \
  -e SERVER_ADDRESS=0.0.0.0 -v dumm2_app-data:/app/data dumm2-app:local
```

[기존 게시글 API](http://127.0.0.1:8081/api/board/posts)

### 로컬 비밀번호 교체

PostgreSQL 이미지는 빈 볼륨을 처음 초기화할 때 환경변수의 비밀번호를 적용합니다. 이미 만든 볼륨에서는 DB 계정 비밀번호도 함께 교체해야 합니다. `.env`의 `DUMM2_DB_PASSWORD`를 새 값으로 갱신하고, 아래 명령으로 같은 값을 두 번 입력한 뒤 컨테이너를 재시작합니다.

```bash
docker compose exec postgres psql -U dumm2 -d dumm2 -c '\password dumm2'
docker compose up -d --force-recreate postgres app
```

Compose는 로컬 값을 필요한 서비스에 파일로 마운트합니다. Spring Boot는 `configtree:`로, PostgreSQL 이미지는 `POSTGRES_PASSWORD_FILE`로 읽습니다. 설정을 확인할 때는 `docker compose config --quiet`를 사용하고, `.env`가 Git에서 제외되는지는 `git check-ignore .env`로 확인합니다. 저장소에 실제 비밀번호가 들어갔다면 먼저 해당 계정의 값을 교체합니다. [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/) · [GitHub의 비밀 노출 대응](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)
