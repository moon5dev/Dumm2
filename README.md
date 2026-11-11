# Dumm2

게시판, 모의 ERP, mini-MES를 실습하는 웹 개발 예제입니다. React + TypeScript 화면과 Spring Boot 백엔드가 REST API로 연결됩니다. React Router의 `BrowserRouter`가 `/board`, `/erp`, `/mes` 화면 사이의 이동을 관리합니다. 단독 실행은 H2를 사용하고, Compose 실습은 PostgreSQL과 Flyway를 사용합니다.

처음에는 아래 화면 실습부터 따라가세요. 한 건을 완료하고 ERP를 잠시 멈춰보면, 생산실적 저장과 ERP 전송이 각각 무엇인지 확인할 수 있습니다. 실행 환경이 없을 때는 [온보딩](docs/onboarding.md)에서 코드와 테스트를 따라갑니다.

## 첫 화면 실습

1. [앱 모니터링](#앱-모니터링)의 절차로 루트 `.env`에 DB 비밀번호와 데모 로그인 비밀번호를 준비하고 `docker compose up --build -d`를 실행합니다.
2. `docker compose ps`에서 `postgres`의 `healthy`와 `nginx`·`app`·`erp-sender`의 `Up`을 확인합니다. 브라우저에서 모의 ERP 화면을 열고 `demo`로 로그인합니다. [모의 ERP](http://127.0.0.1:8080/erp/orders)
3. 모의 ERP에서 DM-100 100개를 **MES로 전송**합니다. **MES 작업지시 열기**를 눌러 토크 `0.320`으로 **실적 등록**합니다. ERP에서 **새 주문번호**로 같은 품목 100개를 보내고, 이번에는 `0.200`으로 완료해 양품·불량을 비교합니다. [버튼과 예상 결과](docs/production-lab.md#정상-흐름을-화면에서-확인하기)
4. 두 건 모두 **ERP 전송 완료**가 된 뒤, ERP 실적 수신기인 `wiremock`을 멈추고 새 작업을 완료합니다. **작업지시 완료 · ERP 실패**를 확인하고 수신기를 복구해 같은 실적을 재전송합니다. [ERP 실패와 복구](docs/production-lab.md#2-erp-실패와-복구)

ERP 실적 수신기는 첫 발송에 한 번 503을 반환한 뒤 정상 응답합니다. 앱이 자동 재시도하므로 평소에는 **ERP 전송 완료**가 됩니다. 실패 상태를 관찰하려면 4번처럼 장애를 직접 만들어야 합니다.

## 문제로 찾아보기

먼저 어떤 상황에서 문제가 생기는지 읽고, 설계 선택의 근거를 코드와 실패 테스트에서 확인합니다.

| 이런 상황이라면 | 볼 곳 |
|---|---|
| ERP가 같은 생산오더를 다시 보내거나 접수 후 관리계획서가 바뀌었다 | [ERP 생산오더로 MES 작업지시 열기](docs/lessons/07-erp-order-intake.md) |
| 배포나 DB 장애 중 앱이 요청을 받는지, 기존 실적은 복구되는지 확인하고 싶다 | [Kubernetes에서 한 건의 생산오더를 운영하기](docs/lessons/08-kubernetes-delivery.md) |
| 완료 버튼을 두 번 눌렀거나 ERP 응답이 끊겼다 | [실적 중복 처리와 ERP 재전송](docs/lessons/01-completion-and-outbox.md) |
| Grafana에서 응답 시간 지연을 찾았고, 개별 요청을 따라가고 싶다 | [Tempo 추적 실습](docs/production-lab.md#3-grafana에서-요청-따라가기) |
| 데이터가 늘어난 뒤 조회가 느려졌다 | [p95부터 SQL 실행계획까지](docs/lessons/02-reading-a-slow-query.md) |
| 야간에 끝낸 작업의 실적일이나 ERP 미전송 수치가 헷갈린다 | [일일 생산실적표와 자정 경계](docs/lessons/03-daily-production-report.md) |
| 작업지시를 정렬했는데 현재 페이지 안에서만 순서가 바뀐다 | [MES 그리드와 서버 페이지 처리](docs/lessons/04-mes-grid.md) |
| 상세를 보고 뒤로 갔을 때 조회 조건을 다시 입력해야 한다 | [React Router와 URL에 남기는 검색 조건](docs/lessons/05-react-router.md) |
| 화면은 열리는데 API가 502·504를 반환한다 | [Nginx와 Spring 사이에서 요청 따라가기](docs/lessons/06-nginx.md) |

## 실행

아래 두 터미널 실행은 프론트를 수정할 때 쓰는 개발 환경입니다. Docker로 첫 수업을 진행한다면 [앱 모니터링](#앱-모니터링) 절차를 사용합니다.

| 실행 방식 | 브라우저 주소 | 화면과 API |
|---|---|---|
| Docker Compose | `http://127.0.0.1:8080` | Nginx가 React 화면을 제공합니다. 생산오더 전송은 `erp-sender`를 거쳐 Spring Boot로 들어가고, 나머지 API는 Spring Boot에 직접 연결됩니다. |
| Kubernetes 실습 | `http://127.0.0.1:8080` | 로컬 kind 클러스터에서 같은 앱을 실행하고 `port-forward`로 Nginx에 접속합니다. |
| `bootRun`과 `npm run dev` | `http://localhost:5173` | Vite가 화면을 제공하고 API 요청을 8080의 Spring Boot로 전달합니다. 기본 단독 실행은 H2를 사용합니다. |

JDK 17과 Node.js 22.12 이상을 사용합니다. 아래 명령은 저장소 루트에서 실행합니다. macOS에서 기본 Java가 다르면 먼저 `export JAVA_HOME="$(/usr/libexec/java_home -v 17)"`을 실행합니다.

개발할 때는 터미널 두 개를 열고 실행합니다.

```bash
# 터미널 1
cd backend
./gradlew bootRun
```

```bash
# 터미널 2
cd frontend
npm ci
npm run dev
```

브라우저에서 [http://localhost:5173](http://localhost:5173)을 엽니다. Vite가 `/api` 요청을 Spring Boot의 8080 포트로 전달합니다. 단독 실행은 기본적으로 읽기 전용입니다. 글을 쓰거나 실적을 등록하려면 백엔드 실행 환경에 `DUMM2_DEMO_PASSWORD`를 설정하고 `demo`로 로그인합니다.

프론트 빌드를 포함한 JAR 하나로 실행할 수도 있습니다.

```bash
(cd frontend && npm ci && npm run build)
(cd backend && ./gradlew test bootJar && java -jar build/libs/dumm2-1.0.0.jar)
```

JAR 실행 후에는 [http://127.0.0.1:8080](http://127.0.0.1:8080)을 엽니다. 위 명령 기준 DB는 `backend/data/dumm2.mv.db`에 남습니다.

## Kubernetes 실습

Docker·kind·kubectl을 준비한 뒤 저장소 루트에서 아래 명령을 실행합니다. Windows에서는 Docker Desktop과 WSL 2를 사용합니다.

```bash
bash deploy/k8s/up.sh
kubectl --kubeconfig .env.kind/kubeconfig -n dumm2 port-forward svc/nginx 8080:80
```

[모의 ERP](http://127.0.0.1:8080/erp/orders)에서 `demo`와 `.env.kind/demo-password` 파일의 값으로 로그인합니다. 실습 전용 kubeconfig와 비밀번호는 `.env.kind/`에 생성되고 Git에서 제외됩니다. 앱, PostgreSQL, ERP 시뮬레이터와 관측 도구가 별도 Pod에서 실행됩니다. 첫 주문을 완료한 뒤 DB 중단·경보·복구, 잘못된 이미지 롤백, 백업 복원 순서로 실습합니다. [Kubernetes 수업](docs/lessons/08-kubernetes-delivery.md)

## 앱 모니터링

Docker Compose로 Nginx, Spring Boot, PostgreSQL, 모의 ERP(`erp-sender`와 `wiremock`), Prometheus, Grafana, Tempo를 함께 실행합니다. 처음에는 저장소 루트에 로컬 비밀번호를 생성합니다. `.env`는 Git과 Docker 빌드 컨텍스트에서 제외되며, 실행할 때만 필요한 컨테이너에 secret 파일로 전달됩니다.

아래 생성 명령은 Bash 기준입니다. Windows에서는 Git Bash에서 실행하거나, 루트 `.env`에 `DUMM2_DB_PASSWORD`와 `DUMM2_DEMO_PASSWORD`를 서로 다른 비밀번호로 직접 설정합니다.

```bash
if [ ! -e .env ]; then
  (umask 077
   set -o noclobber
   db_password=$(openssl rand -hex 24)
   demo_password=$(openssl rand -hex 24)
   printf 'DUMM2_DB_PASSWORD=%s\nDUMM2_DEMO_PASSWORD=%s\n' "$db_password" "$demo_password" > .env)
fi
```

```bash
docker compose up --build -d
```

아이디는 `demo`이고 비밀번호는 로컬 `.env`의 `DUMM2_DEMO_PASSWORD` 값입니다. 읽기 전용으로 실행하려면 `DUMM2_DEMO_PASSWORD=`처럼 키를 두고 값을 비웁니다. 기존 PostgreSQL 볼륨의 비밀번호를 바꿀 때는 [로컬 비밀번호 교체](docs/production-lab.md#로컬-비밀번호-교체)를 따릅니다.

| 시작할 때 보이는 상태 | 확인할 곳 |
|---|---|
| WireMock 등은 실행됐는데 `app`이 뜨지 않는다 | `docker compose ps -a app postgres`와 `docker compose logs --tail=60 app postgres`를 확인합니다. 앱은 PostgreSQL의 healthy 상태를 기다립니다. |
| PostgreSQL이 비밀번호 오류로 시작에 실패한다 | `.env`의 `DUMM2_DB_PASSWORD`를 확인합니다. 기존 DB 볼륨을 쓰면 처음 설정한 DB 계정 비밀번호와 맞춰야 합니다. |
| 화면에 **읽기 전용**이 뜬다 | 앱이 데모 비밀번호 없이 실행된 상태입니다. `.env`에 `DUMM2_DEMO_PASSWORD` 값을 넣고 `docker compose up -d --no-deps --force-recreate app`을 실행한 뒤 새로고침합니다. |
| 8080 포트가 이미 사용 중이라고 나온다 | 로컬 `bootRun`이 켜져 있는지 확인하고 해당 터미널에서 종료한 뒤 `docker compose up -d nginx`를 다시 실행합니다. |
| 화면은 열리지만 API 요청이 502·504를 반환한다 | `docker compose ps -a nginx app postgres`와 `docker compose logs --tail=60 nginx app`에서 Spring이 API를 받을 준비가 됐는지 확인합니다. |
| ERP 생산오더 전송에서 502·504가 발생한다 | `docker compose ps -a erp-sender app`을 확인합니다. 복구 후에는 폼에 남아 있는 같은 주문번호로 다시 전송합니다. |

- [Dumm2](http://127.0.0.1:8080)에서 게시판과 mini-MES의 관리계획서·런시트를 열어 요청을 발생시킵니다.
- [Grafana 대시보드](http://127.0.0.1:3000/d/dumm2-board/dumm2)에서 앱 전체의 요청량, p95 응답 시간, 4xx·5xx를 확인합니다. 상단 **HTTP 범위**에서 게시판 또는 mini-MES만 볼 수 있습니다. JVM 힙과 DB 커넥션은 앱 공용 지표이고, 첨부파일 전송량은 게시판 지표로 별도 표시합니다.
- [Prometheus 경보](http://127.0.0.1:9090/alerts)에서 메트릭 수집 중단과 앱 전체의 5xx 비율 규칙을 확인합니다.

Grafana의 전체 HTTP 범위는 Spring Boot에 도달한 요청을 집계합니다. Nginx의 정적 파일 응답과 프록시 오류는 `docker compose logs nginx`에서 확인합니다. Prometheus는 Spring의 Actuator 메트릭을 5초마다 수집합니다.

장애를 연습하려면 `docker compose stop app`으로 앱을 멈춥니다. 약 30~40초 뒤 Prometheus의 `Dumm2ScrapeDown` 경보가 Firing 상태가 됩니다. `docker compose start app`으로 앱을 복구하면 다음 수집과 규칙 평가 후 경보가 해제됩니다.

브라우저 포트는 `127.0.0.1`에 열리고 메트릭과 트레이스 수집 포트는 Compose 네트워크에서만 접근할 수 있습니다. 게시판과 MES의 조회 API, Grafana 대시보드, WireMock 관리 화면은 로컬 실습용입니다. 앱을 프록시나 터널로 공유하면 해당 포트의 조회 API와 도구도 접근 가능해집니다.

PostgreSQL 데이터와 최근 7일 메트릭은 Docker 볼륨에 저장합니다. 기존 H2 데이터는 단독 실행의 `backend/data/` 또는 예전 Compose 볼륨 `dumm2_app-data`에서 별도로 관리됩니다. 중지하려면 `docker compose down`을 실행합니다.

설정은 [Spring Boot 메트릭 프로필](backend/src/main/resources/application-observability.yaml), [Prometheus 수집 설정](observability/prometheus/prometheus.yml), [경보 규칙](observability/prometheus/alerts.yml), [Grafana 대시보드](observability/grafana/dashboards/dumm2.json)에 있습니다.

## 구현 찾아보기

| 기능 | 따라갈 코드 |
|---|---|
| 글 등록, 제목 검색, 페이지 이동, 수정·삭제 | [게시판 화면](frontend/src/board/Board.tsx) → [REST 컨트롤러](backend/src/main/java/dev/moon5/dumm2/board/PostController.java) → [서비스](backend/src/main/java/dev/moon5/dumm2/board/PostService.java) |
| 세션 로그인과 CSRF | [React 요청 코드](frontend/src/api.ts) → [Spring Security 설정](backend/src/main/java/dev/moon5/dumm2/auth/SecurityConfig.java) |
| 화면 경로, 상세 주소, URL 검색 조건 | [라우트와 공통 레이아웃](frontend/src/main.tsx) · [게시판 검색](frontend/src/board/Board.tsx) · [일일 실적표 조회](frontend/src/mes/DailyProductionReport.tsx) |
| Nginx의 React 파일 제공과 API 프록시 | [Nginx 설정](nginx/default.conf.template) · [이미지 빌드](Dockerfile) · [실습](docs/lessons/06-nginx.md) |
| Kubernetes 배포, 앱 준비 상태, PostgreSQL PVC | [Kustomize](deploy/k8s/kustomization.yaml) · [앱](deploy/k8s/app.yaml) · [DB](deploy/k8s/postgres.yaml) · [CI](.github/workflows/kubernetes.yml) |
| 첨부파일 저장과 다운로드 | [첨부 엔티티](backend/src/main/java/dev/moon5/dumm2/board/Attachment.java) · [첨부파일 통합 테스트](backend/src/test/java/dev/moon5/dumm2/board/BoardFlowTest.java) |
| 공용 라우팅과 품목별 관리계획서 | [초기 데이터](backend/src/main/java/dev/moon5/dumm2/mes/MesSeed.java) · [관리계획서 규칙](backend/src/main/java/dev/moon5/dumm2/mes/ControlPlan.java) |
| 승인된 계획의 런시트 조회와 A4 인쇄 | [런시트 조합](backend/src/main/java/dev/moon5/dumm2/mes/MesService.java) → [MES 화면](frontend/src/mes/Mes.tsx) |
| ERP 생산오더 접수와 중복 방지 | [모의 ERP 화면](frontend/src/erp/ErpOrders.tsx) → [ERP 송신기](integration/erp-sender/server.mjs) → [MES 수신 API](backend/src/main/java/dev/moon5/dumm2/mes/ErpOrderController.java) |
| 작업지시 조회와 중복 완료 처리 | [작업지시 화면](frontend/src/mes/WorkOrders.tsx) → [트랜잭션](backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java) → [PostgreSQL 통합 테스트](backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java) |
| ERP 타임아웃, 재시도와 수동 재전송 | [Outbox 저장·회수](backend/src/main/java/dev/moon5/dumm2/mes/ErpOutbox.java) · [ERP 발송](backend/src/main/java/dev/moon5/dumm2/mes/ErpPublisher.java) |
| 완료일·품목별 생산실적, 원본 작업지시와 A4/PDF 출력 | [실적표 화면](frontend/src/mes/DailyProductionReport.tsx) → [집계와 원본 조회](backend/src/main/java/dev/moon5/dumm2/mes/DailyProductionReports.java) → [경계값 테스트](backend/src/test/java/dev/moon5/dumm2/mes/DailyProductionReportTest.java) |
| 라이트·다크와 강조색 설정 유지 | [테마 메뉴](frontend/src/ThemeMenu.tsx) · [CSS 변수](frontend/src/styles.css) |
| 관리계획서 검색과 작업지시 서버 정렬·페이지 이동 | [TanStack Table 공용 그리드](frontend/src/mes/MesGrid.tsx) → [작업지시 페이지 조회](backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java) → [52건 통합 테스트](backend/src/test/java/dev/moon5/dumm2/mes/WorkOrderGridTest.java) |

### 첨부파일 흐름

1. 로그인한 사용자가 글 작성 폼에서 파일을 고릅니다. 브라우저는 제목, 본문, `files`를 하나의 `multipart/form-data` 요청으로 보냅니다.
2. 서버는 요청을 검증하고, 파일의 원래 이름과 크기, 바이너리 데이터를 글과 같은 트랜잭션으로 저장합니다. 최대 5개, 파일당 5MB입니다.
3. 글 상세에는 파일 ID, 이름, 크기가 표시됩니다. 다운로드 요청에서만 해당 글에 속한 파일의 바이트를 읽고 `Content-Disposition: attachment`로 내려줍니다.
4. 글 수정은 제목과 본문에 적용됩니다. 글을 삭제하면 첨부 데이터도 함께 삭제됩니다.

### MES 흐름

`DM-100`과 `DM-200`은 같은 `RT-FAN` 라우팅을 공유합니다. 각 품목의 관리계획서는 토크나 회전수처럼 품목마다 다른 기준을 보유합니다. 런시트는 승인된 관리계획서의 항목을 라우팅 순서대로 펼쳐서 만들며, 화면의 **인쇄** 버튼으로 A4에 출력할 수 있습니다.

ERP는 주문번호·품목·수량을 보내고, MES는 최신 승인 관리계획서의 검사 기준을 고정해 작업지시를 엽니다. 작업자는 지시 상세에서 토크를 입력합니다. 이 예제는 대표 측정값 하나로 지시 수량 전체를 판정합니다. 실적과 ERP 발송 건은 함께 커밋되며, 발송 데이터에 원래 ERP 주문번호를 실어 보냅니다. [모의 ERP](http://127.0.0.1:8080/erp/orders) · [작업지시·실적](http://127.0.0.1:8080/mes/orders)

PostgreSQL 마이그레이션, ERP 실패·복구, Tempo 추적, 5만 건 조회 부하, CI와 이미지 롤백은 [실습 순서](docs/production-lab.md)를 따라 실행할 수 있습니다.

**mini-MES → 일일 생산실적표**에서 한국 시간의 완료일과 품목을 선택하면 생산·양품·불량·수율과 현재 ERP 미전송 건수를 봅니다. 지표와 품목명을 눌러 원본 작업지시를 확인하고 **인쇄 / PDF**로 전체 집계를 출력합니다. [집계 기준과 실습](docs/lessons/03-daily-production-report.md)

상단 **테마**에서 라이트·다크와 네 가지 강조색을 고를 수 있습니다. 설정은 현재 브라우저에 저장됩니다. 인쇄에는 밝은 종이용 스타일이 적용됩니다.

## 1년 실습 순서

지금 실행할 수 있는 작업지시·실적과 ERP 재전송부터 따라가고, LOT·재고·설비 수집·장애 복구를 월별로 실습합니다. [Dumm2 1년 실습 로드맵](docs/roadmap.md)
