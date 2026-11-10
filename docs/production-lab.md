# Dumm2 작업지시·실적 실습

## 1. 시작과 검사

README의 [앱 모니터링](../README.md#앱-모니터링) 절차로 로컬 비밀번호를 만들고 `docker compose up --build -d`를 실행합니다. [작업지시·실적](http://127.0.0.1:8080/#/mes/orders)을 열고 `demo`와 `.env`의 `DUMM2_DEMO_PASSWORD` 값으로 로그인합니다. DM-100 Rev. 1로 100개를 발행한 뒤 `0.320` N·m를 등록하면 양품 100개가 기록됩니다.

작업지시는 발행 시점의 관리계획서 ID와 리비전, 토크 하한·상한을 보관합니다. 완료 트랜잭션이 작업지시 행을 잠그고 실적과 Outbox를 같이 저장합니다. 같은 작업지시에 같은 요청 ID와 토크가 들어오면 기존 실적을 반환합니다. 완료 후 값이나 요청 ID가 달라지면 409를 반환합니다.

```bash
cd backend
./gradlew test postgresTest
```

`test`는 H2로 빠르게 실행합니다. `postgresTest`는 Docker에서 별도 PostgreSQL을 띄우고 V1 데이터 보존, 동시 완료, PostgreSQL 첨부파일, ERP 타임아웃 및 재전송을 검사합니다.

Compose는 새 PostgreSQL 볼륨을 사용합니다. 예전 H2 볼륨이 있으면 기존 앱이나 아래 명령으로 별도 확인할 수 있습니다. Docker Desktop의 기존 H2 앱이 같은 볼륨을 사용하는 경우에는 먼저 해당 앱을 중지합니다.

```bash
docker run --rm -p 127.0.0.1:8081:8080 \
  -e SERVER_ADDRESS=0.0.0.0 -v dumm2_app-data:/app/data dumm2-app:local
```

### 로컬 비밀번호 교체

PostgreSQL 이미지는 빈 볼륨을 처음 초기화할 때 환경변수의 비밀번호를 적용합니다. 이미 만든 볼륨에서는 DB 계정 비밀번호도 함께 교체해야 합니다. `.env`의 `DUMM2_DB_PASSWORD`를 새 값으로 갱신하고, 아래 명령으로 같은 값을 두 번 입력한 뒤 컨테이너를 재시작합니다.

```bash
docker compose exec postgres psql -U dumm2 -d dumm2 -c '\password dumm2'
docker compose up -d --force-recreate postgres app
```

Compose는 로컬 값을 필요한 서비스에 파일로 마운트합니다. Spring Boot는 `configtree:`로, PostgreSQL 이미지는 `POSTGRES_PASSWORD_FILE`로 읽습니다. 설정을 확인할 때는 `docker compose config --quiet`를 사용하고, `.env`가 Git에서 제외되는지는 `git check-ignore .env`로 확인합니다. 저장소에 실제 비밀번호가 들어갔다면 먼저 해당 계정의 값을 교체합니다. [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/) · [GitHub의 비밀 노출 대응](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)

## 2. ERP 실패와 복구

기본 WireMock은 첫 발송에 503을 반환하고 다음 발송부터 202를 반환합니다. 발송 작업은 DB에서 먼저 전송권을 얻은 뒤 HTTP 요청을 보냅니다. 잠금 만료 후 다른 작업이 전송권을 가져갈 수 있고, 예전 전송의 응답이 도착해도 새 전송 상태를 덮어쓰지 못합니다. 모든 재시도는 같은 `Idempotency-Key`를 보냅니다. 실제 ERP는 그 키를 기준으로 동일 이벤트를 중복 적용하지 않아야 합니다.

아래 테스트 스텁을 추가한 뒤 새 작업지시를 완료합니다. 3회 실패하면 상세 화면에 **ERP 재전송** 버튼이 나옵니다. 타임아웃을 연습하려면 응답에 `"fixedDelayMilliseconds":3500`을 추가합니다.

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

실행계획은 같은 조회를 인덱스 사용 시와 해당 트랜잭션에서 인덱스 스캔을 비활성화했을 때로 나눠 보여줍니다. k6는 두 품목의 이력 API에서 응답이 50건인지 검사하고, p95 300ms와 실패율 1% 미만을 로컬 실습 기준으로 삼습니다.

## 5. CI와 이미지 롤백

[GitHub Actions](../.github/workflows/ci.yml)는 PR과 main 변경에서 Git 이력의 비밀값 검사, 프론트 빌드, 단위·H2·PostgreSQL 테스트, Compose 기동과 k6 스모크 테스트를 실행합니다. CI의 DB 비밀번호는 매 실행마다 생성합니다.

스키마와 호환되는 앱 이미지 두 개를 태그해두면 같은 Compose 서비스로 배포·롤백을 연습할 수 있습니다. 새 마이그레이션을 적용하기 전에 백업과 이미지 태그를 남기고, 구버전이 현재 스키마와 Flyway 이력을 처리할 수 있는지 별도 DB에서 확인합니다.

```bash
DUMM2_IMAGE=dumm2-app:lab-v1 docker compose build app
DUMM2_IMAGE=dumm2-app:lab-v1 docker compose up -d --no-build app
# 앱 코드를 수정한 뒤 다음 버전을 빌드합니다.
DUMM2_IMAGE=dumm2-app:lab-v2 docker compose build app
DUMM2_IMAGE=dumm2-app:lab-v2 docker compose up -d --no-build app
# 이전 이미지로 복귀합니다.
DUMM2_IMAGE=dumm2-app:lab-v1 docker compose up -d --no-build app
```
