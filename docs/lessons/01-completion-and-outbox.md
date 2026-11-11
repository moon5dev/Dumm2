# 실적 중복 처리와 ERP 재전송

이 수업에서는 작업지시를 완료하고, ERP가 멈춘 동안에도 MES에서 확정한 실적을 조회할 수 있는지 확인한다. Docker로 앱을 띄웠다면 [정상 완료](../production-lab.md#정상-흐름을-화면에서-확인하기)와 [ERP 실패·복구](../production-lab.md#2-erp-실패와-복구)를 순서대로 실행한다.

모의 ERP에서 **MES로 전송**하면 MES가 품목·수량·검사 기준을 담은 지시를 저장한다. MES에서 **실적 등록**을 누르면 측정값을 판정하고 생산실적과 ERP 발송 건을 함께 DB에 커밋한다. 이때부터 MES에서는 완료된 실적을 조회할 수 있고, 별도의 발송 작업이 ERP에 전달한다. 같은 사용자가 두 역할을 실습하며, 대표 측정값 하나로 지시 수량 전체를 판정한다. [ERP 오더 접수](07-erp-order-intake.md)

| 관찰할 때 | 작업자 화면 | DB에서 의미하는 것 |
|---|---|---|
| 작업지시 접수 직후 | **작업지시 접수**, ERP 주문번호, 검사 기준, 측정 토크 입력란 | `work_order`에 지시와 접수 당시 규격이 기록됐다. |
| 정상 실적 등록 후 | **작업지시 완료**, 양품·불량 수량과 ERP 상태 | `production_result`와 `erp_outbox`가 같은 트랜잭션으로 커밋됐다. |
| ERP 발송이 세 번 실패한 뒤 | 완료된 실적과 **ERP 실패 · 시도 3회**, **ERP 재전송** 버튼 | 실적을 조회하면서 `FAILED` 발송 건의 재시도를 요청할 수 있다. |
| ERP 복구와 재전송 후 | **ERP 전송 완료** | 같은 발송 이벤트가 성공 상태로 갱신됐다. |

기본 WireMock은 첫 발송을 한 번 실패시킨 뒤 정상 응답하므로, 평소에는 자동 재시도 후 전송 완료가 된다. 장애를 보기 위해 ERP를 멈추는 명령과 복구 순서는 화면 실습 2절에 있다.

이제 응답이 유실되는 상황을 생각해보자. 서버는 실적을 저장했지만 작업자 화면에 응답이 오기 전에 네트워크가 끊겼다. 작업자가 같은 완료 요청을 다시 보냈을 때 무엇을 돌려줘야 할까? 이어서 ERP가 이미 요청을 처리했는데 발송 작업이 응답을 받지 못한 상황도 생각해본다.

## 먼저 지킬 규칙

- 작업지시 한 건에는 최종 실적 한 건을 기록한다. 같은 요청 ID와 같은 측정값으로 다시 들어오면 이미 기록된 실적을 돌려준다.
- 판정은 작업지시를 접수할 때 확정한 관리계획서 리비전과 규격으로 한다. 이후 새 기준이 승인되어도 과거 지시가 어떤 기준을 썼는지 재현할 수 있다.
- 실적을 확정했다면 ERP에 보낼 일도 남아 있어야 한다. ERP가 잠시 멈추면 실적 조회는 계속 가능하고, 복구 후 같은 이벤트를 다시 보낼 수 있다.

## 무엇을 언제 쓰나

| 선택 | 이럴 때 쓴다 | 함께 감수할 것 |
|---|---|---|
| **요청 ID와 DB 기본 키** | 응답이 끊겨 클라이언트가 같은 완료 요청을 다시 보낼 수 있다. 요청 ID로 재시도를 알아보고, 실적의 작업지시 ID를 기본 키로 두어 실적 한 건 규칙을 DB에도 남긴다. | 재시도에는 기존 요청 ID를 써야 한다. 같은 ID에 다른 측정값이 오면 충돌로 처리한다. |
| **`SELECT … FOR UPDATE`** | 같은 작업지시를 동시에 완료할 수 있고, 뒤에 도착한 요청에도 기존 결과를 돌려주고 싶다. 두 요청이 같은 지시 행을 잠그므로 뒤 요청은 앞 트랜잭션이 끝난 뒤에 결과를 확인한다. | 같은 지시의 요청은 잠깐 대기한다. 트랜잭션 안에는 판정과 DB 기록을 두고 곧바로 커밋한다. |
| **트랜잭셔널 Outbox** | 로컬 실적은 먼저 확정할 수 있고, 외부 ERP에는 복구 후라도 전달해야 한다. 실적과 발송 건을 한 트랜잭션으로 저장한다. | 화면에 실적 상태와 전송 상태가 따로 생긴다. 발송 작업, 재시도, 실패 건 확인이 필요하다. |
| **전송권 만료와 토큰** | 발송 작업이 요청을 보낸 직후 종료될 수 있다. 만료 시간이 지나면 다음 작업이 이어받고, 토큰이 일치하는 작업만 전송 상태를 갱신한다. | 늦게 끝난 요청과 새 시도가 ERP에 모두 도착할 수 있다. ERP도 이벤트 ID를 기준으로 중복을 처리해야 한다. |

한 DB에 실적만 저장하는 기능이라면 트랜잭션과 유일성 제약으로 시작하면 된다. 외부 시스템에 쓰기까지 발생하고, 그 쓰기가 나중에라도 완료되어야 할 때 Outbox를 검토한다. [PostgreSQL 행 잠금](https://www.postgresql.org/docs/17/explicit-locking.html#LOCKING-ROWS) · [Transactional Outbox 패턴](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/transactional-outbox.html)

## 코드 따라 읽기

1. **완료 요청과 판정.** 화면이 재시도에 같은 요청 ID를 쓰는 곳을 보고, 서버가 지시 행을 잠근 뒤 기존 실적을 확인하는 순서를 따라간다. 실적과 발송 건이 같은 커밋에 들어가는 지점까지 읽는다. [CompletionForm](../../frontend/src/mes/WorkOrders.tsx) · [WorkOrders.complete](../../backend/src/main/java/dev/moon5/dumm2/mes/WorkOrders.java)
2. **ERP로 발송.** 발송 작업은 짧은 트랜잭션에서 전송권을 얻고 커밋한 뒤 HTTP 요청을 보낸다. `SKIP LOCKED`로 다른 발송 작업이 이미 가져가는 행을 건너뛴다. 전송권을 다시 얻으면 토큰은 바뀌고, ERP에 보내는 `Idempotency-Key`는 같은 이벤트 ID를 쓴다. [ErpOutbox.claim과 finish](../../backend/src/main/java/dev/moon5/dumm2/mes/ErpOutbox.java) · [ErpPublisher](../../backend/src/main/java/dev/moon5/dumm2/mes/ErpPublisher.java)
3. **실패 확인.** 통합 테스트에서 새 리비전 승인, 같은 완료 요청 두 건, ERP 타임아웃과 503, 수동 재전송을 순서대로 재현한다. 두 완료 응답이 같고, 실적이 한 건이며, ERP에 보낸 네 번의 요청에 같은 키가 들어가는지 확인한다. [PostgreSQL 통합 테스트](../../backend/src/test/java/dev/moon5/dumm2/mes/PostgresProductionTest.java)

## 직접 재현하기

Docker를 켜고 저장소 루트에서 아래 명령을 실행한다. 테스트가 별도 PostgreSQL과 WireMock을 띄운다.

```bash
cd backend
./gradlew postgresTest --tests '*PostgresProductionTest.preservesPinnedSpecAndRetriesSameEventAfterTimeoutAndHttpFailure'
```

화면에서 연습하려면 실적을 등록한 뒤 ERP 상태를 본다. 계속 503을 반환하도록 설정하고 자동 재시도를 소진시킨 뒤, 장애를 해제하고 수동 재전송한다. 앱의 실적과 ERP의 발송 상태가 언제 각각 바뀌는지 비교해본다. [ERP 실패·복구 실습](../production-lab.md#2-erp-실패와-복구)

## 먼저 답해보기

ERP가 이미 실적을 적용했는데 HTTP 응답만 유실됐다. 새 키로 한 번 더 보내면 어떤 일이 생길까? 같은 키로 보내면 누가 중복을 막아야 할까?

<details>
<summary>풀이</summary>

ERP가 이벤트 ID로 처리 이력을 확인한다면 새 키는 별도 이벤트로 인식되어 실적이 중복 적용될 수 있다. Dumm2는 같은 키로 재전송하고, ERP는 그 키를 저장해 이미 처리한 이벤트의 결과를 돌려줘야 한다. 이 리포의 WireMock 테스트에서 확인하는 범위는 Dumm2가 모든 시도에 같은 키를 전송하는 것까지다.

</details>

## Kafka를 붙일 시점

생산 완료 이벤트를 ERP 외에도 품질 집계와 리포트가 독립적으로 소비하고, 한 소비자가 멈춘 동안 쌓인 이벤트를 이어서 읽어야 할 때 Kafka가 맞는지 검토한다. `production.completed` 이벤트의 파티션 키는 작업지시 ID로 두어 같은 작업지시의 이벤트 순서를 유지하고, 이벤트 ID는 소비자가 중복 적용을 막는 데 쓴다. 먼저 소비자 둘을 붙여 한쪽을 멈췄다가 재개하고, 같은 이벤트를 다시 읽어도 결과가 한 번만 반영되는지 테스트한다. [Apache Kafka 이벤트와 파티션](https://kafka.apache.org/documentation/)

그다음 Debezium으로 DB 변경을 발행한다면, 상태가 계속 바뀌는 현재 ERP 발송 테이블과 발행용 이벤트를 분리한다. 발행용 Outbox에는 실적과 같은 트랜잭션에서 이벤트를 한 번 삽입하고, 소비자에게 전달할 필드를 저장한다. [Debezium Outbox Event Router](https://debezium.io/documentation/reference/stable/transformations/outbox-event-router.html)
