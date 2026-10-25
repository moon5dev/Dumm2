# ControlPlan.addItem() / approve() 코드 읽기

`ControlPlan`의 규칙 코드를 한 줄씩 풀어 쓴 메모. 다시 열었을 때 이 문서부터 읽고 코드를 보면 된다.

관련 파일
- 구현: `src/main/java/dev/moon5/minimes/controlplan/domain/ControlPlan.java`
- 명세: `src/test/java/dev/moon5/minimes/controlplan/domain/ControlPlanTest.java` (테스트 10개)

## 0. 전체 그림

관리계획서에는 두 종류의 규칙이 있다.

| 시점 | 메서드 | 성격 |
|---|---|---|
| 작성 중 | `addItem()` | 행을 담을 때마다 확인. 값이 틀린 걸 **그 자리에서** 막는다 |
| 승인할 때 | `approve()` | 문서 전체가 완결됐는지 **한 번에** 확인 |

왜 나눴나: 작성 중에는 순서가 들쭉날쭉하다. 공정을 먼저 넣고 규격을 나중에 채우기도 한다. 그래서 "빠진 게 없는지"는 효력이 생기는 승인 시점에 본다. 반대로 "이 라우팅 공정이 아니다" 같은 명백한 오류는 담는 순간 막는 게 낫다.

## 1. addItem() — 행을 담을 때

```java
if (status != RevisionStatus.DRAFT) throw new IllegalStateException(...);
```
승인된 문서를 고치면 그 문서로 이미 생산한 기록의 판정 근거가 흔들린다. 그래서 변경은 새 리비전으로만 한다. `Routing.addOperation()`과 같은 패턴.

```java
RoutingOperation step = item.getRoutingOperation();
if (step == null) throw new IllegalArgumentException(...);
```
행은 "어느 공정의" 규격인지를 반드시 가리켜야 한다. 뒤 검사들이 `step`을 쓰므로 여기서 먼저 막아 NPE를 피한다.

```java
if (!isStepOfOurRouting(step)) throw new IllegalArgumentException(...);
```
이 관리계획서는 특정 라우팅 리비전을 참조한다. 그 라우팅의 공정이 아닌 걸 담으면 "DM-100 계획서에 스테이터 권선 공정의 규격"처럼 말이 안 되는 문서가 된다.

```java
String key = itemKey(item);
if (items.stream().anyMatch(existing -> itemKey(existing).equals(key))) throw ...;
```
같은 공정의 같은 측정 항목이 두 번 들어오면 규격이 두 개가 되어 어느 걸로 판정할지 알 수 없다. DB에도 유니크 제약이 있지만, 저장(flush) 시점에 DB 예외로 터지면 원인 파악이 어렵다. 그래서 도메인에서 즉시 막는다.

> `anyMatch`는 "조건을 만족하는 게 하나라도 있나"를 묻는 스트림 메서드. 하나 찾으면 바로 멈춘다.

```java
item.assignTo(this);
items.add(item);
```
양방향 연관이라 **양쪽을 같이 채운다.** 리스트에만 넣으면 FK(`control_plan_id`)가 null이라 저장되지 않는다.

## 2. approve() — 검사 순서

```java
1) approver 비었나          → IllegalArgumentException   (호출자가 잘못 넘김)
2) effectiveFrom 비었나     → IllegalArgumentException
3) status가 DRAFT인가       → IllegalStateException      (객체 상태 때문에 안 됨)
4) routing이 APPROVED인가   → IllegalStateException
5) verifyItemsBelongToTheirOperation()
6) verifyEveryCharacteristicHasItem()
7) verifyVariableItemsHaveLimit()
   ─── 여기까지 전부 통과한 뒤에야 ───
8) status / approvedBy / approvedAt / effectiveFrom 대입
```

두 가지 원칙이 들어 있다.

- **예외 타입**: 인자가 잘못된 건 `IllegalArgumentException`, 지금 상태로는 할 수 없는 건 `IllegalStateException`. `judge()`의 null 측정값, `Routing.approve()`와 같은 기준.
- **검증 먼저, 변경은 마지막**: 중간에 예외가 나도 객체가 반쯤 승인된 상태로 남지 않는다.

4번(라우팅이 APPROVED여야 함)의 이유: 아직 확정되지 않은 공정 흐름에 규격을 붙여 효력을 줄 수는 없다. 라우팅이 바뀌면 공정이 추가·삭제될 수 있으니 규격이 붕 뜬다.

## 3. verifyItemsBelongToTheirOperation() — 행과 항목이 엇갈렸나

```java
for (ControlPlanItem item : items) {
    String operationOfStep = item.getRoutingOperation().getOperation().getCode();
    String operationOfCharacteristic = item.getCharacteristic().getOperation().getCode();
    if (!operationOfStep.equals(operationOfCharacteristic)) throw ...;
}
```

행은 FK 두 개로 "어느 공정 / 무엇을 재는지"를 가리킨다. 그런데 측정 항목은 **원래 어느 공정의 항목인지**를 자기도 알고 있다(`operation_characteristic.operation_id`).

그래서 양쪽에서 공정을 꺼내 비교한다.

```
행이 달린 공정:      30 나사 체결 → OP-SCREW
행이 가리킨 항목:    소음         → OP-EOL      ← 엇갈렸다
```

나사 체결 공정에서 소음을 잰다는 말이 되므로 거부한다. 테스트 `characteristicMustBelongToOperation`이 이 경우다.

왜 객체 비교(`==`, `equals`)가 아니고 `getCode()`인가: 엔티티에 `equals`를 구현하지 않아서 `equals`는 참조 비교가 된다. 테스트에서는 같은 객체라 통과하지만, DB에서 읽어오면 지연 로딩 프록시가 끼어 다른 인스턴스일 수 있다. 공정 코드는 유니크하고 바뀌지 않으니 안전하다.

## 4. verifyEveryCharacteristicHasItem() — 빠진 규격이 있나

가장 어려운 검사. **라우팅이 요구하는 항목 전부**에 규격 행이 있는지 본다.

```java
Set<String> covered = items.stream().map(ControlPlan::itemKey).collect(Collectors.toSet());

for (RoutingOperation step : routing.getOperations()) {
    for (OperationCharacteristic characteristic : step.getOperation().getCharacteristics()) {
        if (!covered.contains(key(step, characteristic))) throw ...;
    }
}
```

읽는 순서는 이렇다.

1. **내가 가진 행들을 키 집합으로 만든다.** `items`를 돌면서 "30공정의 체결 토크" 같은 키를 뽑아 `Set`에 담는다.
2. **라우팅이 요구하는 항목을 이중 루프로 훑는다.** 라우팅의 공정마다, 그 공정의 공정 마스터에 정의된 측정 항목마다.
3. 요구되는 키가 집합에 없으면 규격이 빠진 것이다.

```
라우팅이 요구하는 것          내가 가진 것
30공정 - 체결 토크      ✅   30공정 - 체결 토크
40공정 - 무부하 전류    ❌   (없음)  → "규격이 정해지지 않은 측정 항목이 있습니다: 40공정 - 무부하 전류"
40공정 - 회전수         ❌
```

**왜 `Set`을 먼저 만드나:** 이중 루프 안에서 매번 `items.stream().anyMatch(...)`를 돌리면 요구 항목 수 × 보유 행 수만큼 비교한다. `Set`은 한 번 만들어두면 조회가 상수 시간이다. 공정 5개 × 항목 3개 정도면 체감 차이는 없지만, 반도체처럼 공정이 수백 개면 의미가 커진다. 패턴으로 익혀두면 좋다.

> `items.stream().map(ControlPlan::itemKey).collect(Collectors.toSet())`
> = 각 행을 키 문자열로 바꿔서 중복 없는 집합으로 모은다.
> `ControlPlan::itemKey`는 `item -> itemKey(item)`의 축약형(메서드 참조).

## 5. verifyVariableItemsHaveLimit() — 계량형에 규격이 있나

```java
boolean variable = item.getCharacteristic().getType() == CharacteristicType.VARIABLE;
if (variable && item.getLsl() == null && item.getUsl() == null) throw ...;
```

계량형(숫자로 재는 항목)인데 상한도 하한도 없으면 `judge()`가 무조건 OK를 돌려준다. 벗어날 기준이 없으니까. 그런 행이 승인된 문서에 있으면 "검사하는 척만 하는 공정"이 된다. 그래서 승인 단계에서 막는다.

계수형(합/부)은 규격값이 없는 게 정상이므로 검사하지 않는다.

## 6. itemKey() / key() — 왜 문자열 키인가

```java
private static String key(RoutingOperation step, OperationCharacteristic characteristic) {
    return step.getSeq() + "@" + characteristic.getOperation().getCode() + "#" + characteristic.getSeq();
}
```

예: `30@OP-SCREW#1` = "30공정의, OP-SCREW 공정에 정의된 1번 항목"

세 가지 후보가 있었고 각각 문제가 있었다.

| 방법 | 문제 |
|---|---|
| `id` 비교 | 저장 전에는 null이다. 테스트는 DB 없이 돈다 |
| `equals` | 엔티티에 구현하지 않았다. 참조 비교라 프록시가 끼면 틀린다 |
| 이름 비교 | 측정 항목 이름에는 유니크 제약이 없다 |

그래서 **업무 키**를 조합했다. 공정 순서는 라우팅 안에서 유니크하고(`(routing_id, seq)`), 항목 순서는 공정 안에서 유니크하다(`(operation_id, seq)`). 공정 코드까지 넣은 이유는, 다른 공정의 1번 항목과 섞이지 않게 하려는 것이다. (테스트에서 체결 토크와 소음이 둘 다 `seq = 1`이다.)

## 다음에 볼 거리

- 엔티티 `equals`/`hashCode`를 id 기준으로 구현하면 이 문자열 키가 필요 없어진다. 대신 저장 전 객체를 어떻게 다룰지 정해야 한다.
- 서비스로 올라갈 규칙: 같은 code의 기존 APPROVED → OBSOLETE, 품목당 기본 관리계획서 하나. 둘 다 다른 행을 조회해야 하므로 엔티티 밖이다.
