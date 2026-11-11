# INC-2026-002 ERP 오더 접수가 관리 항목의 표시 이름에 의존

> 아차 사고 · **실제 발견**. 이 저장소를 점검하다가 찾은 잠재 결함이고, 운영 영향이 생기기 전에 고쳤다.

## 요약

ERP 생산오더를 받을 때 MES가 작업지시에 고정할 토크 기준을 관리 항목의 이름 `체결 토크`로 찾고 있었다. 품질팀이 항목명을 바꾸거나 번역하는 순간부터 모든 신규 오더가 409로 거절될 수 있었다. 관리 항목에 특성 코드(`TORQUE`·`SPEED`)를 추가하고 코드로 찾게 바꿨다.

## 영향

- **실제 영향:** 없음.
- **잠재 영향:** 이름이 바뀐 관리계획서가 승인되면 그 품목의 ERP 오더 접수가 전부 멈춘다. 이미 접수된 작업지시는 기준을 고정해 두었으므로 영향이 없다.

## 타임라인 (KST)

| 시각 | 일 |
|---|---|
| 2026-11-11 | 저장소 점검 중 `WorkOrders.insertErpOrder`가 `point.name.equals("체결 토크")`로 기준을 찾는 것을 발견 |
| 2026-11-11 | 특성 코드를 추가하는 V7을 작성. 기존 행은 이름으로 코드를 채우고, 모르는 이름이 있으면 마이그레이션을 실패시키기로 결정 |
| 2026-11-11 | 같은 변경을 H2 쪽에도 손으로 맞춰야 한다는 것을 발견. H2도 Flyway를 쓰도록 스키마 경로를 통일 |
| 2026-11-11 | 단위·H2·PostgreSQL 테스트 통과 |

## 원인

- **직접 원인:** 화면에 보여 주는 문자열을 식별자로 썼다. 이름은 품질팀이 관리하는 값이고, 바뀌어도 된다고 다들 생각하는 값이다.
- **기여 요인:** 단독 실행과 테스트의 H2는 Hibernate가 스키마를 만들고, PostgreSQL만 Flyway를 썼다. 컬럼 하나를 추가하려면 두 경로를 모두 고쳐야 했다.

## 잘된 점과 아쉬운 점

- **잘된 점:** 작업지시가 접수 시점의 기준을 복사해 두는 설계라, 이름이 바뀌어도 진행 중인 지시는 안전했다.
- **잘된 점:** PostgreSQL은 DDL도 트랜잭션으로 되돌리므로, V7이 실패해도 절반만 적용된 스키마가 남지 않는다. 이것을 테스트로 고정했다.
- **아쉬운 점:** 이 의존성을 잡는 테스트가 없었다. 기존 테스트는 모두 같은 이름의 초기 데이터를 썼다.

## 후속 조치

| 조치 | 상태 | 연결 |
|---|---|---|
| 관리 항목 특성 코드와 V7 백필 | 완료 | [V7](../../backend/src/main/resources/db/migration/V7__control_point_characteristic.sql) · [수업](../lessons/09-schema-migration.md) |
| 이름이 달라도 코드로 찾는 단위 테스트, V7 백필·롤백 통합 테스트 | 완료 | [단위 테스트](../../backend/src/test/java/dev/moon5/dumm2/mes/ControlPlanTest.java) · [통합 테스트](../../backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java) |
| H2·PostgreSQL·테스트의 스키마를 Flyway 한 경로로 통일 | 완료 | [수업](../lessons/09-schema-migration.md) |
| 회전수(`SPEED`)도 판정에 쓰기 | 남음 | [로드맵 P-01](../roadmap.md#기능-확장) |

## 재현

```bash
cd backend
./gradlew test --tests '*ControlPlanTest.identifiesPointsByCharacteristicNotDisplayName'
./gradlew postgresTest --tests '*PostgresProductionTest.backfillsCharacteristicCodesAndRollsBackOnAnUnknownPointName'
```

수정 전 동작은 [ERP 오더 접수 수업](../lessons/07-erp-order-intake.md#먼저-답해보기)의 두 번째 질문에서 설명한다.
