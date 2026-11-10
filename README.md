# Dumm2

게시판과 mini-MES를 한 앱에서 실행하는 웹 개발 예제입니다. React + TypeScript 화면과 Spring Boot 백엔드가 REST API로 연결됩니다. 단독 실행은 H2를 사용하고, Compose 실습은 PostgreSQL과 Flyway를 사용합니다.

처음이라면 [신입 엔지니어 온보딩](docs/onboarding.md)에서 20분 실습 하나를 골라 시작하세요. 회사에서 실행 환경이 없을 때는 코드와 테스트만 읽어도 따라갈 수 있습니다.

## 문제로 찾아보기

먼저 어떤 상황에서 문제가 생기는지 읽고, 설계 선택의 근거를 코드와 실패 테스트에서 확인합니다.

| 이런 상황이라면 | 볼 곳 |
|---|---|
| 완료 버튼을 두 번 눌렀거나 ERP 응답이 끊겼다 | [실적 중복 처리와 ERP 재전송](docs/lessons/01-completion-and-outbox.md) |
| Grafana에서 응답 시간 지연을 찾았고, 개별 요청을 따라가고 싶다 | [Tempo 추적 실습](docs/production-lab.md#3-grafana에서-요청-따라가기) |
| 데이터가 늘어난 뒤 조회가 느려졌다 | [p95부터 SQL 실행계획까지](docs/lessons/02-reading-a-slow-query.md) |
| 야간에 끝낸 작업의 실적일이나 ERP 미전송 수치가 헷갈린다 | [일일 생산실적표와 자정 경계](docs/lessons/03-daily-production-report.md) |
| 작업지시를 정렬했는데 현재 페이지 안에서만 순서가 바뀐다 | [MES 그리드와 서버 페이지 처리](docs/lessons/04-mes-grid.md) |

## 실행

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

## 앱 모니터링

Docker Compose로 앱, PostgreSQL, WireMock ERP, Prometheus, Grafana, Tempo를 함께 실행합니다. 처음에는 저장소 루트에 로컬 비밀번호를 생성합니다. `.env`는 Git과 Docker 빌드 컨텍스트에서 제외되며, 실행할 때만 필요한 컨테이너에 secret 파일로 전달됩니다.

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

- [Dumm2](http://127.0.0.1:8080)에서 게시판과 mini-MES의 관리계획서·런시트를 열어 요청을 발생시킵니다.
- [Grafana 대시보드](http://127.0.0.1:3000/d/dumm2-board/dumm2)에서 앱 전체의 요청량, p95 응답 시간, 4xx·5xx를 확인합니다. 상단 **HTTP 범위**에서 게시판 또는 mini-MES만 볼 수 있습니다. JVM 힙과 DB 커넥션은 앱 공용 지표이고, 첨부파일 전송량은 게시판 지표로 별도 표시합니다.
- [Prometheus 경보](http://127.0.0.1:9090/alerts)에서 메트릭 수집 중단과 앱 전체의 5xx 비율 규칙을 확인합니다.

전체 HTTP 범위에는 프론트엔드와 공용 요청도 포함됩니다. Actuator 요청은 HTTP 집계에서 제외하며, Prometheus는 5초마다 메트릭을 수집합니다.

장애를 연습하려면 `docker compose stop app`으로 앱을 멈춥니다. 약 30~40초 뒤 Prometheus의 `Dumm2ScrapeDown` 경보가 Firing 상태가 됩니다. `docker compose start app`으로 앱을 복구하면 다음 수집과 규칙 평가 후 경보가 해제됩니다.

브라우저 포트는 `127.0.0.1`에 열리고 메트릭과 트레이스 수집 포트는 Compose 네트워크에서만 접근할 수 있습니다. 게시판과 MES의 조회 API, Grafana 대시보드, WireMock 관리 화면은 로컬 실습용입니다. 앱을 프록시나 터널로 공유하면 해당 포트의 조회 API와 도구도 접근 가능해집니다.

PostgreSQL 데이터와 최근 7일 메트릭은 Docker 볼륨에 저장합니다. 기존 H2 데이터는 단독 실행의 `backend/data/` 또는 예전 Compose 볼륨 `dumm2_app-data`에서 별도로 관리됩니다. 중지하려면 `docker compose down`을 실행합니다.

설정은 [Spring Boot 메트릭 프로필](backend/src/main/resources/application-observability.yaml), [Prometheus 수집 설정](observability/prometheus/prometheus.yml), [경보 규칙](observability/prometheus/alerts.yml), [Grafana 대시보드](observability/grafana/dashboards/dumm2.json)에 있습니다.

## 구현 찾아보기

| 기능 | 따라갈 코드 |
|---|---|
| 글 등록, 제목 검색, 페이지 이동, 수정·삭제 | [게시판 화면](frontend/src/board/Board.tsx) → [REST 컨트롤러](backend/src/main/java/dev/moon5/dumm2/board/PostController.java) → [서비스](backend/src/main/java/dev/moon5/dumm2/board/PostService.java) |
| 세션 로그인과 CSRF | [React 요청 코드](frontend/src/api.ts) → [Spring Security 설정](backend/src/main/java/dev/moon5/dumm2/auth/SecurityConfig.java) |
| 첨부파일 저장과 다운로드 | [첨부 엔티티](backend/src/main/java/dev/moon5/dumm2/board/Attachment.java) · [첨부파일 통합 테스트](backend/src/test/java/dev/moon5/dumm2/board/BoardFlowTest.java) |
| 공용 라우팅과 품목별 관리계획서 | [초기 데이터](backend/src/main/java/dev/moon5/dumm2/mes/MesSeed.java) · [관리계획서 규칙](backend/src/main/java/dev/moon5/dumm2/mes/ControlPlan.java) |
| 승인된 계획의 런시트 조회와 A4 인쇄 | [런시트 조합](backend/src/main/java/dev/moon5/dumm2/mes/MesService.java) → [MES 화면](frontend/src/mes/Mes.tsx) |
| 작업지시 발행과 중복 완료 처리 | [작업지시 화면](frontend/src/mes/WorkOrders.tsx) → [트랜잭션](backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java) → [PostgreSQL 통합 테스트](backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java) |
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

[작업지시·실적](http://127.0.0.1:8080/#/mes/orders)에서 승인된 계획을 골라 발행하고, 체결 토크를 등록하면 발행 당시 기준으로 판정합니다. 이 예제는 한 지시의 전체 수량을 대표 측정값 하나로 판정합니다. 실적과 ERP 발송 건은 함께 커밋되며, 완료 요청의 재시도와 ERP 발송의 재시도는 각각 같은 키를 사용합니다.

PostgreSQL 마이그레이션, ERP 실패·복구, Tempo 추적, 5만 건 조회 부하, CI와 이미지 롤백은 [실습 순서](docs/production-lab.md)를 따라 실행할 수 있습니다.

**mini-MES → 일일 생산실적표**에서 한국 시간의 완료일과 품목을 선택하면 생산·양품·불량·수율과 현재 ERP 미전송 건수를 봅니다. 지표와 품목명을 눌러 원본 작업지시를 확인하고 **인쇄 / PDF**로 전체 집계를 출력합니다. [집계 기준과 실습](docs/lessons/03-daily-production-report.md)

상단 **테마**에서 라이트·다크와 네 가지 강조색을 고를 수 있습니다. 설정은 현재 브라우저에 저장됩니다. 인쇄에는 밝은 종이용 스타일이 적용됩니다.

## 다음에 만들 것

[Dumm2 10년 로드맵](docs/roadmap.md)에 제조 IT와 Java 백엔드 경험을 함께 쌓을 수 있는 구현 순서와 확인할 실패 사례를 정리했습니다.
