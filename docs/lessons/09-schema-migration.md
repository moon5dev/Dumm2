# 관리 항목에 코드를 붙이고 스키마를 한 경로로 관리하기

품질팀이 관리계획서의 항목명을 `체결 토크`에서 `Tightening torque`로 바꿨다. 다음 ERP 오더부터 MES가 409를 반환한다. MES가 작업지시에 고정할 토크 기준을 화면 이름으로 찾고 있었기 때문이다. 이 문제를 고치려면 관리 항목에 코드 컬럼을 추가하고, 이미 저장된 행에도 코드를 채워야 한다.

고치기 전에는 같은 스키마를 만드는 경로가 두 개였다. PostgreSQL은 Flyway가 V1부터 순서대로 만들었다. 단독 실행과 H2 테스트는 Hibernate가 엔티티에서 테이블을 만들고, 일부 SQL 파일만 따로 실행했다. 그래서 새 마이그레이션을 추가할 때 H2 쪽 목록을 함께 고치지 않으면, 로컬에서는 통과하는데 운영 DB에서 실패하거나 그 반대가 될 수 있었다.

## 먼저 지킬 규칙

- 작업지시에 고정할 기준은 특성 코드 `TORQUE`로 찾는다. 화면에 보이는 이름을 바꿔도 접수에는 영향이 없다.
- 기존 행의 코드는 마이그레이션이 채운다. 코드를 알 수 없는 이름이 남아 있으면 추측해서 채우지 않고 마이그레이션을 실패시킨다.
- 한 관리계획서의 같은 공정에는 같은 특성이 한 번만 들어간다. 도메인 코드와 DB 고유 인덱스가 함께 이 규칙을 지킨다.
- 스키마는 Flyway만 만든다. H2, PostgreSQL, 테스트가 모두 같은 V1~V7을 적용하고 Hibernate는 엔티티와 테이블이 맞는지 `validate`만 한다.
- DB마다 문법이 다른 마이그레이션만 `db/vendor/h2`와 `db/vendor/postgresql`에 둔다. 같은 버전 번호와 이름을 쓰고, 운영 기준은 PostgreSQL 파일이다.
- 마이그레이션 경로는 DB에 접속하기 전에 정해진다. 앱이 DB보다 먼저 떠도 죽지 않고 Flyway의 접속 재시도로 기다려야 하기 때문이다. [INC-2026-003](../incidents/2026-11-12-flyway-vendor-crashloop.md)

## 무엇을 언제 쓰나

| 선택지 | 맞는 상황 | 치르는 비용 |
|---|---|---|
| Hibernate `ddl-auto: update` | 엔티티 초안을 빠르게 바꿔 보는 개인 실험 | 컬럼 이름 변경·삭제나 기존 데이터 채우기를 표현할 수 없다. 운영 DB와 다른 스키마가 만들어질 수 있다. |
| **Flyway를 모든 DB에 적용 (선택)** | 운영 DB 변경을 버전으로 남기고 어느 환경에서나 같은 순서로 재현해야 할 때 | 모든 변경에 SQL을 직접 쓴다. 한 번 적용된 파일은 고칠 수 없으므로 실수는 다음 버전으로 바로잡는다. |
| 테스트도 PostgreSQL에서만 실행 | DB별 문법 차이가 많아 H2로는 확인할 수 없을 때 | 모든 테스트에 Docker가 필요하고 느려진다. 이 저장소는 빠른 `test`(H2)와 `postgresTest`를 분리해 둔다. |

H2는 부분 인덱스(`create index … where …`)를 지원하지 않는다. 그래서 V3만 [PostgreSQL용](../../backend/src/main/resources/db/vendor/postgresql/V3__report_and_outbox_indexes.sql)과 [H2용](../../backend/src/main/resources/db/vendor/h2/V3__report_and_outbox_indexes.sql)으로 나눴다. 파일을 옮겨도 Flyway는 내용의 체크섬과 버전으로 이력을 비교하므로, 이미 V3를 적용한 PostgreSQL 볼륨은 그대로 동작한다. [Spring Boot의 Flyway 설정](https://docs.spring.io/spring-boot/how-to/data-initialization.html#howto.data-initialization.migration-tool.flyway)

특성 값을 DB `check` 제약으로도 제한했다. Java enum에 값이 하나 추가되면 같은 릴리스에 제약을 바꾸는 마이그레이션도 있어야 한다. 번거롭지만 다른 클라이언트가 DB에 직접 쓰더라도 앱이 읽지 못하는 코드가 저장되는 것을 막는다.

PostgreSQL은 DDL도 트랜잭션 안에서 되돌린다. 알 수 없는 이름이 있어 V7이 실패하면 컬럼 추가까지 함께 취소되고 스키마는 V6 상태로 남는다. H2는 DDL을 실행할 때마다 커밋하므로 중간까지 적용된 상태가 남을 수 있다. 실패 복구는 PostgreSQL 통합 테스트에서 확인한다.

## 코드 따라 읽기

1. **변경 SQL.** 컬럼을 추가하고, 알려진 이름으로 코드를 채운 뒤 `not null`과 `check`, 고유 인덱스를 건다. 순서를 바꾸면 어디서 실패할지 생각해 본다. [V7](../../backend/src/main/resources/db/migration/V7__control_point_characteristic.sql)
2. **도메인.** 관리 항목의 중복을 이름이 아닌 공정·특성으로 판단하고, `pointsOf(TORQUE)`로 기준을 고른다. [관리 항목](../../backend/src/main/java/dev/moon5/dumm2/mes/ControlPoint.java) · [관리계획서](../../backend/src/main/java/dev/moon5/dumm2/mes/ControlPlan.java) · [ERP 오더 접수](../../backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java)
3. **설정.** 기본 설정은 `db/migration`과 `db/vendor/h2`를, `postgres` 프로필은 `db/migration`과 `db/vendor/postgresql`을 쓴다. Spring Boot의 `{vendor}` 자리표시자를 쓰면 파일 하나로 줄일 수 있지만, DB 종류를 알아내려고 기동하자마자 DB에 접속한다. Kubernetes처럼 DB와 앱이 동시에 뜨는 곳에서는 Flyway의 접속 재시도가 시작되기도 전에 앱이 죽는다. [기본 설정](../../backend/src/main/resources/application.yaml) · [PostgreSQL 프로필](../../backend/src/main/resources/application-postgres.yaml) · [기동 테스트](../../backend/src/test/java/dev/moon5/dumm2/DatabaseStartupTest.java)
4. **테스트 설정.** 테스트용 파일이 `src/test/resources/application.yaml`에 있으면 main의 같은 경로 파일을 통째로 가린다. 그래서 `config/application.yaml`로 옮겨 테스트에 필요한 값만 덮어쓰게 했다. [테스트 설정](../../backend/src/test/resources/config/application.yaml) · [Spring Boot 설정 파일 위치](https://docs.spring.io/spring-boot/reference/features/external-config.html#features.external-config.files)
5. **증명.** V6 스키마에 예전 형태의 행을 넣고 V7을 적용해 코드가 채워지는지 본다. 알 수 없는 이름이 있는 스키마에서는 V7이 실패하고 V6에 머무는지 확인한다. [PostgreSQL 통합 테스트](../../backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java) · [도메인 단위 테스트](../../backend/src/test/java/dev/moon5/dumm2/mes/ControlPlanTest.java)

## 직접 재현하기

저장소 루트에서 실행한다. 첫 명령은 H2에서 Flyway로 만든 스키마와 엔티티가 맞는지까지 확인한다. 두 번째 명령은 Docker가 필요하다.

```bash
cd backend
./gradlew test --tests '*ControlPlanTest' --tests '*MesFlowTest' --tests '*DatabaseStartupTest'
./gradlew postgresTest --tests '*PostgresProductionTest.backfillsCharacteristicCodesAndRollsBackOnAnUnknownPointName'
```

단독 실행 로그에서는 `Migrating schema "PUBLIC" to version "7 - control point characteristic"`을 볼 수 있다. 런시트 화면에서는 관리 항목 이름 아래에 `TORQUE`·`SPEED`가 표시된다.

Flyway 도입 전에 만든 `backend/data/` H2 파일이 있다면, 이력 테이블 없이 테이블만 있는 스키마라 Flyway가 시작을 거부한다. 로컬 실습 데이터이므로 `backend/data/`를 지우고 다시 시작하면 초기 데이터가 새로 만들어진다. 예전 Compose H2 볼륨은 [별도 확인 절차](../production-lab.md#예전-h2-데이터-확인)를 따른다.

## 먼저 답해보기

앱 복제본 두 대를 롤링 업데이트한다. 구버전은 관리 항목을 저장할 때 `characteristic`을 모른다. 이 상태에서 V7처럼 컬럼 추가와 `not null`을 한 번에 적용하면 무엇이 깨지고, 어떻게 나눠 배포해야 할까?

<details>
<summary>풀이</summary>

새 Pod가 V7을 적용한 순간부터, 아직 트래픽을 받는 구버전 Pod가 관리 항목을 저장하면 `not null` 위반으로 실패한다. 한 번에 바꾸지 않고 세 단계로 나눈다.

1. **확장.** 컬럼을 nullable로 추가하고 기존 행을 채운다. 구버전도 계속 동작한다.
2. **전환.** 새 코드를 배포해 모든 쓰기가 코드를 채우게 한다. 구버전 Pod가 모두 사라졌는지 확인한다.
3. **축소.** 다음 릴리스에서 `not null`과 `check`를 건다.

이 저장소는 복제본 한 대이고 관리 항목을 초기 데이터에서만 쓰기 때문에 V7을 한 번에 적용했다. 구버전은 새 컬럼을 읽지 않으므로 롤링 업데이트 중에도 조회와 접수는 동작한다. 이 판단의 근거도 리뷰에서 함께 설명해야 한다.

</details>

`NOISE`(소음) 특성을 추가하려면 어떤 파일을 바꿔야 할까?

<details>
<summary>풀이</summary>

Java enum에 값을 추가하고, V8에서 `control_point_characteristic_check`를 지운 뒤 새 목록으로 다시 만든다. 적용된 V7은 고치지 않는다. 관리계획서 초기 데이터나 입력 화면에 새 항목을 넣고, 작업지시가 그 기준도 고정·판정해야 한다면 `work_order`의 스키마와 판정 규칙까지 바꿔야 한다. 지금 판정은 토크 하나로만 한다.

</details>
