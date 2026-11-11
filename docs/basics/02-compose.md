# Docker Compose: 여러 컨테이너를 한 번에

> 처음 보는 사람을 위한 기초 문서다. [Docker 기초](01-docker.md)를 먼저 읽는다. 다 읽고 나면 [`compose.yaml`](../../compose.yaml)의 각 줄이 무엇을 하는지 설명하고, 스택을 띄우고, 로그와 DB를 들여다보고, 데이터를 지우지 않고 내릴 수 있다.

## 왜 필요한가

Dumm2는 컨테이너 여덟 개로 돌아간다. Nginx, MES 앱, PostgreSQL, ERP 송신기, ERP 수신기(WireMock), Prometheus, Grafana, Tempo다. 이것들을 `docker run`으로 하나씩 띄우면 이런 일을 사람이 다 챙겨야 한다. 순서를 맞추고, 서로 이름으로 찾게 네트워크를 묶고, 비밀번호를 넘기고, DB 파일을 남겨야 한다.

Compose는 이 모든 것을 `compose.yaml` 한 파일에 적고, `docker compose up` 한 줄로 띄운다. 공장으로 치면 설비 배치도와 가동 순서를 한 장에 적어 두는 것이다.

## 핵심 개념

| 개념 | 한 줄 설명 |
|---|---|
| 서비스 | `compose.yaml`의 `services:` 아래 항목 하나. 보통 컨테이너 하나가 된다 |
| 프로젝트 | 한 `compose.yaml`로 띄운 묶음. Dumm2는 파일 첫 줄의 `name: dumm2`가 프로젝트 이름이다. 컨테이너는 `dumm2-app-1`, 볼륨은 `dumm2_postgres-data`처럼 이 이름이 앞에 붙는다 |
| 네트워크 | 같은 프로젝트의 서비스는 서로 **서비스 이름**으로 찾는다. 앱은 DB를 `postgres:5432`로 부른다 |
| 볼륨 | 컨테이너를 지워도 남는 저장 공간 |
| `.env` | `compose.yaml`과 같은 폴더의 `.env`를 Compose가 자동으로 읽는다. Dumm2는 여기에 비밀번호를 둔다 |

## Dumm2에서 보기: compose.yaml

### 무엇이 밖으로 열려 있나

```yaml
  nginx:
    ports:
      - "127.0.0.1:8080:80"
```

`ports`가 있는 서비스만 내 PC에서 접속할 수 있다. Dumm2에서는 Nginx(8080), WireMock 관리 화면(8089), Prometheus(9090), Grafana(3000)만 열려 있다. **앱과 PostgreSQL에는 `ports`가 없다.** 브라우저는 반드시 Nginx를 거쳐 앱에 가고, DB에는 Compose 네트워크 안에서만 닿는다. 모든 포트에 `127.0.0.1:`이 붙어 있어 같은 와이파이의 다른 PC에서는 접속할 수 없다.

### 이미지를 어디서 가져오나

```yaml
  app:
    build:
      context: .
      target: app
    image: ${DUMM2_IMAGE:-dumm2-app:local}
```

- `build`가 있으면 저장소의 [Dockerfile](../../Dockerfile)에서 `app` 단계를 빌드한다.
- `image`는 빌드한 결과에 붙일 이름이다. `${DUMM2_IMAGE:-dumm2-app:local}`은 "환경변수 `DUMM2_IMAGE`가 있으면 그 값, 없으면 `dumm2-app:local`"이라는 뜻이다. [롤백 실습](../production-lab.md#5-ci와-이미지-롤백)에서 이 변수로 이전 이미지를 고른다.
- `postgres:17-alpine`처럼 `image`만 있는 서비스는 Docker Hub에서 공식 이미지를 내려받는다.

### 순서와 준비 상태

```yaml
  app:
    depends_on:
      postgres:
        condition: service_healthy

  postgres:
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U dumm2 -d dumm2"]
      interval: 2s
```

- PostgreSQL은 2초마다 `pg_isready`로 스스로 준비됐는지 확인한다(헬스체크). `docker compose ps`에 `(healthy)`로 보인다.
- 앱은 DB가 healthy가 된 뒤에 시작한다. DB 없이 앱이 먼저 떠서 실패하는 것을 막는다.
- Nginx의 `depends_on: [app]`에는 조건이 없다. 앱 컨테이너가 **시작만** 하면 Nginx도 시작한다. 그래서 처음 몇 초 동안은 화면은 열려도 API가 502·504를 낼 수 있다.

### 비밀번호를 넘기는 방법

```yaml
  app:
    environment:
      SPRING_CONFIG_IMPORT: configtree:/run/secrets/
    secrets:
      - source: db_password
        target: DUMM2_DB_PASSWORD

secrets:
  db_password:
    environment: DUMM2_DB_PASSWORD
```

1. Compose가 `.env`에서 `DUMM2_DB_PASSWORD`를 읽는다.
2. 그 값을 앱 컨테이너 안의 **파일** `/run/secrets/DUMM2_DB_PASSWORD`로 넣는다.
3. Spring Boot는 `configtree:`로 그 폴더의 파일 이름을 설정 키, 내용을 값으로 읽는다.

환경변수로 직접 넣으면 `docker inspect`나 프로세스 목록에 비밀번호가 보일 수 있다. 파일로 넣으면 그 노출이 줄어든다. 자세한 이유는 [웹 보안 기초](04-web-security.md)에 있다.

### 데이터를 남기는 곳

```yaml
  postgres:
    volumes:
      - postgres-data:/var/lib/postgresql/data
  prometheus:
    volumes:
      - ./observability/prometheus:/etc/prometheus:ro
      - prometheus-data:/prometheus
```

- `postgres-data:/var/lib/...`는 **이름 있는 볼륨**이다. Docker가 관리하는 저장소를 컨테이너 안 경로에 붙인다. 컨테이너를 지워도 DB 파일이 남는다.
- `./observability/prometheus:/etc/prometheus:ro`는 **저장소 폴더를 그대로 붙인 것**(바인드 마운트)이다. 설정 파일을 고치면 컨테이너가 바로 본다. `:ro`는 읽기 전용이라는 뜻이다.

### 평소에는 안 뜨는 서비스

```yaml
  k6:
    profiles: [load]
```

`profiles`가 있는 서비스는 `--profile load`를 줄 때만 쓴다. 부하 테스트 도구 k6가 그렇다. [조회 부하 실습](../production-lab.md#4-조회-부하와-sql-계획)

## 직접 해보기

저장소 루트에서 실행한다. `.env`가 없으면 먼저 [README의 앱 모니터링](../../README.md#앱-모니터링) 절차로 만든다.

**1. 띄운다.** `--build`는 코드를 이미지로 다시 굽고, `-d`는 뒤에서 실행한다. 첫 실행은 몇 분 걸린다.

```bash
docker compose up --build -d
docker compose ps
```

정상이면 이렇게 보인다(시간과 순서는 다를 수 있다).

```text
SERVICE      STATE     STATUS                   PORTS
app          running   Up 4 seconds
erp-sender   running   Up 6 seconds
grafana      running   Up 6 seconds             127.0.0.1:3000->3000/tcp
nginx        running   Up 4 seconds             127.0.0.1:8080->80/tcp
postgres     running   Up 6 seconds (healthy)   5432/tcp
prometheus   running   Up 6 seconds             127.0.0.1:9090->9090/tcp
tempo        running   Up 6 seconds
wiremock     running   Up 6 seconds (healthy)   127.0.0.1:8089->8080/tcp
```

`postgres`의 `5432/tcp`에는 `127.0.0.1:` 연결이 없다. 컨테이너 안에서만 열린 포트라는 뜻이다.

**2. 로그를 본다.** 앱 로그는 한 줄에 JSON 하나다. [jq](https://github.com/jqlang/jq)로 필요한 칸만 고른다.

```bash
docker compose logs --tail=20 app
docker compose logs --no-log-prefix app | jq -R -c 'fromjson? | {level: .log.level, message}' | grep Started
```

두 번째 명령은 `{"level":"INFO","message":"Started Dumm2Application in 2.805 seconds ..."}`처럼 앱이 뜬 줄을 보여 준다.

**3. 컨테이너 안에서 명령을 실행한다.** DB 포트는 밖에 열려 있지 않으므로, DB 컨테이너 안의 `psql`을 쓴다.

```bash
docker compose exec postgres psql -U dumm2 -d dumm2 -c '\dt'
docker compose exec app ls /run/secrets
```

첫 명령은 `work_order`, `production_result`, `erp_outbox`, `flyway_schema_history` 등 10개 테이블을 보여 준다. 두 번째는 비밀번호 **파일 이름** `DUMM2_DB_PASSWORD`, `DUMM2_DEMO_PASSWORD`를 보여 준다. 내용은 출력하지 않는다.

**4. 하나만 멈췄다 켠다.**

```bash
docker compose stop app
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/mes/orders
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/api/mes/control-plans
docker compose start app
```

앱이 멈춘 동안 화면 주소는 `200`, API는 `504`(또는 `502`)다. 화면 파일은 Nginx가 직접 주고, API는 앱에 넘겨야 하기 때문이다. `start` 후 몇 초 지나면 API도 `200`으로 돌아온다. 이 상황이 [5xx·수집 중단 런북](../runbooks/dumm2-scrape-down.md)의 출발점이다.

**5. 내린다.**

```bash
docker compose down
```

컨테이너와 네트워크는 지워지고 **볼륨은 남는다.** 다시 `up` 하면 실적이 그대로 있다.

## 자주 막히는 곳

- **`docker compose down --volumes`는 DB를 지운다.** 볼륨까지 지우라는 뜻이다. 실습 데이터를 처음부터 다시 만들 때만 쓴다.
- **코드를 고쳤는데 화면이나 API가 그대로다.** `up -d`만 하면 기존 이미지를 쓴다. `up --build -d`로 다시 굽는다.
- **앱 안에서 `localhost:5432`로 DB를 찾는다.** 컨테이너의 `localhost`는 자기 자신이다. 다른 서비스는 서비스 이름(`postgres`)으로 찾는다. 그래서 설정이 `jdbc:postgresql://postgres:5432/dumm2`이다.
- **PostgreSQL이 비밀번호 오류로 뜨지 않는다.** PostgreSQL은 **빈 볼륨을 처음 만들 때만** 비밀번호를 설정한다. `.env`의 값을 나중에 바꾸면 기존 볼륨과 어긋난다. [로컬 비밀번호 교체](../production-lab.md#로컬-비밀번호-교체)를 따른다.
- **`.env`가 Git에 올라가지 않았는지 걱정된다.** `git check-ignore .env`가 `.env`를 출력하면 Git이 무시하고 있는 것이다.

## 확인 질문

**1.** DB 도구로 `127.0.0.1:5432`에 접속하려고 했는데 안 된다. 왜이고, 대신 어떻게 데이터를 보나?

<details>
<summary>풀이</summary>

`postgres` 서비스에는 `ports`가 없어서 내 PC로 열려 있지 않다. 일부러 막아 둔 것이다. 대신 `docker compose exec postgres psql -U dumm2 -d dumm2`로 컨테이너 안에서 접속한다. 꼭 밖에서 접속해야 한다면 `ports: ["127.0.0.1:5432:5432"]`를 로컬에서만 추가하되, 저장소에는 올리지 않는다.

</details>

**2.** `docker compose down` 후 `up -d`를 하면 어제 등록한 실적이 남아 있을까? `down --volumes` 뒤라면?

<details>
<summary>풀이</summary>

`down`만 했다면 남아 있다. DB 파일이 이름 있는 볼륨 `dumm2_postgres-data`에 있기 때문이다. `down --volumes`는 그 볼륨까지 지우므로 실적이 사라지고, 다음 `up`에서 Flyway가 빈 DB에 V1부터 다시 만든다.

</details>

**3.** 앱이 뜨기 전에 PostgreSQL이 준비되기를 기다리는 설정은 어디에 있고, 없으면 어떻게 될까?

<details>
<summary>풀이</summary>

`app`의 `depends_on.postgres.condition: service_healthy`와 `postgres`의 `healthcheck`다. 없으면 앱이 DB보다 먼저 떠서 Flyway가 연결에 실패하고, 앱 컨테이너가 종료될 수 있다.

</details>

이전: [Docker 기초](01-docker.md) · 다음: [React 기초](03-react.md)
