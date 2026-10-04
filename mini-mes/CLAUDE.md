# mini-mes

개인 학습용 MES 모범 답안 프로젝트. 기준정보 → 공정 표준(라우팅·관리계획서) → 작업지시 → 실행 → 관리포인트 → 추적 흐름을 직접 만들어보며 익히는 것이 목적. 방향과 로드맵은 `CONCEPT.md`, 개념 노트는 `docs/learning/`.

패키지 루트: `dev.moon5.minimes`. `Dumm2` 모노레포의 서브 프로젝트 중 하나.

## 스택

- Spring Boot 3.5.6, Java 17, Gradle
- Spring Data JPA + H2 (파일모드, `AUTO_SERVER=TRUE`)
- 화면: React + TypeScript + Vite, `frontend/`에 둘 예정 (아직 없음). 근거는 `docs/adr/0002-react-frontend.md`

## 실행

```bash
cd mini-mes
./gradlew bootRun     # 8083
./gradlew test
```

- `ddl-auto: create` + `data.sql`이라 기동할 때마다 스키마와 시드 데이터가 초기화됨
- H2 콘솔: http://localhost:8083/h2-console (JDBC URL `jdbc:h2:file:./data/mini-mes`, user `sa`)
- 관리계획서 목록: `GET /api/items/FG-DM100/control-plans`
- 런시트(출력 뷰): `GET /api/control-plans/{id}/run-sheet`

## 패키지 구조

기능(도메인) 단위로 나누고, 그 안에서 `domain` / `repository` / `service` / `api`로 나눈다.

```
common/        BaseEntity (감사 필드), RevisionStatus
config/        JpaConfig
masterdata/    Item, WorkCenter
operation/     Operation(표준 공정), OperationCharacteristic(측정 항목 정의, 규격값 없음)
routing/       Routing(공유 공정 흐름, 리비전), RoutingOperation(정션)
controlplan/   ControlPlan(관리계획서 = 품목 × 라우팅, 리비전), ControlPlanItem(관리포인트, 품목별 규격값), 런시트 뷰 API
```

라우팅은 품목과 직접 연결되지 않는다. 품목은 관리계획서를 통해 라우팅을 쓴다. 런시트는 엔티티가 아니라 관리계획서의 출력 뷰다. 근거는 `docs/adr/0001-shared-routing-and-control-plan.md`.

예정: v0.1 `bom/`, v0.2 `workorder/`·`execution/`, v0.3 `interlock/`, v0.4 `changepoint/`, v0.5 `lot/`.

## 학습 규칙 (중요)

- `TODO(학습)`이 붙은 도메인 규칙(`Routing.approve()`, `ControlPlan.approve()`, `ControlPlanItem.judge()`, BOM 전개, 인터락 규칙 등)은 **사용자가 직접 구현**한다. 요청받지 않았다면 대신 구현하지 말고 힌트나 리뷰만 줄 것.
- `@Disabled("TODO(학습)...")` 테스트가 기대 동작 명세다. 구현 후 사용자가 직접 활성화한다.
- Claude가 아키텍트로서 모범 답안 방향으로 설계를 주도한다. 사용자의 회사 실무 구조와는 무관하게, 표준(ISA-95, IATF 16949 등)과 설계 논리를 근거로 판단한다.
- 사용자는 런시트/라우팅을 현업에서 본 적은 있고(설계 경험은 없음), BOM·인터락·4M 변경점은 처음이다. 후자를 다룰 때는 개념 설명을 더 충분히 할 것.
- CRUD, DTO, 시드 데이터, 화면 같은 반복 작업은 위임 가능.
- 화면에는 도메인 로직을 두지 않는다. 사용자는 React를 모르지만 눈에 익히려 하므로, 화면 코드는 흔한 구조로 쓰고 새 개념이 나오면 짧게 설명할 것.
- 설계 결정이 생기면 `docs/adr/`에 ADR을 남기도록 권할 것.
- 엔티티를 바꾸면 `../docs/erd/mini-mes.dbml`과 `data.sql`도 같이 맞출 것.
