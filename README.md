# Dumm2

가상의 전기차 배터리 회사 **Dumm2 Factory**의 제조 운영 시스템을 처음부터 다시 만드는 프로젝트다. 셀 조립부터 화성·에이징, 등급 판정, 모듈·팩 조립, 출하까지의 현장 작업 실행(MES)과, 그 데이터를 근거로 품질 문제를 조사하는 AI Agent를 작은 단위로 하나씩 만든다.

**화면에서 생산오더를 선택하고, 적층기에 자재를 장착하고, 셀을 등록한 뒤 포장·실링, 트레이 적재, 프리에이징, 화성기 투입·반출, 에이징, 등급 판정까지 진행할 수 있다.** [오더 한 건을 보낸 뒤](#생산오더-보내-보기) [양극 롤 교체 전후의 셀을 비교해 보고](#양극-롤을-교체하면-이전-셀의-기록은-어떻게-될까) [그 셀을 등급 판정까지 진행해 본다](#화면에서-셀-하나를-등급-판정까지-진행하기).

**불량 요약** 탭은 최근 판정 결과를 집계하고, Claude API가 그 집계만 보고 쓴 아침 보고용 요약을 함께 보여 준다. demo 프로필에는 최근 2주 생산 이력이 들어 있어 [바로 요약해 볼 수 있다](#최근-불량을-llm으로-요약하기).

API로도 생산오더 수신부터 등급 판정까지 실행할 수 있다. 적층 시 발급한 셀 ID 하나로 생산오더, 적층기, 전극·분리막·파우치 필름·전해액 LOT를 조회하고, 같은 셀 ID로 현재 트레이 위치를 조회한다. 아래 API 예제는 빈 DB를 기준으로 한다.

| 문서 | 내용 |
|---|---|
| [공장 설정](docs/factory.md) | 제품, 공정 순서, 설비, 판정 기준 같은 Dumm2 Factory의 기준값 |
| [용어집](docs/glossary.md) | 배터리 공정 용어와 MES 용어 |
| [로드맵](docs/roadmap.md) | 만들 단위와 순서, 단위마다 배울 기술, 기술 결정 |
| [작업 방식](AGENTS.md) | 함께 만드는 규칙과 단위를 끝냈다고 보는 기준 |

## 구성

| 폴더 | 내용 | 주소 |
|---|---|---|
| `backend/` | Java 25, Spring Boot 4.2, Gradle(Kotlin DSL) | http://localhost:8080 |
| `agent/` | Python 3.13, FastAPI, Anthropic SDK, uv. MES DB를 읽어 집계하고 Claude API로 요약한다. | http://localhost:8000 |
| `frontend/` | React, TypeScript, Vite, Mantine, TanStack Query. Docker에서는 nginx가 서빙하고 `/api`, `/actuator`는 백엔드로, `/agent`는 Agent로 넘긴다. | http://localhost:3000 |
| `compose.yaml` | PostgreSQL 19, 백엔드, Agent, 프론트를 한 번에 띄운다. | DB: `localhost:5432` |

## 실행

필요한 것: Docker. 로컬에서 테스트하거나 개발 모드로 돌리려면 Java 25, Node 26, [uv](https://docs.astral.sh/uv/)도 필요하다.

처음 한 번, 로컬 설정 파일을 만든다. DB 계정과 비밀번호가 들어 있고 git에는 올라가지 않는다.

```bash
cp .env.example .env
```

전체를 띄운다.

```bash
docker compose up --build
```

프리에이징(기본 24시간)과 에이징(기본 168시간)을 각각 1분, 2분 대기로 시연하려면 처음부터 `DUMM2_BACKEND_PROFILE=demo docker compose up --build`로 실행한다. IntelliJ에서는 백엔드 실행 설정에 `SPRING_PROFILES_ACTIVE=demo`를 지정한다. 대기 시간은 [기본 설정](backend/src/main/resources/application.yaml)과 [demo 설정](backend/src/main/resources/application-demo.yaml)의 `dumm2.minimum-wait`에 있다. 이미 시작한 트레이는 설정을 바꿔도 원래 기한을 유지하므로 데모는 별도 개발 DB에서 진행한다. demo 프로필은 [최근 2주 생산 이력](backend/src/main/resources/db/sample/afterMigrate__sample_history.sql)(오더 `PO-2026-0101`~`0103`, 트레이 `TRAY-S01`~`S28`, 셀 `CELL-900001`부터 672개)도 함께 넣는다. 아래 예제가 쓰는 오더, 트레이, 셀 ID와 겹치지 않는다.

http://localhost:3000 을 열면 `서버: 정상`, `DB: 정상`과 생산오더 목록이 보인다. 아직 받은 오더가 없으면 빈 목록 안내가 나온다.

마이그레이션을 합치기 전에 만든 개발 DB가 있으면 Flyway가 검증 오류로 멈춘다. 그때는 DB 볼륨을 지우고 다시 띄운다.

```bash
docker compose down -v
```

### 생산오더 보내 보기

서버가 뜨면 다른 터미널을 열고 아래 API 예제를 같은 터미널에서 순서대로 실행한다.

ERP 대신 curl로 생산오더를 보낸다. 처음 보내면 `201`, 같은 오더를 다시 보내면 새로 만들지 않고 `200`이 온다. 화면에서 **새로고침**을 누르면 목록에 보인다.

```bash
curl -i -H 'Content-Type: application/json' -d '{"orderNo":"PO-2026-0001","productCode":"D2-P60","quantity":1200,"dueDate":"2027-01-15"}' http://localhost:3000/api/production-orders
```

화면과 같은 목록을 API로도 확인할 수 있다.

```bash
curl -i http://localhost:3000/api/production-orders
```

같은 오더번호로 수량만 바꿔 보내면 `409`가 오고, 처음 받은 오더는 그대로다.

```bash
curl -i -H 'Content-Type: application/json' -d '{"orderNo":"PO-2026-0001","productCode":"D2-P60","quantity":1500,"dueDate":"2027-01-15"}' http://localhost:3000/api/production-orders
```

등록되지 않은 제품 코드나 0 이하의 수량은 `400`이다. 등록된 제품은 `D2-P60`(셀), `D2-M12`(모듈), `D2-K96`(팩)이다.

```bash
curl -i -H 'Content-Type: application/json' -d '{"orderNo":"PO-2026-0002","productCode":"D2-X99","quantity":10,"dueDate":"2027-01-15"}' http://localhost:3000/api/production-orders
```

### 적층기로 셀 한 개 등록하기

위 오더를 받은 뒤 빈 적층기에 자재를 장착한다. `revision`은 변경 직전의 값이다. 이미 장착한 설비에서는 첫 조회 결과를 기준으로 맞춘다. 같은 LOT를 다시 보내면 번호가 그대로다.

```bash
api=http://localhost:3000/api
curl "$api/stackers/STK-01"
curl -i -X PUT -H 'Content-Type: application/json' -d '{"slot":"CATHODE","lot":"POS-A","revision":0}' "$api/stackers/STK-01/materials"
curl -i -X PUT -H 'Content-Type: application/json' -d '{"slot":"ANODE","lot":"NEG-A","revision":1}' "$api/stackers/STK-01/materials"
curl -i -X PUT -H 'Content-Type: application/json' -d '{"slot":"SEPARATOR","lot":"SEP-A","revision":2}' "$api/stackers/STK-01/materials"
```

적층 완료 시 확인한 세 LOT를 보낸다. 첫 등록은 `201`, 같은 요청의 재전송은 `200`이며 두 응답의 `cellId`가 같다. 다음 셀은 새 UUID를 사용한다. 중간에 자재가 바뀌면 이전 LOT로 보낸 신규 등록은 `409`다.

```bash
curl -i -H 'Content-Type: application/json' -d '{"orderNo":"PO-2026-0001","stackerCode":"STK-01","requestId":"12345678-1234-4000-8000-000000000001","cathodeLot":"POS-A","anodeLot":"NEG-A","separatorLot":"SEP-A"}' "$api/cells"
```

현재 장착 상태와 셀별 투입 이력을 각각 조회할 수 있다.

```bash
curl http://localhost:3000/api/stackers
curl 'http://localhost:3000/api/cells?orderNo=PO-2026-0001'
```

자재를 바꿔도 이미 등록한 셀의 LOT가 유지되는 이유는 두 작업의 저장 대상을 보면 알 수 있다.

| 화면 동작 | 서버 코드 | 저장되는 내용 |
|---|---|---|
| 장착·교체 | [StackerService.mount](backend/src/main/java/dev/moon5/dumm2/cell/StackerService.java) | `stacker`의 해당 자재 LOT와 변경 번호 |
| 셀 1개 등록 | [CellAssemblyService.assemble](backend/src/main/java/dev/moon5/dumm2/cell/CellAssemblyService.java) | 새 셀과 공정 이력, 등록 당시 설비 코드와 세 LOT |

장착 변경 번호가 지난 요청은 [설비 테스트](backend/src/test/java/dev/moon5/dumm2/cell/StackerApiTest.java)의 `staleReplacementIsRejected`에서 확인한다. 롤을 교체한 뒤 같은 셀 등록 요청을 다시 보내는 경우는 [적층 테스트](backend/src/test/java/dev/moon5/dumm2/cell/CellAssemblyApiTest.java)의 `retryAfterRollChangeReturnsTheOriginalMaterials`에서 확인한다.

### 탭 용접과 포장이 끝난 셀에 필름 LOT 기록하기

앞에서 받은 `cellId`를 `cell`에 넣는다. 상세 조회의 `stacking`에는 적층 때의 기록이 있고, 포장 전에는 `packagedAt`이 비어 있다.

```bash
cell=CELL-1
curl "$api/cells/$cell"
curl -i -X PUT -H 'Content-Type: application/json' -d '{"pouchFilmLot":"FILM-A"}' "$api/cells/$cell/packaging"
curl "$api/cells/$cell"
```

`FILM-A`로 다시 보내도 `packagedAt`은 같다. `FILM-B`로 바꾸면 `409`가 오고 원래 필름 LOT가 남는다.

### 전해액을 넣고 1차 실링 완료하기

같은 셀에 전해액 LOT를 기록한다. 포장 전의 셀로 먼저 시도하면 `409`다. 포장을 마쳤다면 `200`과 함께 `electrolyteLot`, `sealedAt`이 보인다.

```bash
curl -i -X PUT -H 'Content-Type: application/json' -d '{"electrolyteLot":"EL-A"}' "$api/cells/$cell/sealing"
curl "$api/cells/$cell"
```

### 이 셀은 어느 공정까지 마쳤을까?

```bash
curl "$api/cells/$cell/history"
```

적층 직후에는 `STACKING` 한 건만 보인다. 위 예제를 실링까지 진행했다면 다음처럼 세 건이 나온다. 시각은 예시다.

```json
[
  {"processCode":"STACKING","completedAt":"2026-12-16T00:00:00Z"},
  {"processCode":"PACKAGING","completedAt":"2026-12-16T00:10:00Z"},
  {"processCode":"SEALING","completedAt":"2026-12-16T00:20:00Z"}
]
```

같은 전해액 LOT로 실링 요청을 반복해도 마지막 완료 시각과 이력 건수는 그대로다. 자재 LOT와 설비는 `GET /api/cells/{cellId}`에서 확인한다.

### 셀이 어느 트레이 몇 번 칸에 있을까?

1차 실링한 셀을 `TRAY-01`의 7번 칸에 넣는다. `TRAY-01`과 `TRAY-02`는 각각 1번부터 24번까지 있다.

```bash
curl -i -X PUT -H 'Content-Type: application/json' -d "{\"cellId\":\"$cell\"}" "$api/trays/TRAY-01/slots/7"
curl "$api/cells/$cell/tray-slot"
curl "$api/trays/TRAY-01"
```

셀 위치(`tray-slot`)와 트레이 목록의 `slotNo`가 7인 항목에서 같은 셀 ID와 적재 시각을 확인한다. 빈 칸의 `cellId`와 `loadedAt`은 `null`이다. 같은 셀을 8번 칸에 넣으려 하면 `409`가 오고 7번 칸에 그대로 남는다. 아직 담지 않은 셀의 위치를 조회하면 `404`가 온다. 셀 위치는 셀 상세가 아니라 트레이 API가 답한다. 셀 패키지는 다음 공정인 트레이를 모르고, 트레이 패키지만 셀을 안다.

```bash
curl -i -X PUT -H 'Content-Type: application/json' -d "{\"cellId\":\"$cell\"}" "$api/trays/TRAY-01/slots/8"
```

### 트레이 프리에이징 시작·완료하기

위에서 셀 한 개를 넣은 트레이로 진행한다. 실제 작업자는 트레이를 대기 구역으로 옮기면서 시작을 등록한다. 이때부터 빈 칸에도 다른 셀을 추가할 수 없다.

```bash
aging="$api/trays/TRAY-01/pre-aging"
curl -i "$aging"
curl -i -X PUT "$aging/start"
curl -i -X PUT "$aging/complete"
```

최초 상태는 `NOT_STARTED`다. 시작하면 `IN_PROGRESS`와 시작 수량(`cellCountAtStart`), 시작 시각(`startedAt`), 완료 가능 시각(`readyAt`)을 받는다. 곧바로 완료하면 `409`가 온다. 같은 시작 요청을 다시 보내도 대기 시간이 초기화되지 않는다.

`readyAt`에 도달하면 조회 결과가 `READY_TO_COMPLETE`가 된다. 이때 아래 명령으로 완료하면 `COMPLETED`와 최초 `completedAt`이 남는다.

```bash
curl -i "$aging"
curl -i -X PUT "$aging/complete"
curl -i "$aging"
```

[프리에이징 통합 테스트](backend/src/test/java/dev/moon5/dumm2/tray/TrayPreAgingApiTest.java)는 테스트용 시계로 24시간 직전과 정각을 검증한다. 대기하지 않고 테스트하려면 저장소 루트에서 실행한다.

```bash
cd backend && ./gradlew test --tests '*TrayPreAgingApiTest'
```

### 화성기에 넣고 빼기

프리에이징을 완료한 트레이를 화성기 `FRM-01`의 3번 칸에 넣는다. 화성기는 `FRM-01`~`FRM-04`이고 칸은 1~8번이다. 화성기별 칸 현황에서 3번 칸에 `TRAY-01`이 보인다.

```bash
curl -i -X PUT -H 'Content-Type: application/json' -d '{"machineCode":"FRM-01","positionNo":3}' "$api/trays/TRAY-01/formation/track-in"
curl "$api/formation-machines"
```

프리에이징을 마치지 않은 트레이, 다른 트레이가 있는 칸, 이미 투입한 트레이를 다른 칸에 넣으려 하면 `409`다. 같은 칸으로 다시 보내면 최초 투입 시각을 돌려준다.

충전이 끝나면 반출한다. 상태가 `TRACKED_OUT`이 되고 3번 칸은 다시 비지만, 이 트레이가 3번 칸에 있었다는 기록은 남는다.

```bash
curl -i -X PUT "$api/trays/TRAY-01/formation/track-out"
curl "$api/trays/TRAY-01/formation"
```

### 에이징 168시간 채우기

반출한 트레이로 에이징을 시작한다. 프리에이징과 같은 방식으로 `readyAt`(시작 + 168시간) 전에는 완료할 수 없다. 화성기에서 반출하기 전에 시작하면 `409`다.

```bash
curl -i -X PUT "$api/trays/TRAY-01/aging/start"
curl -i "$api/trays/TRAY-01/aging"
curl -i -X PUT "$api/trays/TRAY-01/aging/complete"
```

[화성 테스트](backend/src/test/java/dev/moon5/dumm2/tray/TrayFormationApiTest.java)는 두 트레이가 같은 칸에 동시에 들어오는 경우를, [에이징 테스트](backend/src/test/java/dev/moon5/dumm2/tray/TrayAgingApiTest.java)는 168시간 직전과 정각을 검증한다.

```bash
cd backend && ./gradlew test --tests '*TrayFormationApiTest' --tests '*TrayAgingApiTest'
```

### 등급 판정하고 기준 바꾸기

에이징을 완료한 트레이의 셀에 측정값 세 개(용량 Ah, 내부저항 mΩ, 자가방전 K값 mV/일)를 보낸다. [판정 기준 v1](docs/factory.md#등급-판정-기준-v1)에서는 용량 59.50 Ah가 B라서 셀은 B다. 응답에 적용한 기준 버전(`ruleVersion`)과 A가 되지 못한 이유(`reasons`)가 나온다.

```bash
curl "$api/grading-rules/current"
curl -i -X PUT -H 'Content-Type: application/json' -d '{"capacityAh":59.50,"acirMilliohm":0.750,"selfDischargeMvPerDay":0.080}' "$api/cells/$cell/grading"
```

에이징을 완료하기 전이거나 트레이에 담지 않은 셀이면 `409`다. 같은 측정값을 다시 보내면 처음 판정을 돌려주고, 다른 값이면 `409`다.

품질 담당자가 용량 A 기준을 59.50 Ah로 낮춘 v2를 등록한다. `basedOnVersion`은 보고 고친 기준의 버전이다. 다른 사람이 먼저 v2를 등록했으면 `409`다. 이미 판정한 셀은 v1과 B를 그대로 보여 준다. 이 셀은 기준이 바뀐 지금도 그때의 기준으로 같은 판정을 다시 계산할 수 있다.

```bash
curl -i -X POST -H 'Content-Type: application/json' -d '{"basedOnVersion":1,"thresholds":{"capacityMinA":59.50,"capacityMinB":59.00,"acirMaxA":0.800,"acirMaxB":1.000,"selfDischargeMaxA":0.100,"selfDischargeMaxB":0.200}}' "$api/grading-rules"
curl "$api/cells/$cell/grading"
```

같은 측정값의 셀을 v2 이후에 판정하면 A가 나온다. [판정 테스트](backend/src/test/java/dev/moon5/dumm2/grading/CellGradingApiTest.java)가 이 경우와 같은 셀의 동시 판정을 확인하고, [판정 규칙 테스트](backend/src/test/java/dev/moon5/dumm2/grading/ThresholdsTest.java)는 DB 없이 경계값을 확인한다.

```bash
cd backend && ./gradlew test --tests '*ThresholdsTest' --tests '*CellGradingApiTest' --tests '*GradingRuleApiTest'
```

### 최근 불량을 LLM으로 요약하기

품질 담당자는 아침마다 지난 며칠의 판정 결과에서 달라진 점을 찾아 보고한다. **불량 요약** 탭에서 기간을 고르고 **요약 만들기**를 누르면, Agent 서비스가 MES DB에서 이번 기간과 직전 같은 길이 기간의 등급 분포, 측정 항목별 불합격 수, 자재 LOT·설비별 불량률을 SQL로 집계한다. Claude는 그 집계만 받아 결론 한 줄, 관찰, 확인할 일을 쓴다. 화면은 요약과 집계 표, 사용한 모델과 토큰 수를 같이 보여 준다.

Claude API를 부르려면 `.env`의 `ANTHROPIC_API_KEY`에 키를 넣고 띄운다. 키가 없으면 집계 표만 보이고, 요약 자리에 "LLM 인증 정보가 없습니다"가 나온다. LLM 호출이 다른 이유로 실패해도 마찬가지로 집계와 실패 이유를 함께 보여 준다.

```bash
DUMM2_BACKEND_PROFILE=demo docker compose up --build
```

```bash
curl -i -H 'Content-Type: application/json' -d '{"days":7}' http://localhost:3000/agent/defect-summaries
```

demo 이력에서는 최근 7일 불량률이 직전 7일의 0%보다 높게 나오고, 불량이 모두 자가방전 항목이며, 분리막 `SEP-B01`과 적층기 `STK-02`의 불량률이 높다. 같은 시기에 전해액도 `EL-102`로 바뀌었지만 그 전해액을 쓴 `STK-01` 셀은 정상이라 불량률이 낮게 나온다. 요약이 이 숫자와 다르게 말하면 집계 표가 기준이다.

호출마다 모델, 토큰 수, 걸린 시간, 결과를 `llm_call` 테이블에 남긴다. 실패한 호출도 남는다.

```bash
docker compose exec db sh -c 'psql -U "$POSTGRES_USER" -d dumm2 -c "SELECT called_at, outcome, error_type, served_model, input_tokens, output_tokens, latency_ms FROM llm_call ORDER BY id DESC LIMIT 5"'
```

[집계 테스트](agent/tests/test_facts.py)는 demo 이력으로 위 숫자를 확인하고, [요약 테스트](agent/tests/test_summary.py)는 Claude API 대신 가짜 HTTP 응답으로 요청 형태와 거절·잘림·오류 처리를 확인한다.

```bash
cd agent && uv run pytest
```

### 백엔드 코드 읽기

코드를 읽을 때는 [적층 실적 등록](backend/src/main/java/dev/moon5/dumm2/cell/CellAssemblyService.java)의 `assemble`에서 시작한다. 이어서 [셀 공정 처리](backend/src/main/java/dev/moon5/dumm2/cell/CellProcessService.java)의 `recordPackaging` → `recordSealing`을 따라간다. 여기까지가 `cell` 패키지(조립)다. `tray` 패키지(활성화)는 [트레이 적재](backend/src/main/java/dev/moon5/dumm2/tray/TrayLoadingService.java)의 `loadIntoTray`에서 시작한다. 셀 패키지가 밖에 공개한 [실링 확인](backend/src/main/java/dev/moon5/dumm2/cell/SealedCells.java)만 불러 셀을 잠근다. 이어서 [프리에이징](backend/src/main/java/dev/moon5/dumm2/tray/TrayPreAgingService.java) → [화성](backend/src/main/java/dev/moon5/dumm2/tray/TrayFormationService.java) → [에이징](backend/src/main/java/dev/moon5/dumm2/tray/TrayAgingService.java) 순서로 읽는다. [적재 테스트](backend/src/test/java/dev/moon5/dumm2/tray/TrayLoadingApiTest.java)에서 두 셀이 한 칸을 요청할 때와 한 셀이 두 칸을 요청할 때 각각 어느 행이 겹치는지 비교해 본다. `grading` 패키지(등급 판정)는 [판정 기준](backend/src/main/java/dev/moon5/dumm2/grading/Thresholds.java)의 `judge`에서 시작한다. DB 없이 계산만 한다. 이어서 [셀 판정](backend/src/main/java/dev/moon5/dumm2/grading/CellGradingService.java)의 `grade`가 트레이 패키지의 [에이징 확인](backend/src/main/java/dev/moon5/dumm2/tray/AgedCells.java)으로 셀을 잠그고 현재 기준으로 판정하는 과정을, [기준 등록](backend/src/main/java/dev/moon5/dumm2/grading/GradingRuleService.java)의 `register`가 생산오더 수신과 같은 방식으로 버전 경쟁을 처리하는 과정을 읽는다.

### 양극 롤을 교체하면 이전 셀의 기록은 어떻게 될까?

1. [생산오더 보내 보기](#생산오더-보내-보기)의 첫 번째 명령만 실행하고 **생산오더·적층** 탭에서 **새로고침**을 누른다. **적층 실적 등록**에서 셀 생산오더 `PO-2026-0001`을 고른다.
2. **작업 적층기**에서 `STK-01`을 선택한다. 각 자재의 **장착**을 눌러 양극 롤 `POS-A`, 음극 롤 `NEG-A`, 분리막 `SEP-A`를 하나씩 입력하고 **저장**한다. 이미 장착한 자재의 값이 다르면 **교체**를 쓴다. 세 자리가 모두 채워져야 셀을 등록할 수 있다.
3. **셀 1개 등록**을 누르고 이력에서 발급된 셀 ID를 확인한다. 양극 롤만 **교체**해 `POS-B`를 저장한 뒤 셀을 한 개 더 등록한다.
4. 브라우저를 새로고침하고 같은 오더를 고른다. **셀 등록 이력**에서 방금 만든 두 셀을 비교한다. 새 셀이 위에 보인다.

| 셀 | 양극 롤 | 음극 롤 | 분리막 |
|---|---|---|---|
| 교체 후 | POS-B | NEG-A | SEP-A |
| 교체 전 | POS-A | NEG-A | SEP-A |

처음에 비어 있던 설비라면 세 자재를 장착했을 때 **장착 변경 번호**(`revision`)는 3이다. 첫 셀을 등록해도 3이고 양극을 교체하면 4가 된다. 두 번째 셀을 등록해도 4다. 설비 위쪽의 숫자는 자재 장착 상태가 바뀐 횟수이고, 아래 **셀 등록 이력**의 수량은 오더에 등록된 셀 수다.

### 같은 오더를 두 적층기가 나눠 처리하기

같은 오더에서 **작업 적층기**를 `STK-02`로 바꾼다. 처음에는 세 자리가 모두 미장착이다. 양극 `POS-C`, 음극 `NEG-B`, 분리막 `SEP-B`를 장착하고 한 개를 등록한다. 다시 `STK-01`을 선택하면 양극 `POS-B`가 남아 있다. **셀 등록 이력**에는 두 적층기에서 만든 셀이 모두 보인다. 빈 오더에서 위 순서대로 진행했다면 1호기 두 개, 2호기 한 개로 총 세 개다.

### 화면에서 셀 하나를 등급 판정까지 진행하기

demo 프로필로 띄우면 기다리는 시간이 3분이면 된다. 위에서 등록한 셀 ID(예: `CELL-1`)로 진행한다. 화면 위쪽 탭이 공정 순서다. 보던 탭은 주소(`#tray` 등)에 남아 새로고침해도 그대로 열린다.

1. **포장·실링** 탭에서 셀 ID를 넣고 **셀 조회**를 누른다. 파우치 필름 `FILM-A`로 **포장 등록**, 전해액 `EL-A`로 **실링 등록**을 차례로 누른다. 포장 전에는 실링 버튼이 잠겨 있다.
2. **트레이 공정** 탭에서 `TRAY-01`을 고르고 셀 ID와 빈 칸을 골라 **트레이에 담기**를 누른다. 24칸 중 담은 칸에 셀 ID가 보인다.
3. **프리에이징 시작**을 누른다. 이때부터 셀을 더 담을 수 없다. 완료 가능 시각이 지나면 상태가 **완료 가능**으로 바뀌고 **프리에이징 완료**를 누를 수 있다.
4. **화성**에서 화성기와 빈 칸을 골라 **화성기 투입**, 이어서 **화성기 반출**을 누른다.
5. **에이징 시작**을 누르고, 완료 가능 시각이 지나면 **에이징 완료**를 누른다.
6. **등급 판정** 탭에서 현재 판정 기준을 확인한다. 셀 ID를 넣고 **셀 조회**를 누른 뒤 용량 `59.50`, 내부저항 `0.750`, 자가방전 `0.080`으로 **판정**을 누른다. 등급 B와 판정 기준 v1, 용량이 A에 못 미친다는 이유가 보인다. [등급 판정하고 기준 바꾸기](#등급-판정하고-기준-바꾸기)의 v2 등록 명령을 실행한 뒤 브라우저를 새로고침하면 기준이 v2로 바뀌어 있고, 이 셀은 여전히 v1의 B로 보인다.

대기 중인 단계는 10초마다 상태를 다시 읽는다. 순서를 건너뛰면 버튼이 잠겨 있고, 서버가 거절하면 그 이유가 화면 아래에 보인다.

### 셀 등록 결과가 불확실할 때

- **응답을 받지 못했다면** 화면에 표시된 최초 요청을 확인하고 **같은 요청 다시 확인**을 누른다. [화면의 `register()`](frontend/src/features/cell-assembly/CellAssembly.tsx)는 처음 보낸 요청 ID와 설비 코드, LOT를 그대로 사용한다. [서버의 `assemble()`](backend/src/main/java/dev/moon5/dumm2/cell/CellAssemblyService.java)은 해당 오더와 요청 ID로 저장한 셀이 있으면 그 셀의 적층 이력과 대조한다. 그사이 롤을 바꿨어도 같은 요청이면 기존 셀 ID를 돌려준다. 서버가 계속 응답하지 않으면 **확인 그만두기**로 빠져나올 수 있다. 이때 요청 ID는 버리고 셀 등록 이력을 다시 읽으므로, 이력에 셀이 생겼는지 보고 새로 등록한다.
- **서버에서 자재 교체로 거절했다면** 자동으로 다시 조회한 설비 LOT를 실물과 대조한다. 실적을 새로 등록하면 새 요청 ID가 발급된다.
- 요청 ID는 메모리에만 있다. 결과를 확인하기 전에 페이지를 새로 열었다면 중복 등록을 피하도록 셀 등록 이력부터 확인한다.

### 실패 화면 보기

생산오더 목록은 **새로고침**으로 다시 조회한다. DB를 멈춘 뒤 목록을 새로고침하면 마지막 조회 결과와 경고가 함께 보인다. 처음부터 조회에 실패했다면 오류만 보인다. DB를 다시 켜고 새로고침하면 최신 목록으로 돌아온다.

DB만 멈춰서 실패 화면을 본다. 화면에서 **다시 확인**을 누르면 `DB: 연결 안 됨`이 보인다.

```bash
docker compose stop db
```

다시 켠다.

```bash
docker compose start db
```

내린다. 뒤에 `-v`를 붙이면 DB 데이터도 지운다.

```bash
docker compose down
```

## 테스트와 검사

main 푸시와 PR마다 GitHub Actions([CI](.github/workflows/ci.yaml))가 아래 검사를 모두 돌린다. 로컬에서도 같은 명령으로 확인한다.

백엔드: Error Prone을 켠 컴파일, 테스트, Spotless 형식 검사. 테스트는 Testcontainers로 실제 PostgreSQL을 띄우므로 Docker가 켜져 있어야 한다.

```bash
cd backend && ./gradlew build
```

테스트 실행 중 Hibernate SQL을 보려면 IntelliJ 테스트 실행 설정에 `SPRING_PROFILES_ACTIVE=sql`을 넣는다. 실제 바인딩 값도 필요하면 로컬 테스트에서만 `SQL_BIND_LOG_LEVEL=TRACE`를 추가한다. [SQL 로그 설정](backend/src/test/resources/application-sql.yaml)은 테스트 환경에서만 읽는다. 아래 명령은 저장소 루트에서 자재 교체 테스트 한 건을 다시 실행한다.

```bash
cd backend && SPRING_PROFILES_ACTIVE=sql ./gradlew test --tests '*CellAssemblyApiTest.retryAfterRollChangeReturnsTheOriginalMaterials' --rerun --info
```

프론트: ESLint, Prettier 형식 검사, 테스트, 타입 검사와 빌드.

```bash
cd frontend && npm ci && npm run lint && npm run format:check && npm test && npm run build
```

Agent: Ruff 린트와 형식 검사, 테스트. 테스트는 Testcontainers로 PostgreSQL을 띄우고 `backend`의 Flyway SQL을 같은 순서로 적용하므로 Docker가 켜져 있어야 한다. Claude API는 부르지 않는다.

```bash
cd agent && uv sync && uv run ruff check . && uv run ruff format --check . && uv run pytest
```

모든 파일: [.editorconfig](.editorconfig) 규칙(줄 끝 LF, 파일 끝 줄바꿈, 줄 끝 공백 없음).

```bash
docker run --rm -v "$PWD:/check:ro" -e GIT_CONFIG_COUNT=1 -e GIT_CONFIG_KEY_0=safe.directory -e GIT_CONFIG_VALUE_0=/check mstruebing/editorconfig-checker:4.0.2
```

형식이 틀렸을 때 자동으로 고친다.

```bash
cd backend && ./gradlew spotlessApply
```

```bash
cd frontend && npm run format
```

```bash
cd agent && uv run ruff format .
```

## 개발 모드

DB만 Docker로 띄우고, 백엔드와 프론트는 로컬에서 돌린다. 프론트를 고치면 브라우저에 바로 반영된다.

```bash
docker compose up -d db
```

백엔드는 `.env`의 계정과 비밀번호를 환경 변수로 읽어 와서 실행한다.

```bash
cd backend && set -a && source ../.env && set +a && ./gradlew bootRun
```

```bash
cd frontend && npm run dev
```

Agent도 같은 `.env`를 읽어 실행한다. 로컬에서는 `ANTHROPIC_API_KEY` 대신 `ant auth login`(Claude Console 로그인)으로 받은 인증 정보도 쓴다.

```bash
cd agent && set -a && source ../.env && set +a && uv run dumm2-agent
```

## 이전 구현

이전 Dumm2(선풍기 모터 라인 MES, Kubernetes·GitOps 배포)는 git 태그 `legacy-v1`에 있다.
