# 제조 플랫폼팀 온보딩

가상의 제조사 제조 플랫폼팀에 합류한 것을 환영한다. 이 팀은 1공장 팬 모터 라인의 MES를 운영한다. MES는 ERP에서 생산오더를 받아 작업지시를 열고, 현장 실적을 확정해 ERP에 돌려준다. 시스템은 이미 가동 중이다. 처음 6주 동안은 무언가를 새로 만들기보다, 지금 돌아가는 것을 이해하고 혼자 당번(온콜)을 설 수 있게 되는 것이 목표다.

Docker, Kubernetes, React, 보안 설정을 써 본 적이 없어도 괜찮다. 첫 주에 [기초 문서](basics/README.md)로 Dumm2의 실제 파일을 보며 처음부터 익힌다. 읽다가 모르는 말은 [용어집](glossary.md)에서 찾는다.

**6주 뒤에 할 수 있어야 하는 것**

1. 생산오더 한 건을 화면 → API → DB → ERP 회신까지 막힘없이 설명한다.
2. 경보 두 개와 ERP 전송 실패를 런북대로 복구한다.
3. 현업 문의에 코드·테스트·로그 중 하나를 근거로 붙여 답한다.
4. [알려진 제약](system.md#알려진-제약)의 각 항목이 왜 아직 남아 있는지 설명한다.

## 첫날: 시스템을 한 바퀴 돈다

1. [기초 문서의 준비물](basics/README.md#준비물)에서 Git, Docker Desktop, jq를 설치한다.
2. [시스템 개요](system.md)를 읽는다. 구성요소 표에서 "멈추면" 열을 특히 본다.
3. [README의 첫 화면 실습](../README.md#첫-화면-실습)으로 Compose를 띄운다. 오늘은 명령을 그대로 따라 쳐도 된다. 각 명령이 무엇을 하는지는 첫 주에 배운다.
4. 모의 ERP에서 서로 다른 주문번호로 생산오더를 두 건 보내고, MES로 넘어가 작업자 입장에서 각 지시를 완료한다. [화면 순서와 예상 결과](production-lab.md#정상-흐름을-화면에서-확인하기)

| 순서 | 직접 할 일 | 확인할 것 |
|---|---|---|
| 오더 접수 | DM-100 100개를 보내고 같은 번호와 내용으로 한 번 더 보낸다. | **기존 작업지시 확인**과 같은 MES 상세 주소가 보인다. [중복 접수](lessons/07-erp-order-intake.md) |
| 정상 완료 | 받은 지시에 `0.320`을 등록한다. | 새 DB의 DM-100 Rev. 1 기준으로 **작업지시 완료**, 양품 100개, 불량 0개와 ERP 전송 상태가 보인다. |
| 불량 완료 | 같은 조건의 새 지시에 `0.200`을 등록한다. | **작업지시 완료**, 양품 0개, 불량 100개가 보인다. 완료는 실적 확정이고 품질 판정은 양품·불량 수량에 기록된다. |
| 런시트 | mini-MES에서 DM-100 Rev. 1의 런시트를 연다. | 공정 순서와 관리 항목(`TORQUE`·`SPEED`)이 보인다. 판정에는 토크만 쓴다는 점을 [알려진 제약](system.md#알려진-제약)에서 확인한다. |

ERP 실적 수신기는 첫 요청에 한 번 503을 반환한 뒤 정상 응답한다. 자동 재시도 후 **전송 완료**가 되는 것이 정상 동작이다. 첫 지시는 **시도 2회**, 다음 지시는 **시도 1회**로 끝난다. 503 자체는 앱 로그와 WireMock 요청 기록에서 찾는다. [503이 보이는 곳](production-lab.md#첫-발송의-503은-어디에-보이나)

## 첫 주: 기초를 익힌다

하루에 하나씩 [기초 문서](basics/README.md)를 읽고 "직접 해보기"를 끝까지 따라 한다. 각 문서 끝의 확인 질문에 답할 수 있으면 다음으로 넘어간다.

| 날 | 문서 | 끝났다고 보는 기준 |
|---|---|---|
| 1 | [Docker](basics/01-docker.md) · [Compose](basics/02-compose.md) | `docker compose ps` 출력의 각 칸을 설명하고, `down`과 `down --volumes`의 차이를 말한다 |
| 2 | [React](basics/03-react.md) | 작업지시 상세의 2초 폴링이 언제 시작하고 언제 멈추는지 코드로 설명한다 |
| 3 | [웹 보안 설정](basics/04-web-security.md) | curl 실습의 401·403·409가 각각 어느 단계에서 났는지 말한다 |
| 4 | [Kubernetes](basics/05-kubernetes.md) | 앱 Pod를 지우고 되살아나는 것을 보고, 로그인은 풀렸지만 실적은 남은 이유를 설명한다 |
| 5 | 복습 | 첫날 화면 실습을 다시 하며, 클릭 하나마다 어느 컨테이너와 어느 코드가 움직이는지 말로 따라간다 |

## 둘째 주: 실적이 저장되기까지

하루에 한 주제씩, 작업자가 **실적 등록**을 누른 요청이 규칙 검사와 트랜잭션을 거쳐 DB와 생산실적표에 남기까지를 따라간다. 코드를 읽다가 어려운 기술 이름이 나오면, 그 기술이 막고 있는 실패부터 찾는다.

| 주제 | 상황 | 읽고 확인할 것 |
|---|---|---|
| React · REST · Spring MVC | 작업자가 완료를 눌렀는데 응답을 받지 못했다. | [완료 폼](../frontend/src/mes/WorkOrders.tsx)에서 같은 요청 ID를 쓰는 조건을 찾고, [컨트롤러](../backend/src/main/java/dev/moon5/dumm2/mes/WorkOrderController.java)에서 입력을 검증하는 위치를 확인한다. |
| 도메인 규칙 · JUnit | 토크가 하한과 정확히 같거나, 승인한 계획에 검사 항목을 추가한다. | [실적 단위 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/WorkOrderRulesTest.java)와 [계획 승인 단위 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/ControlPlanTest.java)를 읽고 경계값을 하나 더 고른다. |
| 동시성 · Outbox · WireMock | 작업지시 두 요청이 동시에 완료되고 ERP 응답까지 끊긴다. | [Outbox 수업](lessons/01-completion-and-outbox.md)과 [재전송 실습](production-lab.md#2-erp-실패와-복구)에서 DB 커밋과 ERP 처리 사이를 구분한다. |
| PostgreSQL · Flyway · Testcontainers | 기존 DB에 데이터가 있는데 새 버전에서 컬럼이 추가되고 기존 행을 채워야 한다. | [마이그레이션](../backend/src/main/resources/db/migration/)을 V1부터 읽는다. DB별로 문법이 다른 V3는 [vendor 폴더](../backend/src/main/resources/db/vendor/)에 있다. [스키마 수업](lessons/09-schema-migration.md)에서 V7의 백필과 롤백을 본다. |
| 시간대 · SQL 집계 · 화면 테마 | 야간 작업을 다음 날에 완료하고 나중에 ERP 재전송이 성공했다. | [생산실적표 수업](lessons/03-daily-production-report.md)에서 실적일과 미전송 건수를 예측하고, 자정 경계 테스트와 다크 모드의 A4 출력을 확인한다. |

**끝났다고 보는 기준:** 생산오더 한 건이 화면 → API → DB → ERP 회신까지 가는 길을 그림으로 그리고, 각 칸에서 실패하면 무엇이 남고 무엇이 사라지는지 말한다.

## 셋째 주: 화면, 앞단, 성능

하루에 한 주제씩, 사용자가 보는 화면이 데이터를 어떻게 가져오는지와, 느려지거나 끊겼을 때 무엇으로 알아채는지 따라간다.

| 주제 | 상황 | 읽고 확인할 것 |
|---|---|---|
| TanStack Table · 서버 정렬과 페이지 | 뒤 페이지에 있는 작업이 수량 오름차순의 첫 행이어야 한다. | [MES 그리드 수업](lessons/04-mes-grid.md)에서 품목 필터, DB 정렬, 페이지 조회 순서를 따라간다. |
| React Router · 경로와 검색 조건 | 필터를 걸고 상세를 본 뒤 뒤로 간다. | [화면 라우팅 수업](lessons/05-react-router.md)에서 URL로 검색을 복원하는 흐름과 직접 접속을 확인한다. |
| Nginx · 리버스 프록시 | 페이지는 열리는데 목록이 502나 504를 반환한다. | [Nginx 수업](lessons/06-nginx.md)에서 화면 파일과 API가 어느 컨테이너에서 응답하는지 확인한다. |
| Prometheus · Grafana · OpenTelemetry · Tempo | 전체 요청은 정상처럼 보이는데 mini-MES의 응답 시간이 튄다. | [p95 수업](lessons/02-reading-a-slow-query.md)에서 요청 범위를 좁히고, 한 요청의 트레이스로 넘어간다. |
| ESLint · Prettier · Error Prone | 동료의 변경이 CI의 `npm run lint`에서 `no-misused-promises`로 실패했다. 동료는 화면이 잘 동작한다고 한다. | [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md)의 재현 2와 4를 따라 하고, 화면이 같아도 규칙이 막는 이유를 설명한다. |
| k6 · SQL 실행계획 | 이력 조회가 느려졌고 인덱스가 도움이 될지 판단해야 한다. | [실행계획 SQL](../performance/explain.sql)과 [k6 시나리오](../performance/production-history.js)를 읽고, 어떤 측정으로 개선을 확인할지 정한다. |

**끝났다고 보는 기준:** API가 502·504일 때 그 응답을 만든 것이 Nginx인지 Spring인지 로그로 구분하고, "목록이 느리다"는 문의를 Grafana → 트레이스 → 실행계획 순서로 어디까지 좁힐 수 있는지 설명한다.

## 넷째 주: 운영을 따라 한다

선배 당번이 하던 일을 실습 환경에서 그대로 해 본다.

1. **장애 기록을 읽는다.** [INC-2026-001](incidents/2026-10-14-erp-delivery-backlog.md), [INC-2026-002](incidents/2026-11-11-control-point-name-coupling.md), [INC-2026-003](incidents/2026-11-12-flyway-vendor-crashloop.md)을 읽고, 각 기록의 "기여 요인"이 지금 코드 어디에 남아 있는지 또는 어떻게 막혔는지 찾는다.
2. **게임데이 1 · 앱 중단.** `docker compose stop app`으로 앱을 멈추고 `Dumm2ScrapeDown`이 울리면 [런북](runbooks/dumm2-scrape-down.md)대로 복구한다. 경보가 울리기까지와 풀리기까지 걸린 시간을 잰다.
3. **게임데이 2 · ERP 수신 장애.** `docker compose stop wiremock` 뒤 실적을 두 건 등록하고, [ERP 전송 실패 런북](runbooks/erp-delivery-failed.md)대로 찾아서 재전송한다. 경보 없이 무엇으로 알아챘는지 적는다.
4. **게임데이 3 · Kubernetes.** [Kubernetes 수업](lessons/08-kubernetes-delivery.md)에서 DB 중단, 잘못된 이미지 롤백, 백업 복원을 차례로 한다. 롤백으로 되돌아가지 않는 것(Flyway가 적용한 스키마)을 말로 설명한다.
5. **게임데이 4 · GitOps 배포.** 3의 클러스터를 지운 뒤 [GitOps 수업](lessons/10-gitops-delivery.md)대로 환경을 만들고, drift와 잘못된 태그를 만든 다음 [배포 런북](runbooks/gitops-deploy-stuck.md)대로 `git revert`로 복구한다. 게임데이 3의 `kubectl rollout undo`와 무엇이 다른지, 왜 GitOps에서는 `kubectl`로 되돌리면 안 되는지 말로 설명한다.

## 다섯째 주: 문의 티켓을 받는다

현업과 다른 팀에서 실제로 들어올 법한 문의다. 답변에는 근거를 하나 이상 붙인다. 근거는 테스트 이름, 로그 한 줄, 화면 캡처, SQL 결과 중 하나다. 막히면 "볼 곳"을 연다.

| 티켓 | 문의 | 볼 곳 |
|---|---|---|
| T-01 | 생산관리팀: "어젯밤 11시 50분에 끝낸 작업이 오늘 실적표에 없어요. 누락인가요?" | [생산실적표 수업](lessons/03-daily-production-report.md) |
| T-02 | 작업자: "실적 등록을 눌렀는데 반응이 없어서 한 번 더 눌렀어요. 두 번 들어갔나요?" | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| T-03 | ERP팀: "네트워크가 끊겨서 ERP-1042를 두 번 보냈어요. 작업지시가 두 개 생겼나요? 수량을 바꿔서 다시 보내도 되나요?" | [ERP 오더 수업](lessons/07-erp-order-intake.md) |
| T-04 | 품질팀: "토크 항목 이름을 영문 `Tightening torque`로 바꾸려는데 MES에 영향 있나요?" | [스키마 수업](lessons/09-schema-migration.md) · [INC-2026-002](incidents/2026-11-11-control-point-name-coupling.md) |
| T-05 | 품질팀: "Rev. 2를 승인하면 이미 받은 지시도 새 기준으로 판정되나요?" | [ERP 오더 수업](lessons/07-erp-order-intake.md#먼저-답해보기) |
| T-06 | ERP팀: "오늘 오전 실적이 일부 안 들어왔어요." | [ERP 전송 실패 런북](runbooks/erp-delivery-failed.md) |
| T-07 | 생산관리팀: "작업지시를 수량순으로 정렬하면 다음 페이지에 더 작은 수량이 있어요." | [MES 그리드 수업](lessons/04-mes-grid.md) |
| T-08 | 현장: "상세를 보고 뒤로 가면 검색 조건이 사라져요." | [화면 라우팅 수업](lessons/05-react-router.md) |
| T-09 | 운영: "점심 직후 mini-MES p95가 두 배가 됐어요." | [p95 수업](lessons/02-reading-a-slow-query.md) |
| T-10 | 동료 개발자: "CI가 `spotlessCheck`에서 실패했는데, 제 IntelliJ에서는 정렬돼 있어요." | [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md#자주-막히는-곳) |

몇몇 문의는 지금 동작이 맞아서 "버그가 아니다"가 답이다. 그럴 때도 왜 맞는지를 근거로 설명한다.

## 여섯째 주: 당번 준비

아래를 혼자 해 보고, 막힌 곳이 있으면 런북이나 수업 문서의 빈칸으로 남긴다.

- [ ] [런북](runbooks/README.md) 네 개를 실습 환경에서 처음부터 끝까지 따라간다.
- [ ] [경보 규칙](../observability/prometheus/alerts.yml)의 두 식을 읽고, 각 경보가 **놓치는** 장애를 하나씩 든다.
- [ ] Compose 이미지 롤백, Kubernetes 롤백, GitOps의 `git revert`를 한 번씩 한다. 세 방법에서 "지금 무엇이 돌고 있나"를 각각 어디서 확인하는지 말한다. [롤백 실습](production-lab.md#5-ci와-이미지-롤백) · [GitOps 수업](lessons/10-gitops-delivery.md#3-잘못된-태그를-배포하고-git-revert로-되돌리기)
- [ ] 백업을 별도 DB에 복원하고, 복원본에서 특정 작업지시의 실적을 찾는다. [백업 복원](lessons/08-kubernetes-delivery.md#4-실적-db를-백업하고-별도-db로-복원하기)
- [ ] [알려진 제약](system.md#알려진-제약)에서 하나를 골라, 해결하면 무엇이 좋아지고 무엇이 비싸지는지 설명한다.

## 팀의 변경을 읽을 때

새 기능이 들어오면 커밋과 함께 수업 문서, 런북, 시스템 개요가 바뀐다. 변경을 읽을 때 세 가지를 답해 본다.

1. **지키는 규칙은 무엇인가?** 예를 들어 작업지시 하나에 실적 하나라는 규칙을 어느 코드와 DB 제약이 책임지는지 말한다.
2. **실패하면 어디서부터 복구하는가?** 실적을 커밋한 직후 앱이 종료됐을 때 남는 것과, ERP 응답이 유실됐을 때 다시 보내는 키를 설명한다.
3. **어떻게 증명하는가?** 실패를 재현하는 테스트나 실습 명령 하나와, 화면·로그·메트릭에서 확인할 증거 하나를 든다.

어떤 테스트가 어떤 위험을 맡는지는 이렇게 나뉜다.

- **업무 규칙**은 단위 테스트가 맡는다. 경계값, 상태 전이, 같은 요청을 판별하는 규칙은 DB 없이 빠르게 검증한다.
- **동시성·마이그레이션**은 PostgreSQL 통합 테스트가 맡는다. 행 잠금으로 뒤 요청이 기다리는지, 구버전 스키마의 데이터가 유지되는지는 DB의 책임이다.
- **네트워크 장애·운영 상태**는 외부 응답을 바꿀 수 있는 환경에서 본다. WireMock으로 타임아웃과 503을 재현하고, Compose에서 Grafana와 ERP 상태를 실제로 읽는다.

```bash
cd backend
./gradlew test --tests '*WorkOrderRulesTest' --tests '*ControlPlanTest'
./gradlew test postgresTest
```

직접 변경을 올리기 전에는 [코드 규칙 검사](../README.md#코드-규칙-검사)를 돌린다. 모양은 포매터가 정하므로 리뷰에서는 로직만 본다.

## 그 다음

팀이 앞으로 추가할 기능과 그때 새로 생길 온보딩 자료는 [플랫폼 로드맵](roadmap.md)에 있다.
