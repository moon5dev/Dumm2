# Dumm2

가상의 전기차 배터리 회사 **Dumm2 Factory**의 제조 운영 시스템을 처음부터 다시 만드는 프로젝트다. 셀 조립부터 화성·에이징, 등급 판정, 모듈·팩 조립, 출하까지의 현장 작업 실행(MES)과, 그 데이터를 근거로 품질 문제를 조사하는 AI Agent를 작은 단위로 하나씩 만든다.

**화면에서 생산오더를 선택하고, 적층기에 자재를 장착하고, 셀별 적층 실적을 등록·조회할 수 있다.** [오더 한 건을 보낸 뒤](#생산오더-보내-보기) [양극 롤 교체 전후의 셀을 비교해 본다](#양극-롤을-교체하면-이전-셀의-기록은-어떻게-될까).

API로는 생산오더 수신부터 트레이 프리에이징 완료까지 실행할 수 있다. 적층 시 발급한 셀 ID 하나로 생산오더, 적층기, 전극·분리막·파우치 필름·전해액 LOT와 현재 트레이 위치를 조회한다. 아래 API 예제는 빈 DB를 기준으로 한다.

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
| `frontend/` | React, TypeScript, Vite, Mantine, TanStack Query. Docker에서는 nginx가 서빙하고 `/api`, `/actuator`를 백엔드로 넘긴다. | http://localhost:3000 |
| `compose.yaml` | PostgreSQL 19, 백엔드, 프론트를 한 번에 띄운다. | DB: `localhost:5432` |

## 실행

필요한 것: Docker. 로컬에서 테스트하거나 개발 모드로 돌리려면 Java 25와 Node 26도 필요하다.

처음 한 번, 로컬 설정 파일을 만든다. DB 계정과 비밀번호가 들어 있고 git에는 올라가지 않는다.

```bash
cp .env.example .env
```

V5에서 올릴 때는 기존 백엔드 인스턴스를 먼저 중지한다. V6은 기존 셀과 트레이 위치를 보존하면서 조립 실적을 별도 이력으로 옮긴다. 이전 백엔드는 새 스키마에서 동작하지 않는다. 보존할 데이터가 있다면 배포 전 백업을 준비한다. [이관 절차와 검증 방법](docs/roadmap.md#1-3b-셀별-조립-이력)을 참고한다.

전체를 띄운다.

```bash
docker compose up --build
```

프리에이징까지 1분 대기로 시연하려면 처음부터 `DUMM2_BACKEND_PROFILE=demo docker compose up --build`로 실행한다. IntelliJ에서는 백엔드 실행 설정에 `SPRING_PROFILES_ACTIVE=demo`를 지정한다. 기본 대기 시간은 24시간이다. 이미 시작한 트레이는 프로필을 바꿔도 원래 기한을 유지하므로 데모는 별도 개발 DB에서 진행한다.

http://localhost:3000 을 열면 `서버: 정상`, `DB: 정상`과 생산오더 목록이 보인다. 아직 받은 오더가 없으면 빈 목록 안내가 나온다.

기존 개발 DB에서 Flyway 체크섬 오류가 난다면 제품 시드를 분리하기 전의 V1이 적용됐을 수 있다. 기존 데이터를 보존하려면 먼저 해당 Compose 프로젝트를 `docker compose down`으로 내리고 새 프로젝트 이름으로 `docker compose -p dumm2-demo up --build`를 실행한다. 새 프로젝트는 별도 볼륨을 사용한다.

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

장착 변경 번호가 지난 요청은 [설비 테스트](backend/src/test/java/dev/moon5/dumm2/cell/StackerApiTest.java)의 `acceptsRepeatOfSameLotButRejectsStaleReplacement`에서 확인한다. 롤을 교체한 뒤 같은 셀 등록 요청을 다시 보내는 경우는 [적층 테스트](backend/src/test/java/dev/moon5/dumm2/cell/CellAssemblyApiTest.java)의 `changingOneRollPreservesPreviousCellsAndReplaysTheOriginalRequest`에서 확인한다.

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
curl "$api/cells/$cell"
curl "$api/trays/TRAY-01"
```

셀 상세의 `traySlot`과 트레이 목록의 `slotNo`가 7인 항목에서 같은 셀 ID와 적재 시각을 확인한다. 빈 칸의 `cellId`와 `loadedAt`은 `null`이다. 같은 셀을 8번 칸에 넣으려 하면 `409`가 오고 7번 칸에 그대로 남는다.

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

`readyAt`에 도달하면 조회 결과가 `READY_TO_COMPLETE`가 된다. 이때 아래 명령으로 완료하면 `COMPLETED`와 최초 `completedAt`이 남는다. 다음 화성 설비 투입은 아직 구현 전이다.

```bash
curl -i "$aging"
curl -i -X PUT "$aging/complete"
curl -i "$aging"
```

[프리에이징 통합 테스트](backend/src/test/java/dev/moon5/dumm2/cell/TrayPreAgingApiTest.java)는 테스트용 시계로 24시간 직전과 정각을 검증한다. 대기하지 않고 테스트하려면 저장소 루트에서 실행한다.

```bash
cd backend && ./gradlew test --tests '*TrayPreAgingApiTest'
```

### 백엔드 코드 읽기

코드를 읽을 때는 [적층 실적 등록](backend/src/main/java/dev/moon5/dumm2/cell/CellAssemblyService.java)의 `assemble`에서 시작한다. 이어서 [셀 공정 처리](backend/src/main/java/dev/moon5/dumm2/cell/CellProcessService.java)의 `recordPackaging` → `recordSealing` → `loadIntoTray`를 따라간다. [통합 테스트](backend/src/test/java/dev/moon5/dumm2/cell/CellProcessApiTest.java)에서 두 셀이 한 칸을 요청할 때와 한 셀이 두 칸을 요청할 때 각각 어느 행이 겹치는지 비교해 본다.

### 양극 롤을 교체하면 이전 셀의 기록은 어떻게 될까?

1. [생산오더 보내 보기](#생산오더-보내-보기)의 첫 번째 명령만 실행하고 화면의 **새로고침**을 누른다. **적층 실적 등록**에서 셀 생산오더 `PO-2026-0001`을 고른다.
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

### 셀 등록 결과가 불확실할 때

- **응답을 받지 못했다면** 화면에 표시된 최초 요청을 확인하고 **같은 요청 다시 확인**을 누른다. [화면의 `register()`](frontend/src/features/cell-assembly/CellAssembly.tsx)는 처음 보낸 요청 ID와 설비 코드, LOT를 그대로 사용한다. [서버의 `assemble()`](backend/src/main/java/dev/moon5/dumm2/cell/CellAssemblyService.java)은 해당 오더와 요청 ID로 저장한 셀이 있으면 그 셀의 적층 이력과 대조한다. 그사이 롤을 바꿨어도 같은 요청이면 기존 셀 ID를 돌려준다.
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
cd backend && SPRING_PROFILES_ACTIVE=sql ./gradlew test --tests '*CellAssemblyApiTest.changingOneRollPreservesPreviousCellsAndReplaysTheOriginalRequest' --rerun --info
```

프론트: ESLint, Prettier 형식 검사, 테스트, 타입 검사와 빌드.

```bash
cd frontend && npm ci && npm run lint && npm run format:check && npm test && npm run build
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

## 이전 구현

이전 Dumm2(선풍기 모터 라인 MES, Kubernetes·GitOps 배포)는 git 태그 `legacy-v1`에 있다.
