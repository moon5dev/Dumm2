# 제조 플랫폼 팀 온보딩

가상의 대형 제조 플랫폼 팀에 합류했다고 생각하자. 첫 과제는 **현장에서 완료한 작업이 MES에 한 번 기록되고 ERP까지 전달되는 과정**을 설명하는 것이다. 코드를 읽다가 어려운 기술 이름이 나오면, 그 기술이 막고 있는 실패부터 찾는다.

## 첫 20분

아래 상황에서 MES에 무엇이 남아 있어야 하는지 먼저 적는다.

> DM-100 작업 100개를 Rev. 1 기준으로 발행했다. 다음 날 Rev. 2가 승인됐다. 작업자는 토크 `0.320`을 두 번 제출했고, ERP는 첫 요청에 응답하지 않았다.

1. [첫 수업](lessons/01-completion-and-outbox.md)에서 지켜야 할 규칙과 코드 읽는 순서를 본다.
2. [단위 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/WorkOrderRulesTest.java)에서 `0.300`과 `0.299`의 결과가 왜 다른지 확인한다.
3. [PostgreSQL 통합 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java)에서 두 요청을 동시에 출발시키는 곳과 ERP 호출 횟수를 확인하는 곳을 찾는다.

실행할 수 있는 환경에서는 [작업지시·실적 실습](production-lab.md#1-시작과-검사)을 먼저 한 번 따라 한다. 회사에서 틈틈이 볼 때는 아래 표의 상황을 하나 골라 **결과를 예측하고 코드나 테스트에서 근거를 찾는 것**만으로도 한 회차가 된다.

## 하루 한 주제씩

| 주제 | 상황 | 읽고 확인할 것 |
|---|---|---|
| React · REST · Spring MVC | 작업자가 완료를 눌렀는데 응답을 받지 못했다. | [완료 폼](../frontend/src/mes/WorkOrders.tsx)에서 같은 요청 ID를 쓰는 조건을 찾고, [컨트롤러](../backend/src/main/java/dev/moon5/dumm2/mes/WorkOrderController.java)에서 입력을 검증하는 위치를 확인한다. |
| 도메인 규칙 · JUnit | 토크가 하한과 정확히 같거나, 승인한 계획에 검사 항목을 추가한다. | [실적 단위 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/WorkOrderRulesTest.java)와 [계획 승인 단위 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/ControlPlanTest.java)를 읽고 경계값을 하나 더 고른다. |
| PostgreSQL · Flyway · Testcontainers | 기존 DB에 게시글이 들어 있고, 새 버전에서 실적과 인덱스가 추가된다. | [마이그레이션](../backend/src/main/resources/db/migration/)을 V1부터 읽고, [통합 테스트](../backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java)에서 기존 데이터를 어떻게 확인하는지 본다. |
| 동시성 · Outbox · WireMock | 작업지시 두 요청이 동시에 완료되고 ERP 응답까지 끊긴다. | [첫 수업](lessons/01-completion-and-outbox.md)과 [재전송 실습](production-lab.md#2-erp-실패와-복구)에서 DB 커밋과 ERP 처리 사이를 구분한다. |
| Prometheus · Grafana · OpenTelemetry · Tempo | 전체 요청은 정상처럼 보이는데 mini-MES의 응답 시간이 튄다. | [p95 수업](lessons/02-reading-a-slow-query.md)에서 요청 범위를 좁히고, 한 요청의 트레이스로 넘어간다. |
| k6 · SQL 실행계획 | 이력 조회가 느려졌고 인덱스가 도움이 될지 판단해야 한다. | [실행계획 SQL](../performance/explain.sql)과 [k6 시나리오](../performance/production-history.js)를 읽고, 어떤 측정으로 개선을 확인할지 정한다. |
| 시간대 · SQL 집계 · 화면 테마 | 야간 작업을 다음 날에 완료하고 나중에 ERP 재전송이 성공했다. | [생산실적표 수업](lessons/03-daily-production-report.md)에서 실적일과 미전송 건수를 예측하고, 자정 경계 테스트와 다크 모드의 A4 출력을 확인한다. |
| TanStack Table · 서버 정렬과 페이지 | 뒤 페이지에 있는 작업이 수량 오름차순의 첫 행이어야 한다. | [MES 그리드 수업](lessons/04-mes-grid.md)에서 품목 필터, DB 정렬, 페이지 조회 순서를 따라간다. |
| Docker · GitHub Actions · 비밀번호 | 새 버전을 올리고 이전 이미지로 복귀해야 한다. | [CI](../.github/workflows/ci.yml)에서 검증 순서와 임시 DB 자격증명 생성 위치를 찾고, [롤백 실습](production-lab.md#5-ci와-이미지-롤백)에서 구버전이 읽어야 할 데이터 조건을 설명한다. |

## 테스트를 고르는 법

- **업무 규칙**은 단위 테스트에서 확인한다. 경계값, 상태 전이, 같은 요청을 판별하는 규칙은 DB 없이도 빠르게 검증할 수 있다.
- **동시성·마이그레이션**은 PostgreSQL에서 확인한다. 행 잠금으로 뒤 요청이 기다리는지와 구버전 스키마의 데이터가 유지되는지는 DB에 책임이 있다.
- **네트워크 장애·운영 상태**는 외부 응답을 바꿀 수 있는 환경에서 확인한다. WireMock을 사용해 타임아웃과 503을 재현하고, Compose에서 Grafana와 ERP 상태를 실제로 읽는다.

```bash
cd backend
./gradlew test --tests '*WorkOrderRulesTest' --tests '*ControlPlanTest'
./gradlew test postgresTest
```

## 리뷰 때 답할 세 가지

1. **지키는 규칙은 무엇인가?** 작업지시 하나에 실적 하나라는 규칙을 어느 코드와 DB 제약이 책임지는지 말한다.
2. **실패하면 어디서부터 복구하는가?** 실적을 커밋한 직후 앱이 종료됐을 때 남는 것과, ERP 응답이 유실됐을 때 다시 보내는 키를 설명한다.
3. **어떻게 증명하는가?** 실패를 재현하는 테스트나 실습 명령 하나와, 화면·로그·메트릭에서 확인할 증거 하나를 제시한다.

다음 설비 수집 수업의 질문은 **수집기가 꺼진 동안 장비가 만든 검사 세 건을 복구할 수 있는가**다. Modbus TCP·OPC UA·MQTT는 장비가 어떤 데이터를 보관하고 어떤 시점에 재전송할 수 있는지 확인하는 실습에 연결한다. [확장 로드맵](roadmap.md)
