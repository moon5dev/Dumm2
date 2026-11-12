# 용어집

문서를 읽다가 모르는 말이 나오면 여기서 찾는다. 뜻은 이 저장소에서 쓰는 의미로 짧게 적었고, 자세한 설명은 오른쪽 링크에 있다. 새 용어가 생기면 여기에 추가한다.

## 제조 업무

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| ISA-95 | 기업 시스템과 공장 시스템을 계층(L4 기업 계획, L3 제조 운영, L2~L0 제어·설비)으로 나누고, 계층 사이에 오가는 정보를 정한 국제 표준 | [README](../README.md#isa-95에서-다루는-범위) |
| ERP | 회사 전체의 주문·재고·원가를 관리하는 시스템(L4). 무엇을 얼마나 만들지 정한다 | [시스템 개요](system.md) |
| MES | 공장 안에서 실제 생산을 지시하고 기록하는 시스템(L3). Dumm2가 MES다 | [시스템 개요](system.md) |
| 생산오더 | ERP가 MES에 보내는 "이 품목을 몇 개 만들어라" 요청. 주문번호·품목·수량이 들어 있다 | [ERP 오더 수업](lessons/07-erp-order-intake.md) |
| 작업지시 | MES가 생산오더를 받아 현장에 내리는 지시. 접수 시점의 검사 기준을 복사해 둔다 | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| 라우팅 | 제품을 만드는 공정 순서. Dumm2의 `RT-FAN`은 권선 → 압입 → 체결 → 검사 → 포장이다 | [초기 데이터](../backend/src/main/java/dev/moon5/dumm2/mes/MesSeed.java) |
| 공정 · 작업장 | 라우팅의 한 단계와, 그 단계를 수행하는 장소(`WC-ASM` 등) | [시스템 개요](system.md#알려진-제약) |
| 관리계획서 | 품목마다 어느 공정에서 무엇을 어떤 기준으로 검사할지 정한 문서. 리비전(Rev.)으로 버전을 관리하고 승인된 것만 쓴다 | [관리계획서 코드](../backend/src/main/java/dev/moon5/dumm2/mes/ControlPlan.java) |
| 관리 항목 · 특성 코드 | 관리계획서의 검사 한 줄(예: 체결 토크 0.30~0.45 N·m). 특성 코드(`TORQUE`·`SPEED`)는 이름이 바뀌어도 변하지 않는 식별자다 | [스키마 수업](lessons/09-schema-migration.md) |
| 런시트 | 승인된 관리계획서를 공정 순서대로 펼쳐 현장에 붙이는 문서 | mini-MES 화면 |
| 실적 | 작업지시를 끝내고 확정한 결과. 양품·불량 수량과 측정값이 들어 있다 | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| 양품 · 불량 · 수율 | 기준을 통과한 수량, 통과하지 못한 수량, 양품 ÷ 생산 수량 | [생산실적표 수업](lessons/03-daily-production-report.md) |
| 인터락 | 조건이 맞지 않으면 다음 동작을 막는 장치나 규칙. 예: 앞 공정이 NG면 다음 공정 시작을 거부 | [로드맵 P-01](roadmap.md#기능-확장) |
| LOT | 같은 조건에서 만든 제품이나 같이 들어온 자재의 묶음 단위. 불량 추적의 기준이 된다 | [로드맵 P-02](roadmap.md#기능-확장) |
| BOM | 제품 하나를 만드는 데 드는 자재와 수량의 목록 | [로드맵 P-04](roadmap.md#기능-확장) |
| 4M 변경점 | 사람(Man)·설비(Machine)·자재(Material)·방법(Method) 중 하나가 바뀐 시점. 품질 사고가 잘 나는 순간이라 따로 관리한다 | [로드맵 P-03](roadmap.md#기능-확장) |
| 초물 검사 | 변경점 뒤 처음 만든 제품을 검사해 양산을 시작해도 되는지 판단하는 것 | [로드맵 P-03](roadmap.md#기능-확장) |
| OEE | 설비 종합 효율. 가용률 × 성능 × 품질로 설비가 실제로 얼마나 잘 돌았는지 본다 | [로드맵 P-05](roadmap.md#기능-확장) |

## 백엔드와 데이터

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| REST API | URL과 HTTP 메서드(GET·POST 등)로 데이터를 주고받는 약속. 화면과 서버가 이것으로 대화한다 | [시스템 개요의 API](system.md#api) |
| 트랜잭션 | 여러 DB 작업을 "모두 성공 아니면 모두 취소"로 묶는 단위 | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| 행 잠금 | `SELECT … FOR UPDATE`로 한 행을 잡아 다른 트랜잭션이 동시에 바꾸지 못하게 하는 것 | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| 멱등성 · 멱등 키 | 같은 요청을 여러 번 보내도 결과가 한 번 보낸 것과 같은 성질. 이를 위해 요청마다 붙이는 고유 값(`requestId`, `Idempotency-Key`) | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| Outbox | 외부로 보낼 메시지를 업무 데이터와 같은 트랜잭션으로 DB에 먼저 적어 두고, 별도 작업이 나중에 보내는 방식 | [Outbox 수업](lessons/01-completion-and-outbox.md) |
| 마이그레이션 · Flyway | DB 구조 변경을 V1, V2… 순서의 SQL 파일로 기록하고 차례로 적용하는 것과 그 도구 | [스키마 수업](lessons/09-schema-migration.md) |
| 인덱스 · 실행계획 | 조회를 빠르게 하는 DB의 색인, 그리고 DB가 쿼리를 어떻게 실행할지 보여 주는 계획표 | [느린 조회 수업](lessons/02-reading-a-slow-query.md) |
| H2 · PostgreSQL | 개발·테스트에서 쓰는 가벼운 Java 내장 DB, 그리고 운영에서 쓰는 DB | [README의 실행](../README.md#실행) |
| Testcontainers · WireMock | 테스트 중에 진짜 PostgreSQL을 컨테이너로 띄우는 도구, 그리고 외부 HTTP 서버(ERP)를 흉내 내는 도구 | [실습 순서](production-lab.md#코드와-테스트로-확인하기) |
| WireMock 시나리오 | 요청이 올 때마다 상태를 바꿔, 같은 요청에도 다른 응답을 돌려주는 WireMock 기능. Dumm2의 ERP 수신기는 시작 후 첫 실적 발송에만 503을 돌려준다 | [503이 보이는 곳](production-lab.md#첫-발송의-503은-어디에-보이나) |

## 컨테이너와 배포

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| 이미지 | 프로그램과 실행에 필요한 모든 파일을 굳혀 둔 꾸러미. 같은 이미지는 어디서 실행해도 똑같이 동작한다 | [Docker 기초](basics/01-docker.md) |
| 컨테이너 | 이미지를 실제로 실행한 것. 한 이미지로 컨테이너를 여러 개 띄울 수 있다 | [Docker 기초](basics/01-docker.md) |
| Dockerfile | 이미지를 만드는 순서를 적은 파일 | [Docker 기초](basics/01-docker.md) |
| 포트 매핑 | 내 컴퓨터의 포트(예: 8080)를 컨테이너 안의 포트로 연결하는 것 | [Docker 기초](basics/01-docker.md) |
| 볼륨 | 컨테이너를 지워도 남는 저장 공간. DB 파일을 여기에 둔다 | [Compose 기초](basics/02-compose.md) |
| Compose · 서비스 | 여러 컨테이너를 한 파일(`compose.yaml`)로 정의하고 함께 띄우는 도구, 그리고 그 파일 안의 컨테이너 한 종류 | [Compose 기초](basics/02-compose.md) |
| 헬스체크 | 컨테이너가 일할 준비가 됐는지 주기적으로 확인하는 명령 | [Compose 기초](basics/02-compose.md) |
| Kubernetes · 클러스터 · 노드 | 여러 컴퓨터(노드)를 묶은 클러스터에서 컨테이너를 원하는 상태로 계속 유지해 주는 시스템 | [Kubernetes 기초](basics/05-kubernetes.md) |
| kind · kubectl | 내 컴퓨터의 Docker 안에 연습용 Kubernetes 클러스터를 만드는 도구, 그리고 클러스터에 명령을 보내는 도구 | [Kubernetes 기초](basics/05-kubernetes.md) |
| 네임스페이스 | 클러스터 안의 리소스를 묶는 이름 공간. Dumm2는 `dumm2`를 쓴다 | [Kubernetes 기초](basics/05-kubernetes.md) |
| Pod | Kubernetes가 실행하는 최소 단위. 보통 컨테이너 하나가 들어 있다 | [Kubernetes 기초](basics/05-kubernetes.md) |
| Deployment | "이 Pod를 몇 개 유지하라"는 선언. Pod가 죽으면 다시 만들고, 새 버전을 차례로 교체한다 | [Kubernetes 기초](basics/05-kubernetes.md) |
| StatefulSet · PVC | 이름과 저장소가 고정된 Pod를 관리하는 방식(DB용), 그리고 Pod가 바뀌어도 남는 저장소 요청 | [Kubernetes 기초](basics/05-kubernetes.md) |
| Service | Pod들 앞에 붙는 고정 주소. Pod가 바뀌어도 이 이름으로 찾아간다 | [Kubernetes 기초](basics/05-kubernetes.md) |
| ConfigMap · Secret | 설정 값과 비밀 값을 Pod 밖에 두고 주입하는 리소스 | [Kubernetes 기초](basics/05-kubernetes.md) |
| 프로브(startup · readiness · liveness) | 기동이 끝났는지, 요청을 받을 준비가 됐는지, 살아 있는지를 Kubernetes가 확인하는 검사 | [Kubernetes 기초](basics/05-kubernetes.md) |
| 롤링 업데이트 · 롤백 | Pod를 하나씩 새 버전으로 바꾸는 배포 방식, 그리고 이전 버전으로 되돌리기 | [Kubernetes 수업](lessons/08-kubernetes-delivery.md) |
| Kustomize | 여러 YAML 파일을 묶고 이미지 태그 같은 값을 덮어쓰는 도구. `kubectl`에 들어 있다 | [Kubernetes 기초](basics/05-kubernetes.md) |
| port-forward | 내 컴퓨터의 포트를 클러스터 안의 Service로 잠시 연결하는 `kubectl` 기능 | [Kubernetes 기초](basics/05-kubernetes.md) |
| CI | 코드를 올릴 때마다 빌드와 테스트를 자동으로 돌리는 것. Dumm2는 GitHub Actions를 쓴다 | [CI 설정](../.github/workflows/ci.yml) |
| CD · GitOps | 검증된 변경을 자동으로 배포까지 이어 가는 것, 그리고 "클러스터의 원하는 상태를 Git에 두고, 클러스터가 그 Git을 따라가게" 하는 배포 방식. 배포 이력이 곧 Git 커밋 이력이 된다 | [GitOps 수업](lessons/10-gitops-delivery.md) |
| 레지스트리 · 불변 태그 | 이미지를 올려 두고 내려받는 저장소, 그리고 한 번 붙이면 다른 내용으로 다시 쓰지 않는 이미지 태그. Dumm2 실습은 커밋 SHA를 태그로 쓴다 | [GitOps 수업](lessons/10-gitops-delivery.md#먼저-지킬-규칙) |
| 설정 저장소 | 앱 코드와 따로, 환경마다 무엇을 배포할지(렌더링한 매니페스트)만 담는 Git 저장소. 여기에 커밋하는 것이 배포 요청이다 | [GitOps 수업](lessons/10-gitops-delivery.md#코드-따라-읽기) |
| Argo CD · Application | 설정 저장소를 계속 읽어 클러스터를 그 상태로 맞추는 Kubernetes 컨트롤러, 그리고 "어느 저장소의 어느 폴더를 어느 네임스페이스에 맞춘다"는 Argo CD 설정 한 건 | [Application](../deploy/gitops/argocd/application.yaml) |
| Sync · OutOfSync · Health | Argo CD가 보는 두 가지 상태. Sync는 클러스터가 Git과 같은지(Synced·OutOfSync), Health는 맞춘 리소스가 실제로 잘 도는지(Healthy·Progressing·Degraded)다 | [배포 런북](runbooks/gitops-deploy-stuck.md) |
| drift · self-heal · prune | Git과 다르게 누군가 클러스터를 직접 바꾼 상태, 그것을 Git대로 되돌리는 Argo CD 기능, 그리고 Git에서 사라진 리소스를 클러스터에서도 지우는 기능 | [GitOps 수업](lessons/10-gitops-delivery.md#직접-재현하기) |

## 웹과 보안

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| 리버스 프록시 · Nginx | 브라우저 요청을 먼저 받아 알맞은 서버로 넘겨 주는 서버, 그리고 Dumm2가 쓰는 그 프로그램 | [Nginx 수업](lessons/06-nginx.md) |
| 인증 · 인가 | "누구인가"를 확인하는 것, 그리고 "이 일을 해도 되는가"를 판단하는 것 | [웹 보안 기초](basics/04-web-security.md) |
| 세션 · 쿠키 | 로그인 상태를 서버가 기억하는 저장소, 그리고 브라우저가 매 요청에 붙여 보내는 그 세션의 번호표 | [웹 보안 기초](basics/04-web-security.md) |
| CSRF | 다른 사이트가 사용자의 로그인 쿠키를 몰래 이용해 요청을 보내는 공격. 쓰기 요청마다 토큰을 확인해 막는다 | [웹 보안 기초](basics/04-web-security.md) |
| 비밀값 | 비밀번호·키처럼 저장소에 올리면 안 되는 값. Dumm2는 `.env`와 Secret 파일로 전달한다 | [웹 보안 기초](basics/04-web-security.md) |
| `127.0.0.1` 바인딩 | 포트를 내 컴퓨터 안에서만 열고 같은 네트워크의 다른 컴퓨터에는 열지 않는 설정 | [웹 보안 기초](basics/04-web-security.md) |

## 프론트엔드

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| React | 화면을 컴포넌트 단위로 만들고, 데이터가 바뀌면 화면을 다시 그려 주는 라이브러리 | [React 기초](basics/03-react.md) |
| 컴포넌트 · props | 화면 조각을 만드는 함수, 그리고 부모가 그 함수에 넘기는 값 | [React 기초](basics/03-react.md) |
| JSX | JavaScript 안에 HTML처럼 생긴 화면 코드를 쓰는 문법 | [React 기초](basics/03-react.md) |
| 상태(state) · 훅 | 컴포넌트가 기억하는 값과, `useState`·`useEffect`처럼 `use`로 시작하는 React 기능 | [React 기초](basics/03-react.md) |
| TypeScript | 타입을 붙인 JavaScript. 잘못된 값을 빌드 전에 잡는다 | [React 기초](basics/03-react.md) |
| Vite | 개발 중에는 화면을 바로 보여 주고, 배포할 때는 파일을 묶어(번들) 주는 도구 | [React 기초](basics/03-react.md) |
| SPA · 라우팅 | 한 HTML 페이지에서 JavaScript가 화면을 바꾸는 방식, 그리고 URL에 맞는 화면을 고르는 것 | [라우팅 수업](lessons/05-react-router.md) |

## 코드 규칙

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| 정적 분석 · 린터 | 프로그램을 실행하지 않고 코드만 읽어 버그가 되기 쉬운 패턴을 찾는 것, 그리고 그 도구. Dumm2는 JS·TS에 ESLint, Java에 Error Prone을 쓴다 | [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md) |
| 포매터 | 들여쓰기·줄바꿈·따옴표 같은 코드 모양을 정해진 규칙으로 다시 써 주는 도구. JS·TS는 Prettier, Java는 Spotless가 Palantir Java Format을 돌린다 | [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md#무엇을-언제-쓰나) |
| EditorConfig | 문자 인코딩, 줄 끝 문자, 마지막 줄바꿈, 들여쓰기를 편집기에 알려 주는 `.editorconfig` 파일. 대부분의 편집기가 저장할 때 이 규칙을 따른다 | [.editorconfig](../.editorconfig) |
| ESLint · typescript-eslint | JS·TS 린터와, TypeScript의 타입 정보를 써서 처리하지 않은 Promise나 `any` 같은 실수를 찾는 규칙 묶음 | [ESLint 설정](../eslint.config.js) |
| Error Prone | Google이 만든 Java 컴파일러 플러그인. 컴파일하면서 흔한 버그 패턴을 찾고, 검사마다 설명 페이지가 있다 | [Gradle 설정](../backend/build.gradle) |
| `-Werror` · `--max-warnings 0` | 경고가 하나라도 있으면 실패로 다루는 옵션. 앞의 것은 Java 컴파일러, 뒤의 것은 ESLint 옵션이다 | [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md#먼저-지킬-규칙) |
| `.git-blame-ignore-revs` | `git blame`이 건너뛸 커밋 목록. 전체 정렬 커밋 때문에 모든 줄의 마지막 수정자가 그 커밋으로 보이는 것을 막는다 | [코드 규칙 수업](lessons/11-code-style-and-static-analysis.md#6-정렬-커밋을-건너뛰고-blame-보기) |

## 관측과 운영

| 용어 | 뜻 | 더 볼 곳 |
|---|---|---|
| 메트릭 · Prometheus | 시간에 따른 숫자(요청 수, 응답 시간 등), 그리고 그것을 모으고 경보를 판단하는 도구 | [실습 순서](production-lab.md#3-grafana에서-요청-따라가기) |
| Grafana | 메트릭과 트레이스를 그래프로 보여 주는 대시보드 도구 | [실습 순서](production-lab.md#3-grafana에서-요청-따라가기) |
| 트레이스 · 스팬 · Tempo | 요청 하나가 거친 단계를 시간 순으로 기록한 것, 그 한 단계, 그리고 그것을 저장하는 도구 | [실습 순서](production-lab.md#3-grafana에서-요청-따라가기) |
| p95 | 요청 100개를 빠른 순으로 세웠을 때 95번째의 응답 시간. 대부분의 사용자가 겪는 느림을 본다 | [느린 조회 수업](lessons/02-reading-a-slow-query.md) |
| 경보 | 메트릭이 정한 조건을 넘으면 사람에게 알리는 규칙 | [경보 규칙](../observability/prometheus/alerts.yml) |
| 런북 · 당번(온콜) | 경보나 문의를 받았을 때 따라가는 절차서, 그리고 그 시간에 대응을 맡은 사람 | [런북](runbooks/README.md) |
| 장애 기록(포스트모템) | 장애가 끝난 뒤 영향·원인·후속 조치를 남기는 문서 | [장애 기록](incidents/README.md) |
| 게임데이 | 일부러 장애를 내고 복구를 연습하는 날 | [온보딩](onboarding.md) |
| SLO | 서비스가 지켜야 할 목표(예: 실적 등록 성공률 99.9%). Dumm2는 아직 정하지 않았다 | [로드맵 R-02](roadmap.md#운영-개선) |
| 구조화 로그 · jq | 한 줄에 JSON 하나로 남기는 로그, 그리고 터미널에서 JSON을 거르고 고르는 도구 | [런북 공통 준비](runbooks/README.md#공통-준비) |
