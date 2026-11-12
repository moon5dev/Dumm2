# 시스템 개요

> Dumm2는 가상의 제조사에서 가동 중인 MES 플랫폼이다. 회사와 조직은 가상이지만, 이 문서에 적은 구성·수치·제약은 모두 저장소의 코드와 설정에서 확인한 값이다. 모르는 말은 [용어집](glossary.md)에서, Docker·Kubernetes 같은 기술은 [기초 문서](basics/README.md)에서 찾는다.

현재 1공장 팬 모터 라인에서 표준형(DM-100)과 고풍량(DM-200) 두 품목을 생산한다. 두 품목은 같은 공정 순서(`RT-FAN`)를 쓰고, 품목마다 검사 기준을 담은 관리계획서가 따로 있다. 제조 플랫폼팀이 MES를 운영하고, ERP는 다른 팀의 시스템이다.

## 하루의 흐름

1. **ERP가 생산오더를 보낸다.** 주문번호·품목·수량이 MES로 들어온다. MES는 그 품목의 최신 승인 관리계획서에서 토크 기준을 골라 작업지시에 고정한다.
2. **현장이 런시트를 본다.** 승인된 관리계획서를 공정 순서대로 펼친 문서다. A4로 인쇄해 라인에 둔다.
3. **작업자가 실적을 등록한다.** 대표 토크 측정값 하나로 지시 수량 전체의 양품·불량을 판정한다. 실적과 ERP 발송 건은 같은 트랜잭션에 저장된다.
4. **MES가 ERP에 실적을 돌려준다.** 발송 작업이 Outbox에서 한 건씩 꺼내 보낸다. 실패하면 재시도하고, 그래도 안 되면 사람이 재전송한다.
5. **다음 날 아침 일일 생산실적표를 본다.** 한국 시간 기준 완료일별로 생산·양품·불량과 ERP 미전송 건수를 확인한다.

## 구성요소

```text
작업자 브라우저 → Nginx ─┬─ React 화면 (정적 파일)
                         ├─ /api/erp/production-orders → erp-sender ─┐
                         └─ /api/*  ──────────────────────────────────┴→ MES (Spring Boot) → PostgreSQL
                                                         Outbox 발송 → ERP 실적 수신기 (WireMock)
                          Grafana ← Prometheus ← MES 메트릭 (9091)
                          Grafana ← Tempo      ← MES 트레이스 (OTLP)
```

| 구성요소 | 역할 | 소유 | 상태 저장 | 멈추면 | 코드·설정 |
|---|---|---|---|---|---|
| Nginx | 화면 파일 제공, API 프록시 | 제조 플랫폼팀 | 없음 | 화면과 API 모두 접속 불가 | [설정](../nginx/default.conf.template) · [수업](lessons/06-nginx.md) |
| MES (Spring Boot) | 관리계획서, 작업지시, 실적, 보고서, ERP 발송 | 제조 플랫폼팀 | 로그인 세션(앱 메모리) | 화면은 열리지만 API가 502·504. 실적 등록 불가 | [백엔드](../backend/src/main/java/dev/moon5/dumm2/) |
| PostgreSQL | 업무 데이터 전체와 Outbox | 제조 플랫폼팀 | 볼륨·PVC | 앱 준비 상태가 실패해 트래픽에서 빠짐 | [마이그레이션](../backend/src/main/resources/db/migration/) |
| erp-sender | ERP 쪽 송신기. 생산오더를 MES 수신 API로 전달 | ERP팀(모의) | 없음 | 생산오더 전송이 502. MES의 기존 지시는 계속 처리 가능 | [송신기](../integration/erp-sender/server.mjs) |
| ERP 실적 수신기 | MES가 보낸 실적을 받는 ERP 쪽 API | ERP팀(모의, WireMock) | 없음 | 실적은 MES에 남고 ERP 발송만 실패 | [스텁](../integration/wiremock/mappings/) |
| Prometheus · Grafana · Tempo | 메트릭·경보·대시보드·트레이스 | 제조 플랫폼팀 | 메트릭 (Compose 7일, Kubernetes 384MB까지) | 관측만 끊김. 업무는 계속 | [경보](../observability/prometheus/alerts.yml) · [대시보드](../observability/grafana/dashboards/dumm2.json) |
| 레지스트리 (GitOps 실습) | 커밋 SHA 태그로 앱·Nginx·erp-sender 이미지 보관 | 제조 플랫폼팀 | 이미지 (Docker 볼륨) | 새 배포의 이미지를 못 받음. 이미 뜬 Pod는 계속 | [up.sh](../deploy/gitops/up.sh) · [수업](lessons/10-gitops-delivery.md) |
| 설정 저장소 (GitOps 실습) | 환경별 원하는 상태(렌더링한 매니페스트)와 배포 이력 | 제조 플랫폼팀 | Git 저장소 (Docker 볼륨) | Argo CD가 `Unknown`. 배포만 멈춤 | [Git 서버](../deploy/gitops/git-server/) · [런북](runbooks/gitops-deploy-stuck.md) |
| Argo CD (GitOps 실습) | 설정 저장소를 읽어 클러스터를 맞춤. drift 복구 | 제조 플랫폼팀 | 없음 (상태는 Git과 클러스터에 있음) | 새 배포와 drift 복구만 멈춤. MES는 계속 | [Application](../deploy/gitops/argocd/application.yaml) · [설치](../deploy/gitops/argocd/kustomization.yaml) |

로컬 실행 방법은 네 가지다. Compose는 위 구성요소를 모두 띄운다(GitOps 실습의 세 구성요소 제외). Kubernetes(kind)는 같은 이미지를 Pod로 띄운다. GitOps 실습은 kind 위에 레지스트리·설정 저장소·Argo CD를 더해 배포를 Git 커밋으로 한다. 단독 실행은 MES와 H2만 띄운다. [README의 실행](../README.md#실행) · [Kubernetes 수업](lessons/08-kubernetes-delivery.md) · [GitOps 수업](lessons/10-gitops-delivery.md)

## API

| 방향 | 엔드포인트 | 용도 |
|---|---|---|
| ERP → MES | `POST /api/erp/production-orders` | 생산오더 접수. 같은 주문번호·내용이면 기존 지시를 `200`으로 반환 |
| 화면 → MES | `GET /api/mes/control-plans`, `GET /api/mes/control-plans/{id}/run-sheet` | 관리계획서 목록과 런시트 |
| 화면 → MES | `GET /api/mes/work-orders/page`, `GET /api/mes/work-orders/{id}` | 작업지시 목록(서버 정렬·페이지)과 상세 |
| 화면 → MES | `POST /api/mes/work-orders/{id}/completion` | 실적 등록. 같은 `requestId`와 측정값이면 기존 실적 반환 |
| 화면 → MES | `POST /api/mes/work-orders/{id}/erp-retry` | `FAILED` 발송 건의 수동 재전송 |
| 화면 → MES | `GET /api/mes/reports/daily-production`, `.../orders` | 일일 생산실적표와 원본 작업지시 |
| 화면 → MES | `GET /api/mes/production-results` | 품목별 실적 이력 |
| MES → ERP | `POST {ERP}/production-results` | 실적 회신. 재시도마다 같은 `Idempotency-Key` |

조회 API는 로그인 없이 열려 있고, 쓰기 API는 로그인과 CSRF 토큰이 필요하다. 게시판 API(`/api/board/posts`)는 팀 공지와 첨부파일 공유에 쓴다.

## 운영 기준

아직 공식 SLO는 정하지 않았다. 아래는 현재 설정과 실습에서 쓰는 기준이다.

| 항목 | 현재 값 | 근거 |
|---|---|---|
| 메트릭 수집 중단 경보 | 30초 이상 수집 대상 없음 → `critical` | [경보 규칙](../observability/prometheus/alerts.yml) · [런북](runbooks/dumm2-scrape-down.md) |
| 5xx 경보 | 5분간 요청 20건 이상이고 5xx 비율 5% 초과가 2분 지속 → `warning` | [경보 규칙](../observability/prometheus/alerts.yml) · [런북](runbooks/dumm2-high-5xx.md) |
| ERP 발송 | 1초 간격으로 한 건씩. 연결·응답 제한 각 2초. 최대 3회(1초, 2초 뒤 재시도) 후 `FAILED` | [발송기](../backend/src/main/java/dev/moon5/dumm2/mes/ErpPublisher.java) · [Outbox](../backend/src/main/java/dev/moon5/dumm2/mes/ErpOutbox.java) · [런북](runbooks/erp-delivery-failed.md) |
| 실적 이력 조회 | p95 300ms 미만, 실패율 1% 미만 (로컬 k6 기준) | [k6 시나리오](../performance/production-history.js) |
| 첨부파일 | 글당 5개, 파일당 5MB | [게시판 서비스](../backend/src/main/java/dev/moon5/dumm2/board/PostService.java) |
| 코드 규칙 (CI) | editorconfig-checker, ESLint(경고 0건), Prettier, Spotless, Error Prone(경고도 실패)을 모두 통과해야 CI가 성공한다. 테스트보다 먼저 돈다 | [CI 설정](../.github/workflows/ci.yml) · [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md) |
| 배포 (GitOps 실습) | 설정 저장소 커밋을 30초 안에 읽음. 새 Pod를 하나 더 띄운 뒤 기존 Pod를 내림(`maxSurge: 1`, `maxUnavailable: 0`). 4분 안에 준비되지 않으면 `Degraded` | [Application](../deploy/gitops/argocd/application.yaml) · [앱 매니페스트](../deploy/k8s/app.yaml) · [런북](runbooks/gitops-deploy-stuck.md) |

## 알려진 제약

신입이 가장 자주 묻는 "왜 이렇게 돼 있나요?"의 답이다. 해결 계획은 [로드맵](roadmap.md)에 있다.

| 제약 | 영향 | 왜 아직 이런가 |
|---|---|---|
| 작업지시를 공정 단위로 진행하지 않는다 | 공정별 시작·완료, 앞 공정 NG 시 다음 공정 차단(인터락)이 없다 | 1차 가동 범위를 ERP 연동과 실적 확정으로 잡았다 |
| 토크 측정값 하나로 수량 전체를 판정한다 | 회전수(EOL 검사)는 런시트에만 있고 판정에 쓰지 않는다 | 공정 단위 실행과 함께 측정 모델을 바꿀 예정이다 |
| ERP `FAILED`에 경보가 없고 일괄 재전송이 없다 | 현업 문의나 일일 실적표로 늦게 발견한다. 재전송은 지시마다 누른다 | [INC-2026-001](incidents/2026-10-14-erp-delivery-backlog.md)의 후속 조치로 남아 있다 |
| ERP 발송이 초당 최대 한 건 정도다 | 수신기 장애 뒤 밀린 건이 많으면 회복에 시간이 걸린다 | 현재 생산량에서는 충분하다고 판단했다 |
| ERP 생산오더를 작업자 로그인 세션으로 받는다 | 로그인한 사용자는 누구나 생산오더를 열 수 있다 | 시스템 간 인증은 mora 연동과 함께 바꾼다. [ERP 오더 수업](lessons/07-erp-order-intake.md#무엇을-언제-쓰나) |
| 앱 복제본이 한 대다 | 로그인 세션이 앱 메모리에 있어 Pod가 바뀌면 다시 로그인한다 | 세션 저장소를 두기 전까지 수평 확장을 미뤘다 |
| 첨부파일을 DB에 저장한다 | DB 백업 크기가 첨부에 따라 커진다 | 글당 25MB 상한으로 관리한다 |
| 프론트 자동 테스트가 없다 | 화면 회귀는 수동으로 확인한다. 린트와 정렬은 CI가 검사하지만 동작은 보지 않는다 | 백엔드 통합 테스트를 먼저 갖췄다. [로드맵 R-06](roadmap.md#운영-개선) |
| main에 바로 push하고, CI 검사가 병합을 막지 않는다 | 정렬이 틀리거나 린트에 걸린 커밋도 main에 들어간 뒤에야 CI 실패 알림이 온다 | 한 사람이 쓰는 저장소다. 회사라면 PR과 필수 상태 검사로 막는다. [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md#실습용으로-단순화한-부분) |
| Error Prone을 JDK 17을 지원하는 마지막 판(2.42.0)에 고정했다 | 2.43부터 생긴 검사를 쓰지 못한다. google-java-format 최신판도 JDK 17에서 돌지 않는다 | 앱의 빌드·실행 JDK가 17이다. [로드맵 R-10](roadmap.md#운영-개선) |
| 배포 이미지를 CI가 아니라 `release.sh`가 노트북에서 만들고, 배포 상태에 경보가 없다 | 배포가 `Degraded`여도 배포한 사람이 보지 않으면 모른다. 기존 Pod가 응답하므로 업무 영향은 없다 | 실습 클러스터가 노트북 안에 있다. [로드맵 R-08](roadmap.md#운영-개선) |
