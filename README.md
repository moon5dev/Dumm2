# Dumm2

Dumm2는 가상의 제조사에서 이미 가동 중인 MES 플랫폼입니다. 1공장 팬 모터 라인에서 ERP 생산오더를 받아 작업지시를 열고, 현장 실적을 확정해 ERP에 돌려줍니다. 이 저장소를 여는 사람은 제조 플랫폼팀에 새로 합류한 엔지니어입니다. 지금 돌아가는 시스템을 읽고, 따라가고, 직접 장애를 내고 복구하면서 ISA-95 상위 계층(ERP L4 ↔ MES L3)의 업무와 대규모 서비스 운영 방식을 익힙니다.

처음 왔다면 이 순서로 봅니다. [시스템 개요](docs/system.md) → [첫 화면 실습](#첫-화면-실습) → [6주 온보딩](docs/onboarding.md). Docker, Kubernetes, React, 보안 설정을 처음 쓴다면 [기초 문서](docs/basics/README.md)가 Dumm2의 실제 파일로 처음부터 설명합니다. 모르는 말은 [용어집](docs/glossary.md)에서 찾습니다. 회사와 조직, 일부 장애 기록은 가상이지만 코드와 설정, 재현 절차는 모두 실제로 동작합니다.

화면은 게시판, 모의 ERP, mini-MES입니다. React + TypeScript 화면과 Spring Boot 백엔드가 REST API로 연결되고, React Router의 `BrowserRouter`가 `/board`, `/erp`, `/mes` 화면 사이의 이동을 관리합니다. 단독 실행과 빠른 테스트는 H2를, Compose와 Kubernetes 실습은 PostgreSQL을 사용합니다. 두 DB 모두 같은 Flyway 마이그레이션으로 스키마를 만듭니다.

## 팀 문서

| 문서 | 언제 보나 |
|---|---|
| [시스템 개요](docs/system.md) | 구성요소, API, 운영 기준, 알려진 제약을 한 장으로 볼 때 |
| [온보딩](docs/onboarding.md) | 첫날부터 당번 준비까지 6주 동안 할 일과 문의 티켓 |
| [기초 문서](docs/basics/README.md) | Docker, Compose, React, 웹 보안 설정, Kubernetes를 처음 배울 때 |
| [용어집](docs/glossary.md) | 제조·백엔드·인프라·화면 용어의 뜻을 찾을 때 |
| [런북](docs/runbooks/README.md) | 경보가 울렸거나 "실적이 안 들어와요" 같은 문의를 받았을 때 |
| [장애 기록](docs/incidents/README.md) | 이 시스템이 왜 지금 모양이 됐는지 알고 싶을 때 |
| [수업 문서](docs/lessons/) | 설계 결정의 근거, 코드 읽는 순서, 재현 명령 |
| [실습 순서](docs/production-lab.md) | Compose에서 정상 흐름, ERP 장애, 추적, 부하, 롤백을 차례로 해 볼 때 |
| [플랫폼 로드맵](docs/roadmap.md) | 팀이 다음에 추가할 기능과 운영 개선 |

처음에는 아래 화면 실습부터 따라가세요. 한 건을 완료하고 ERP를 잠시 멈춰보면, 생산실적 저장과 ERP 전송이 각각 무엇인지 확인할 수 있습니다. 실행 환경이 없을 때는 [온보딩](docs/onboarding.md)에서 코드와 테스트를 따라갑니다.

## 첫 화면 실습

[Docker Desktop](https://docs.docker.com/desktop/)을 설치하고 실행해 둡니다. 명령은 저장소 루트의 터미널에서 실행합니다. 각 명령이 무엇을 하는지는 [Compose 기초](docs/basics/02-compose.md)에서 설명합니다.

1. [앱 모니터링](#앱-모니터링)의 절차로 루트 `.env`에 DB 비밀번호와 데모 로그인 비밀번호를 준비하고 `docker compose up --build -d`를 실행합니다.
2. `docker compose ps`에서 `postgres`의 `healthy`와 `nginx`·`app`·`erp-sender`의 `Up`을 확인합니다. 브라우저에서 모의 ERP 화면을 열고 `demo`로 로그인합니다. [모의 ERP](http://127.0.0.1:8080/erp/orders)
3. 모의 ERP에서 DM-100 100개를 **MES로 전송**합니다. **MES 작업지시 열기**를 눌러 토크 `0.320`으로 **실적 등록**합니다. ERP에서 **새 주문번호**로 같은 품목 100개를 보내고, 이번에는 `0.200`으로 완료해 양품·불량을 비교합니다. [버튼과 예상 결과](docs/production-lab.md#정상-흐름을-화면에서-확인하기)
4. 두 건 모두 **ERP 전송 완료**가 된 뒤, ERP 실적 수신기인 `wiremock`을 멈추고 새 작업을 완료합니다. **작업지시 완료 · ERP 실패**를 확인하고 수신기를 복구해 같은 실적을 재전송합니다. [ERP 실패와 복구](docs/production-lab.md#2-erp-실패와-복구)

ERP 실적 수신기는 첫 발송에 한 번 503을 반환한 뒤 정상 응답합니다. 앱이 자동 재시도하므로 평소에는 **ERP 전송 완료**가 됩니다. 화면에는 첫 지시의 **시도 2회**로만 남고, 503 자체는 앱 로그와 WireMock 요청 기록에서 봅니다. [503이 보이는 곳](docs/production-lab.md#첫-발송의-503은-어디에-보이나) 실패 상태를 관찰하려면 4번처럼 장애를 직접 만들어야 합니다.

## 문의와 장애로 찾아보기

현업 문의나 경보에서 출발해 설계 선택의 근거를 코드와 실패 테스트에서 확인합니다. 지금 복구가 급하다면 런북부터 엽니다.

| 이런 상황이라면 | 볼 곳 |
|---|---|
| `Dumm2ScrapeDown`·`Dumm2HighServerErrorRate` 경보가 울렸다 | [수집 중단 런북](docs/runbooks/dumm2-scrape-down.md) · [5xx 런북](docs/runbooks/dumm2-high-5xx.md) |
| ERP팀이 "MES 실적이 안 들어온다"고 한다 | [ERP 전송 실패 런북](docs/runbooks/erp-delivery-failed.md) · [INC-2026-001](docs/incidents/2026-10-14-erp-delivery-backlog.md) |
| ERP가 같은 생산오더를 다시 보내거나 접수 후 관리계획서가 바뀌었다 | [ERP 생산오더로 MES 작업지시 열기](docs/lessons/07-erp-order-intake.md) |
| 배포나 DB 장애 중 앱이 요청을 받는지, 기존 실적은 복구되는지 확인하고 싶다 | [Kubernetes에서 한 건의 생산오더를 운영하기](docs/lessons/08-kubernetes-delivery.md) |
| 배포가 `Progressing`·`Degraded`에서 멈췄거나, `kubectl`로 고친 값이 저절로 되돌아간다 | [배포 런북](docs/runbooks/gitops-deploy-stuck.md) · [설정 저장소와 Argo CD로 배포하기](docs/lessons/10-gitops-delivery.md) |
| CI가 `npm run lint`·`format:check`·`spotlessCheck`에서 실패했거나, 컴파일이 `warnings found and -Werror specified`로 멈췄다 | [코드 규칙 검사](#코드-규칙-검사) · [코드 모양과 정적 분석을 CI로 강제하기](docs/lessons/11-code-style-and-static-analysis.md) |
| 완료 버튼을 두 번 눌렀거나 ERP 응답이 끊겼다 | [실적 중복 처리와 ERP 재전송](docs/lessons/01-completion-and-outbox.md) |
| Grafana에서 응답 시간 지연을 찾았고, 개별 요청을 따라가고 싶다 | [Tempo 추적 실습](docs/production-lab.md#3-grafana에서-요청-따라가기) |
| 데이터가 늘어난 뒤 조회가 느려졌다 | [p95부터 SQL 실행계획까지](docs/lessons/02-reading-a-slow-query.md) |
| 야간에 끝낸 작업의 실적일이나 ERP 미전송 수치가 헷갈린다 | [일일 생산실적표와 자정 경계](docs/lessons/03-daily-production-report.md) |
| 작업지시를 정렬했는데 현재 페이지 안에서만 순서가 바뀐다 | [MES 그리드와 서버 페이지 처리](docs/lessons/04-mes-grid.md) |
| 상세를 보고 뒤로 갔을 때 조회 조건을 다시 입력해야 한다 | [React Router와 URL에 남기는 검색 조건](docs/lessons/05-react-router.md) |
| 화면은 열리는데 API가 502·504를 반환한다 | [Nginx와 Spring 사이에서 요청 따라가기](docs/lessons/06-nginx.md) |
| 관리 항목 이름을 바꿨더니 ERP 오더 접수가 실패하거나, 새 마이그레이션이 로컬과 운영 DB에서 다르게 동작한다 | [관리 항목에 코드를 붙이고 스키마를 한 경로로 관리하기](docs/lessons/09-schema-migration.md) |

## ISA-95에서 다루는 범위

ISA-95는 기업 계획(L4)과 제조 운영(L3), 그 아래 제어·설비(L2~L0)를 나누고 계층 사이에 오가는 정보를 정의합니다. Dumm2는 L4와 L3 사이의 정보 흐름과 L3 안의 운영을 다룹니다. 표의 ISA-95 용어는 이 예제와 가장 가까운 개념을 적은 것입니다.

| 계층 | Dumm2의 구현 | 가까운 ISA-95 개념 | 아직 없는 것 |
|---|---|---|---|
| L4 · ERP | 모의 ERP 화면, `erp-sender`, WireMock 실적 수신기 | 생산 일정(Production Schedule) 전송, 생산 실적(Production Performance) 수신 | 표준 메시지 형식(B2MML 등), 시스템 간 인증(P-09) |
| L3 · MES | 라우팅, 관리계획서, 작업지시, 실적, 일일 생산실적표 | 제품 정의(Product Definition: 공정 순서와 검사 기준), 작업지시(Job Order), 실적 수집 | 공정 단위 실행과 인터락(P-01), LOT·품질 보류(P-02), 4M 변경점(P-03), 자재(P-04), 설비 모델(P-05) |
| L3 운영 기반 | Outbox와 재전송, Prometheus·Grafana·Tempo, CI, Kubernetes, GitOps 배포, 런북과 장애 기록 | 표준 범위 밖. 팀이 L3 서비스를 운영하는 데 필요한 기술 | ERP 실패 경보(R-01), SLO(R-02), 수평 확장(R-03), 무중단 스키마 변경(R-04), CI 발행과 배포 경보(R-08) |
| L2~L0 · 설비 | 없음 | 설비 제어와 데이터 수집 | Modbus TCP·OPC UA 수집(P-05), 작업자 단말과 MQTT(P-06) |

괄호의 ID는 [플랫폼 로드맵](docs/roadmap.md)의 항목입니다.

메뉴·권한·사용자·공통코드는 별도 프로젝트인 mora에서 다룹니다. Dumm2는 업무 흐름과 그 구현에 집중합니다. 그래서 모의 ERP는 시스템 자격증명 대신 데모 로그인 세션으로 MES를 호출합니다. 실제 연동과 무엇이 다른지는 [ERP 오더 접수 수업](docs/lessons/07-erp-order-intake.md#무엇을-언제-쓰나)에 정리했습니다.

## 실행

아래 두 터미널 실행은 프론트를 수정할 때 쓰는 개발 환경입니다. Docker로 첫 수업을 진행한다면 [앱 모니터링](#앱-모니터링) 절차를 사용합니다.

| 실행 방식 | 브라우저 주소 | 화면과 API |
|---|---|---|
| Docker Compose | `http://127.0.0.1:8080` | Nginx가 React 화면을 제공합니다. 생산오더 전송은 `erp-sender`를 거쳐 Spring Boot로 들어가고, 나머지 API는 Spring Boot에 직접 연결됩니다. |
| Kubernetes 실습 | `http://127.0.0.1:8080` | 로컬 kind 클러스터에서 같은 앱을 실행하고 `port-forward`로 Nginx에 접속합니다. |
| GitOps 배포 실습 | `http://127.0.0.1:8080`, Argo CD `http://127.0.0.1:8081` | kind 클러스터에 레지스트리·설정 저장소·Argo CD를 더합니다. 배포는 설정 저장소 커밋으로 합니다. |
| `bootRun`과 `npm run dev` | `http://localhost:5173` | Vite가 화면을 제공하고 API 요청을 8080의 Spring Boot로 전달합니다. 기본 단독 실행은 H2를 사용합니다. |

JDK 17과 Node.js 22.13 이상을 사용합니다. 아래 명령은 저장소 루트에서 실행합니다. macOS에서 기본 Java가 다르면 먼저 `export JAVA_HOME="$(/usr/libexec/java_home -v 17)"`을 실행합니다.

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

단독 실행에서는 ERP 실적 발송기가 꺼져 있습니다(`DUMM2_ERP_ENABLED` 기본값 `false`). 실적은 저장되고 ERP 발송 건은 **대기**로 쌓입니다. 작업지시 상세에도 발송기가 꺼져 있다는 안내가 나오고, 일일 생산실적표의 ERP 미전송 건수가 늘어납니다. 단독 실행에서도 발송과 자동 재시도를 보려면 WireMock 실적 수신기만 Compose로 띄우고 발송기를 켭니다. 수신기는 `127.0.0.1:8089`에서 응답하며, 이 주소가 단독 실행의 기본 ERP 주소입니다.

```bash
docker compose up -d wiremock
```

```bash
# 터미널 1을 아래 명령으로 다시 실행
cd backend
DUMM2_ERP_ENABLED=true DUMM2_DEMO_PASSWORD='로컬 비밀번호' ./gradlew bootRun
```

이렇게 켜기 전에 쌓인 **대기** 건도 발송기가 차례로 보냅니다. 실습을 마치면 `docker compose stop wiremock`으로 수신기를 멈춥니다.

프론트 빌드를 포함한 JAR 하나로 실행할 수도 있습니다.

```bash
(cd frontend && npm ci && npm run build)
(cd backend && ./gradlew test bootJar && java -jar build/libs/dumm2-1.0.0.jar)
```

JAR 실행 후에는 [http://127.0.0.1:8080](http://127.0.0.1:8080)을 엽니다. 위 명령 기준 DB는 `backend/data/dumm2.mv.db`에 남습니다. 단독 실행의 H2도 시작할 때 Flyway가 V1부터 마이그레이션을 적용합니다. Flyway를 쓰기 전 버전에서 만든 `backend/data/`가 있으면 시작이 거부되므로, 지우고 다시 시작하면 초기 데이터가 새로 만들어집니다. [스키마 수업](docs/lessons/09-schema-migration.md)

### 코드 규칙 검사

변경을 올리기 전에 CI와 같은 검사를 돌립니다. 저장소 루트의 `package.json`에는 화면 빌드에 쓰는 패키지가 아니라 ESLint와 Prettier만 있습니다.

```bash
npm ci && npm ci --prefix frontend
npm run format && npm run lint
```

```bash
cd backend
./gradlew spotlessApply test
```

`npm run format`과 `spotlessApply`는 파일을 직접 고칩니다. 검사만 하려면 `npm run format:check`와 `./gradlew spotlessCheck`를 씁니다. Java의 Error Prone은 컴파일할 때 돌고, 경고도 실패로 다룹니다. 편집기는 저장소 루트의 `.editorconfig`를 읽게 둡니다. [코드 규칙 수업](docs/lessons/11-code-style-and-static-analysis.md)

## Kubernetes 실습

Docker·kind·kubectl을 준비한 뒤 저장소 루트에서 아래 명령을 실행합니다. Windows에서는 Docker Desktop과 WSL 2를 사용합니다.

```bash
bash deploy/k8s/up.sh
kubectl --kubeconfig .env.kind/kubeconfig -n dumm2 port-forward svc/nginx 8080:80
```

[모의 ERP](http://127.0.0.1:8080/erp/orders)에서 `demo`와 `.env.kind/demo-password` 파일의 값으로 로그인합니다. 실습 전용 kubeconfig와 비밀번호는 `.env.kind/`에 생성되고 Git에서 제외됩니다. 앱, PostgreSQL, ERP 시뮬레이터와 관측 도구가 별도 Pod에서 실행됩니다. 첫 주문을 완료한 뒤 DB 중단·경보·복구, 잘못된 이미지 롤백, 백업 복원 순서로 실습합니다. [Kubernetes 수업](docs/lessons/08-kubernetes-delivery.md)

### GitOps 배포 실습

같은 앱을 레지스트리, 설정 저장소, Argo CD를 거쳐 배포합니다. 위 Kubernetes 실습 클러스터와 동시에 띄우면 메모리가 모자랄 수 있으니 `kind delete cluster --name dumm2-lab --kubeconfig .env.kind/kubeconfig`로 먼저 지웁니다. 첫 실행은 10분쯤 걸리고, 마지막에 Argo CD 화면과 앱을 여는 port-forward 명령을 출력합니다.

```bash
bash deploy/gitops/up.sh
```

커밋한 코드를 배포할 때는 `bash deploy/gitops/release.sh`, 실습 환경을 지울 때는 `bash deploy/gitops/down.sh`를 실행합니다. 상태는 `.env.cd/`에 생기고 Git에서 제외됩니다. drift 복구, 잘못된 태그, `git revert` 롤백 순서로 실습합니다. [GitOps 수업](docs/lessons/10-gitops-delivery.md)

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
| GitOps 배포: 이미지 발행, 설정 저장소 커밋, Argo CD 동기화 | [release.sh](deploy/gitops/release.sh) → [lab 오버레이](deploy/gitops/lab/kustomization.yaml) → [Application](deploy/gitops/argocd/application.yaml) · [검증](deploy/gitops/smoke.sh) · [수업](docs/lessons/10-gitops-delivery.md) |
| 코드 모양과 정적 분석 | [EditorConfig](.editorconfig) · [ESLint 설정](eslint.config.js) · [Prettier 설정](.prettierrc.json) · [Spotless·Error Prone](backend/build.gradle) · [CI 순서](.github/workflows/ci.yml) · [수업](docs/lessons/11-code-style-and-static-analysis.md) |
| 첨부파일 저장과 다운로드 | [첨부 엔티티](backend/src/main/java/dev/moon5/dumm2/board/Attachment.java) · [첨부파일 통합 테스트](backend/src/test/java/dev/moon5/dumm2/board/BoardFlowTest.java) |
| 공용 라우팅과 품목별 관리계획서 | [초기 데이터](backend/src/main/java/dev/moon5/dumm2/mes/MesSeed.java) · [관리계획서 규칙](backend/src/main/java/dev/moon5/dumm2/mes/ControlPlan.java) · [관리 항목과 특성 코드](backend/src/main/java/dev/moon5/dumm2/mes/ControlPoint.java) |
| 스키마 변경과 기존 행 채우기 | [공통 마이그레이션](backend/src/main/resources/db/migration/) · [DB별 마이그레이션](backend/src/main/resources/db/vendor/) · [V7 백필과 롤백 테스트](backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java) · [수업](docs/lessons/09-schema-migration.md) |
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

ERP는 주문번호·품목·수량을 보내고, MES는 최신 승인 관리계획서에서 토크(`TORQUE`) 기준을 찾아 작업지시에 고정합니다. 기준은 화면에 보이는 항목명이 아니라 특성 코드로 찾습니다. 작업자는 지시 상세에서 토크를 입력합니다. 이 예제는 대표 측정값 하나로 지시 수량 전체를 판정합니다. 실적과 ERP 발송 건은 함께 커밋되며, 발송 데이터에 원래 ERP 주문번호를 실어 보냅니다. [모의 ERP](http://127.0.0.1:8080/erp/orders) · [작업지시·실적](http://127.0.0.1:8080/mes/orders)

PostgreSQL 마이그레이션, ERP 실패·복구, Tempo 추적, 5만 건 조회 부하, CI와 이미지 롤백은 [실습 순서](docs/production-lab.md)를 따라 실행할 수 있습니다.

**mini-MES → 일일 생산실적표**에서 한국 시간의 완료일과 품목을 선택하면 생산·양품·불량·수율과 현재 ERP 미전송 건수를 봅니다. 지표와 품목명을 눌러 원본 작업지시를 확인하고 **인쇄 / PDF**로 전체 집계를 출력합니다. [집계 기준과 실습](docs/lessons/03-daily-production-report.md)

상단 **테마**에서 라이트·다크와 네 가지 강조색을 고를 수 있습니다. 설정은 현재 브라우저에 저장됩니다. 인쇄에는 밝은 종이용 스타일이 적용됩니다.

## 플랫폼 로드맵

팀은 다음 1년 동안 공정 단위 실행과 인터락부터 LOT·4M 변경점·자재·설비 수집으로 가동 범위를 넓히고, ERP 전송 실패 경보와 SLO 같은 운영 개선을 함께 진행합니다. 기능이 들어오면 수업 문서, 런북, 시스템 개요, 온보딩이 같이 바뀝니다. [제조 플랫폼 로드맵](docs/roadmap.md)
