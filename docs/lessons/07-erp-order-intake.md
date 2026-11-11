# ERP 생산오더로 MES 작업지시 열기

> 세션·CSRF가 처음이라면 [웹 보안 기초](../basics/04-web-security.md)부터 읽는다. 모의 ERP가 세션 쿠키와 CSRF 토큰을 넘기는 부분을 이 수업은 설명 없이 쓴다.

ERP에서 DM-100 100개를 생산하라는 오더를 보냈다. MES가 지시를 저장한 뒤 응답이 끊기면 ERP는 같은 오더를 다시 보내야 한다. 그 사이에 새 검사 기준이 승인돼도 첫 지시의 기준과 수량을 확인할 수 있어야 한다.

## 먼저 지킬 규칙

- ERP는 주문번호·품목·수량을 보낸다. MES는 품목의 가장 최근 승인 리비전에서 특성 코드 `TORQUE`의 검사 기준을 골라 수신한 지시에 고정한다. 화면에 보이는 항목명은 기준을 찾는 데 쓰지 않는다. [스키마 수업](09-schema-migration.md)
- 같은 주문번호와 내용으로 다시 보내면 같은 MES 작업지시를 반환한다. 같은 번호에 다른 품목이나 수량이 오면 충돌을 반환한다.
- 작업자는 수신된 지시에서 실적을 등록한다. ERP로 돌아가는 생산완료 이벤트에는 원래 주문번호가 포함된다.
- 예전에 저장한 작업지시와 실적도 조회하고 완료할 수 있다.

## 무엇을 언제 쓰나

이 예제에서 ERP의 생산오더 한 건은 MES 작업지시 한 건으로 이어진다. 생산 수량과 주문번호는 ERP가 정하고, MES가 검사 기준과 작업지시 ID를 정한다. ERP가 주문 수량을 변경하는 업무는 별도 계약이 필요하므로 여기서는 이미 접수된 주문번호의 내용이 바뀌면 409로 응답한다.

기존 지시 조회와 신규 지시 삽입 사이에 같은 번호의 요청이 들어올 수 있다. DB의 고유 인덱스가 그중 한 건만 저장하게 한다. 뒤 요청이 고유 키 충돌을 받으면 `TransactionTemplate`의 삽입 트랜잭션이 끝난 뒤 저장된 행을 다시 읽는다. 이전 작업지시의 주문번호는 `NULL`이며 이 값은 여러 행에 남아 있을 수 있다. [PostgreSQL 고유 인덱스](https://www.postgresql.org/docs/17/indexes-unique.html) · [Spring TransactionTemplate](https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html)

Compose에서는 `모의 ERP 화면 → Nginx → erp-sender → Spring 수신 API`로 연결한다. 송신기는 데모 세션 쿠키와 CSRF 헤더를 전달하고 Spring이 검증한다. 단독 개발 실행에서는 같은 화면이 수신 API를 직접 호출한다. ERP 실적 수신기는 WireMock으로 따로 실행하므로 완료 실적 수신에 장애를 내도 생산오더는 계속 보낼 수 있다.

**실습용으로 단순화한 부분.** 실제 ISA-95 L4(ERP)와 L3(MES) 연동에서 ERP 서버는 작업자의 브라우저 세션이 아니라 시스템 자격증명으로 MES를 호출한다. OAuth 2.0 client credentials, mTLS, 서비스 계정 같은 방식이다. MES는 "누가 눌렀는가"가 아니라 "어느 시스템이 보냈는가"로 권한을 판단하고, 요청자 이름은 감사 기록용 필드로 따로 받는다. 이 예제는 한 사람이 ERP와 MES 역할을 모두 실습하도록 데모 세션을 재사용한다. 그래서 지금은 로그인한 사용자라면 누구나 생산오더를 열 수 있다. 인증·권한은 mora의 범위이므로 [로드맵 P-09](../roadmap.md#기능-확장)에서 시스템 간 인증과 함께 다룬다.

## 코드 따라 읽기

1. 주문번호, 품목, 수량을 보내는 폼에서 응답을 잃어도 주문번호가 남는 위치를 찾는다. Compose 송신기는 고정된 MES 수신 주소를 호출하고 응답을 전달한다. [ERP 화면](../../frontend/src/erp/ErpOrders.tsx) · [송신기](../../integration/erp-sender/server.mjs)
2. 최초 접수에는 `201 Created`와 상세 API 주소가 돌아온다. 같은 번호와 품목·수량으로 재전송하면 `200 OK`와 기존 지시가 돌아온다. 새 지시를 열 때만 승인 리비전을 조회한다. [수신 API](../../backend/src/main/java/dev/moon5/dumm2/mes/ErpOrderController.java) · [작업지시 서비스](../../backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java) · [DB 고유 인덱스](../../backend/src/main/resources/db/migration/V6__erp_order_number.sql)
3. ERP가 오더를 다시 보낼 때는 `orderNumber`를 사용한다. MES에서 같은 완료 요청을 반복할 때는 `requestId`를 사용한다. MES가 ERP에 실적을 다시 보낼 때는 이벤트 ID를 `Idempotency-Key`로 사용하고, 본문의 `erpOrderNumber`로 원래 주문과 연결한다. [실적 발송](../../backend/src/main/java/dev/moon5/dumm2/mes/ErpPublisher.java) · [완료와 Outbox 수업](01-completion-and-outbox.md)

## 직접 재현하기

1. Compose를 띄우고 [모의 ERP](http://127.0.0.1:8080/erp/orders)에서 `demo`로 로그인한다. DM-100 100개를 전송하고 **MES 작업지시 열기** 링크의 ID를 확인한다.
2. 같은 주문번호로 **MES로 전송**을 다시 누른다. **기존 작업지시 확인**과 같은 상세 주소가 표시된다.
3. 주문번호를 유지하고 수량을 101로 바꿔 전송한다. 화면의 충돌 메시지를 확인한다. **새 주문번호**로 바꿔 보내면 다른 작업지시가 열린다.
4. `docker compose stop wiremock`을 실행하고 새 생산오더를 보낸다. MES에서 접수가 된 뒤 실적을 등록하고 수신 장애를 확인한다. [ERP 실패와 복구](../production-lab.md#2-erp-실패와-복구)

PostgreSQL 테스트는 같은 번호의 동시 요청 두 건을 시작해 `201`과 `200`, 같은 응답, DB 행 한 건을 확인한다. 같은 번호의 품목과 수량을 각각 바꿔 `409`도 확인한다. [통합 테스트](../../backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java)

```bash
cd backend
./gradlew postgresTest --tests '*PostgresProductionTest.receivesConcurrentErpOrdersOnceAndRejectsChangedPayload'
```

## 먼저 답해보기

ERP의 `ERP-001`을 MES가 Rev. 1로 접수했는데 응답이 끊겼다. 그 뒤 Rev. 2가 승인됐다. ERP가 같은 내용으로 `ERP-001`을 다시 보내고, 이어서 새 번호 `ERP-002`로 오더를 보내면 각각 어떤 리비전이 적용될까?

<details>
<summary>풀이</summary>

`ERP-001`은 기존 작업지시 ID와 Rev. 1을 받는다. `ERP-002`는 신규 작업지시이므로 접수할 때 승인된 Rev. 2를 받는다. 같은 오더를 재전송해도 작업자 화면의 검사 기준은 바뀌지 않는다.

</details>

품질팀이 Rev. 3를 승인하면서 토크 항목의 이름을 `Tightening torque`로 바꿨다. 새 ERP 오더 `ERP-003`은 접수될까? 수정 전 코드라면 어땠을까?

<details>
<summary>풀이</summary>

접수된다. MES는 특성 코드 `TORQUE`로 기준을 찾으므로 Rev. 3의 하한·상한이 지시에 고정된다. 이름으로 찾던 수정 전 코드에서는 일치하는 항목이 없어 `409`가 반환됐다. 품질팀의 표기 변경 때문에 생산오더 접수가 멈춘 것이다. [V7 마이그레이션](../../backend/src/main/resources/db/migration/V7__control_point_characteristic.sql)

</details>
