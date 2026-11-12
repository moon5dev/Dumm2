# 코드 모양과 정적 분석을 CI로 강제하기

> 처음 보는 말은 [용어집](../glossary.md#코드-규칙)에 있다. `npm`이 낯설면 [React 기초](../basics/03-react.md)를 먼저 본다.

지금까지 들여쓰기, 줄바꿈, 따옴표 같은 코드 모양은 사람이 맞췄다. 편집기 설정이 사람마다 다르면 한 줄을 고쳐도 파일 전체의 공백이 함께 바뀐다. 그러면 diff에 공백 변경이 섞여 바뀐 로직을 찾기 어렵고, 리뷰도 로직 대신 모양을 두고 이야기하게 된다.

사람이 리뷰로 잘 잡지 못하는 실수도 있다. 아래는 도구를 처음 켰을 때 기존 코드에서 실제로 나온 것이다. 지금 화면에서 문제를 일으킨 것은 없었지만, 모두 다음 변경에서 버그가 될 수 있는 자리였다.

| 찾은 것 | 곳 | 무엇이 위험한가 |
|---|---|---|
| `onClick={retry}`처럼 async 함수를 이벤트에 그대로 넘김 (7곳) | 화면 버튼과 폼 | 버튼은 함수가 돌려준 Promise를 버린다. 함수 안에서 잡지 못한 오류는 화면 어디에도 보이지 않는다. 지금은 모든 함수가 `try`/`catch`로 오류를 화면에 보여 줘서 문제가 없었다 |
| `navigate(...)`가 돌려준 Promise를 버림 (2곳) | 게시판 | 위와 같다 |
| `String(form.get('itemCode'))` (8곳) | 검색·입력 폼 | 입력 이름이 바뀌면 `"null"`이라는 글자가, 파일 입력이면 `"[object File]"`이 서버로 간다 |
| `response.json()`의 결과를 타입 없이(`any`) 씀 (16곳) | API 요청, 테마, 게시판, 모의 ERP | 서버 응답 모양이 바뀌어도 TypeScript가 알려 주지 않는다 |
| `long`을 `double`로 말없이 바꿈 (2곳) | 첨부 전송량 메트릭 | 2^53을 넘으면 정밀도를 잃는다. 의도했다면 코드에 드러나야 한다 |
| 레코드에 배열 필드 (1곳) | 첨부 다운로드 | 레코드의 `equals`가 배열을 내용이 아니라 참조로 비교한다 |

앞의 네 줄은 JS·TS 린터인 ESLint가 찾은 33건이다. ESLint는 이 밖에 React Compiler 안내 2건을 냈는데, 이 저장소는 React Compiler를 쓰지 않아 그 규칙을 껐다. 뒤의 두 줄은 Java의 Error Prone이 찾은 3건이다. 그래서 모양은 포매터가 정하고, 버그 패턴은 정적 분석 도구가 찾으며, 둘 다 CI가 실패로 막게 했다.

## 먼저 지킬 규칙

- 코드 모양은 포매터가 정한다. 사람은 리뷰에서 모양을 지적하지 않는다. 규칙을 바꾸고 싶으면 설정 파일을 바꾸는 변경을 따로 올린다.
- 검사는 CI가 실패로 막는다. 편집기 설정은 편의일 뿐 기준이 아니다.
- 경고도 실패로 다룬다. ESLint는 `--max-warnings 0`, Java 컴파일러는 `-Werror`로 돈다. 쌓인 경고는 아무도 읽지 않는다.
- 규칙을 끄거나 한 곳만 예외로 둘 때는 그 자리에 이유를 쓴다. [PostService의 `@SuppressWarnings`](../../backend/src/main/java/dev/moon5/dumm2/board/PostService.java) · [eslint.config.js의 `incompatible-library`](../../eslint.config.js)
- 도구 버전은 고정한다. 버전을 올리면 같은 코드에서 새 경고가 나올 수 있으므로, 버전을 올리는 변경에서 그 경고를 같이 고친다.
- 저장소 전체를 다시 정렬한 커밋은 기능 변경과 섞지 않는다. 그 커밋은 [`.git-blame-ignore-revs`](../../.git-blame-ignore-revs)에 올린다.

## 무엇을 언제 쓰나

| 맡는 일 | 고른 도구 | 고른 이유 | 치르는 비용 |
|---|---|---|---|
| 모든 파일의 저장 규칙 | **EditorConfig**, CI에서는 editorconfig-checker | IntelliJ는 기본으로, VS Code는 확장 하나로 읽는다. YAML·SQL·셸·마크다운까지 줄 끝 문자, 마지막 줄바꿈, 줄 끝 공백을 맞춘다 | 들여쓰기 폭과 줄 길이는 검사하지 않는다. Java 포매터의 이어 쓰기 들여쓰기(8칸)와 마크다운 번호 목록 안의 3칸 들여쓰기가 규칙 위반으로 잡히기 때문이다. [검사 설정](../../.editorconfig-checker.json) |
| JS·TS 모양 | **Prettier** | 설정할 것이 거의 없어 논쟁할 것도 없다. 이 저장소는 작은따옴표와 한 줄 100자만 정했다 | 처음 적용할 때 화면 코드가 크게 바뀌었다(12개 파일, 1,474줄 추가·414줄 삭제). JSX 속성이 줄마다 나뉜다 |
| JS·TS 버그 패턴 | **ESLint** + typescript-eslint의 타입 정보 규칙 + React Hook 규칙 | 처리하지 않은 Promise나 `any` 같은 실수는 타입 정보가 있어야 찾는다. Hook 규칙은 React 팀이 직접 관리한다 | TypeScript 타입 검사를 한 번 더 하므로 검사 중 가장 느리다. 이 저장소에서는 약 1.2초 걸렸다 |
| Java 모양 | **Spotless** + Palantir Java Format | 기존 코드처럼 4칸 들여쓰기에 한 줄 120자이고, 앱과 같은 JDK 17에서 돈다 | 처음 적용할 때 35개 파일이 바뀌었다(718줄 추가·358줄 삭제). 람다를 잇는 줄바꿈이 많이 바뀐다 |
| Java 버그 패턴 | **Error Prone** | 컴파일하면서 돌아 따로 실행할 명령이 없다. 규칙마다 설명 페이지가 있다 | 41개 파일 컴파일이 약 1초 늘었다. 최신판은 JDK 21에서만 돌아 JDK 17을 지원하는 마지막 판인 2.42.0에 고정했다 |

고르지 않은 것과 이유는 이렇다.

- **Biome**은 린트와 정렬을 도구 하나로 하고 빠르다. 다만 타입 정보를 쓰는 규칙이 아직 적다. 널리 쓰이는 ESLint·Prettier 조합을 익혀 두는 편이 다른 팀 코드를 읽을 때도 낫다고 봤다.
- **Checkstyle**은 Java 모양을 검사만 하고 고쳐 주지 않는다. 포매터가 있으면 하는 일이 겹친다.
- **SpotBugs·PMD**는 규칙이 많아 처음에 켤 규칙을 고르는 일이 따로 든다. Error Prone으로 부족해질 때 다시 본다.
- **google-java-format**은 Google 스타일 포매터다. 최신판(1.37.0)을 이 저장소에 붙였더니 JDK 17에서 실행 오류가 났다.
- **SonarQube·CodeQL** 같은 보안·품질 분석은 별도 서버나 GitHub의 유료 기능(비공개 저장소의 경우)이 필요하다. 회사에서는 조직 단위로 붙인다.

린트 도구는 화면(`frontend/`)뿐 아니라 ERP 송신기(`integration/`)와 k6 스크립트(`performance/`)도 본다. 그래서 저장소 루트의 [package.json](../../package.json)에 따로 두고, 화면 빌드에 필요한 패키지는 `frontend/package.json`에 남겼다. Docker 이미지는 `frontend/`만 복사하므로 린트 도구를 받지 않는다. 대신 TypeScript가 두 곳에 있으므로 버전을 같게 맞춰야 한다. 타입 정보 규칙은 루트의 TypeScript로 `frontend/tsconfig.json`을 읽고, 화면 코드가 쓰는 타입(`@types/react` 등)은 `frontend/node_modules`에서 찾는다. 그래서 두 곳 모두 `npm ci`를 해야 한다.

Gradle이 플러그인을 찾는 순서도 바꿨다. 2026-11-12 CI의 Kubernetes 작업에서, Gradle 플러그인 포털이 Maven Central에 있는 Spring Boot 플러그인 의존성을 "찾을 수 없음"으로 돌려줘 이미지 빌드가 실패했다. 다시 실행하자 통과했다. 플러그인 포털은 이런 파일을 Central에서 받아 전달하므로, [settings.gradle](../../backend/settings.gradle)이 Central을 먼저 보게 했다. Error Prone 플러그인은 포털에만 있어 포털도 남겼다.

### 실습용으로 단순화한 부분

| 이 저장소 | 실제 회사라면 |
|---|---|
| main에 바로 push하고, CI가 실패하면 알림만 온다 | 변경은 PR로만 main에 넣고, 이 검사들을 브랜치 보호의 필수 상태 검사(required status checks)로 건다. 검사가 실패하면 병합 버튼이 막힌다 |
| 커밋하기 전에 검사하는 장치가 없다 | pre-commit 훅(husky와 lint-staged, 또는 pre-commit)으로 바뀐 파일만 정렬하고, 편집기의 저장 시 정렬 설정을 저장소에 함께 둔다 |
| 도구 버전을 사람이 올린다 | Renovate나 Dependabot이 버전을 올리는 PR을 열고, 새 경고는 그 PR에서 고친다 |
| 버그 패턴만 찾는다 | null 안전성 검사(NullAway, JSpecify), 보안 분석(CodeQL, SonarQube), 의존성 취약점 검사를 더한다 |
| Error Prone을 2.42.0에 고정했다 | 빌드 JDK를 올려 최신판을 쓴다. [로드맵 R-10](../roadmap.md#운영-개선) |

## 코드 따라 읽기

1. **편집기 규칙.** [.editorconfig](../../.editorconfig)가 모든 파일의 문자 인코딩, 줄 끝 문자, 마지막 줄바꿈, 들여쓰기 종류를 정한다. Java·Gradle·SQL과 Nginx 설정은 4칸, 나머지는 2칸이다. [검사 설정](../../.editorconfig-checker.json)에서 CI가 빼는 두 검사를 본다.
2. **Java.** [settings.gradle](../../backend/settings.gradle)에서 플러그인 저장소 순서를 본다. [build.gradle](../../backend/build.gradle)에서는 `spotless` 블록과 `errorprone` 의존성, 모든 컴파일에 붙인 `-Werror`를 본다. 명시적 변환으로 고친 [AttachmentMetrics](../../backend/src/main/java/dev/moon5/dumm2/board/AttachmentMetrics.java)와, 이유를 적고 예외로 둔 [PostService의 Download](../../backend/src/main/java/dev/moon5/dumm2/board/PostService.java)를 비교한다.
3. **JS·TS.** [package.json](../../package.json)의 세 명령 → [eslint.config.js](../../eslint.config.js)의 파일별 규칙 → [.prettierrc.json](../../.prettierrc.json) 순서로 읽는다. 고친 예로 [form.ts](../../frontend/src/form.ts)의 `formText`와 [WorkOrders.tsx](../../frontend/src/mes/WorkOrders.tsx)의 `onClick={() => void retry()}`를 본다. `void`는 "이 Promise를 기다리지 않는다"는 표시다. 오류는 `retry` 안의 `try`/`catch`가 받아 화면에 보여 준다.
4. **CI.** [ci.yml](../../.github/workflows/ci.yml)은 빠른 검사부터 돈다. 비밀값 검사 → editorconfig → ESLint·Prettier → Spotless → 화면 빌드 → Error Prone이 켜진 컴파일과 테스트 순서다. 모양이 틀린 변경은 테스트를 돌리기 전에 실패한다. Error Prone은 컴파일의 일부라 Docker 이미지를 만들 때도 돈다.

## 직접 재현하기

저장소 루트에서 실행한다. Node.js 22.13 이상과 JDK 17이 필요하다. macOS에서 기본 Java가 다르면 먼저 `export JAVA_HOME="$(/usr/libexec/java_home -v 17)"`을 실행한다.

### 1. 검사를 한 번 돌리기

```bash
npm ci
npm ci --prefix frontend
npm run lint
npm run format:check
```

처음 두 명령은 루트와 `frontend/`의 `package-lock.json`대로 패키지를 각각의 `node_modules/`에 설치한다. 정상이면 `npm run lint`는 아무것도 출력하지 않고, `format:check`는 `All matched files use Prettier code style!`로 끝난다.

```bash
cd backend
./gradlew spotlessCheck compileJava
```

정상이면 `BUILD SUCCESSFUL`이 나온다. Error Prone은 `compileJava` 안에서 돈다.

### 2. 처리하지 않은 Promise를 만들어 보기

[WorkOrders.tsx](../../frontend/src/mes/WorkOrders.tsx)에서 `onClick={() => void retry()}`를 `onClick={retry}`로 바꾸고 저장소 루트에서 `npm run lint`를 실행한다.

```text
error  Promise-returning function provided to attribute where a void return was expected  @typescript-eslint/no-misused-promises
✖ 1 problem (1 error, 0 warnings)
```

화면은 바꾸기 전과 똑같이 동작한다. 그런데도 막는 이유는 아래 질문에서 생각해 본다. 확인했으면 원래대로 고친다.

### 3. 모양을 흐트러뜨리고 자동으로 고치기

[Dumm2Application.java](../../backend/src/main/java/dev/moon5/dumm2/Dumm2Application.java)의 `public class Dumm2Application {`에서 `{` 앞의 공백을 지우고 `backend/`에서 실행한다.

```bash
./gradlew spotlessCheck
```

`The following files had format violations:` 아래에 고쳐야 할 diff가 나오고 빌드가 실패한다. `./gradlew spotlessApply`를 실행하면 Spotless가 직접 고친다. JS·TS는 저장소 루트의 `npm run format`이 같은 일을 한다.

### 4. Error Prone 경고가 빌드를 막는 것 보기

[AttachmentMetrics.java](../../backend/src/main/java/dev/moon5/dumm2/board/AttachmentMetrics.java)의 `uploads.increment((double) bytes)`를 `uploads.increment(bytes)`로 바꾸고 `./gradlew compileJava`를 실행한다.

```text
AttachmentMetrics.java:28: warning: [LongDoubleConversion] Conversion from long to double may lose precision; use an explicit cast to double if this was intentional
error: warnings found and -Werror specified
```

대괄호 안의 이름이 검사 이름이다. [errorprone.info](https://errorprone.info/bugpattern/LongDoubleConversion)에서 이 이름으로 설명과 고치는 방법을 찾는다. 확인했으면 원래대로 고친다.

### 5. 저장 규칙 검사하기

CI와 같은 검사를 Docker로 돌린다.

```bash
docker run --rm --network none -v "$PWD:/check:ro" mstruebing/editorconfig-checker:4.0.2
```

정상이면 아무것도 출력하지 않는다. 줄 끝에 공백이 남은 파일이 있으면 `1: trailing whitespace`처럼 파일 이름과 줄 번호를 알려 준다. `-v "$PWD:/check:ro"`는 지금 폴더를 컨테이너의 `/check`에 읽기 전용으로 연결한다는 뜻이다. [Docker 기초](../basics/01-docker.md)

### 6. 정렬 커밋을 건너뛰고 blame 보기

```bash
git config blame.ignoreRevsFile .git-blame-ignore-revs
git blame backend/src/main/java/dev/moon5/dumm2/auth/SecurityConfig.java
```

첫 명령은 이 저장소에서 `git blame`이 늘 [`.git-blame-ignore-revs`](../../.git-blame-ignore-revs)를 읽게 한다. 그러면 전체 정렬 커밋을 건너뛰고, 각 줄의 로직을 마지막으로 바꾼 커밋이 보인다. 정렬 커밋까지 포함한 결과와 비교하려면 `git blame --ignore-revs-file= backend/src/main/java/dev/moon5/dumm2/auth/SecurityConfig.java`처럼 파일 이름을 비워 실행한다. GitHub의 blame 화면은 이 파일을 알아서 읽는다.

### 자주 막히는 곳

- **`Unsupported class file major version 69`.** Gradle 8.14가 JDK 25에서 실행됐다. `JAVA_HOME`을 JDK 17로 맞춘다.
- **`npm run lint`가 `Unsafe call of a type that could not be resolved`를 수백 건 낸다.** `frontend/`에 패키지를 설치하지 않아 화면 코드의 타입을 찾지 못했다. `npm ci --prefix frontend`를 실행한다.
- **CI에서는 실패하는데 내 편집기에서는 정렬돼 있다.** 편집기의 정렬기와 저장소의 포매터가 다르다. 저장 전에 `npm run format`과 `./gradlew spotlessApply`를 실행하거나, 편집기가 저장소의 Prettier와 Palantir Java Format을 쓰게 설정한다. VS Code는 Prettier·ESLint·EditorConfig 확장을, IntelliJ는 내장 Prettier 설정과 palantir-java-format 플러그인을 쓴다.

## 먼저 답해보기

`onClick={retry}`를 `onClick={() => void retry()}`로 바꿔도 화면은 똑같다. ESLint는 왜 앞의 것을 막을까? 언제 실제 문제가 될까?

<details>
<summary>풀이</summary>

버튼의 `onClick`은 함수가 돌려준 값을 쓰지 않는다. `retry`는 async 함수라 Promise를 돌려주는데, 아무도 그 Promise를 기다리지 않는다. 그래서 `retry` 안에서 잡지 못한 오류는 브라우저 콘솔에 `Uncaught (in promise)`로만 남고, 작업자 화면에는 아무것도 보이지 않는다.

지금 `retry`는 요청 전체를 `try`/`catch`로 감싸 오류를 화면에 보여 주므로 문제가 없다. 누군가 `try` 바깥에 한 줄을 더하는 순간 문제가 된다. `void`는 "기다리지 않기로 했고, 오류 처리는 함수 안에서 한다"는 결정을 코드에 남긴다. 리뷰하는 사람은 그 결정이 맞는지만 보면 된다.

</details>

왜 Checkstyle처럼 검사만 하는 도구 대신 포매터로 모양을 강제했을까?

<details>
<summary>풀이</summary>

검사기는 어디가 틀렸는지 알려 줄 뿐이고 고치는 일은 사람이 한다. 규칙을 어떻게 해석하느냐로 리뷰에서 다시 논쟁이 생긴다. 포매터는 한 명령으로 고치고 결과가 하나뿐이라, 어떻게 고칠지 물을 일이 없다. 대신 팀은 모양을 고를 자유를 잃는다. Prettier와 Palantir Java Format은 일부러 설정할 수 있는 항목을 적게 둔다.

</details>

Error Prone 최신판을 쓰려면 무엇을 바꿔야 하고, 무엇이 비싸질까?

<details>
<summary>풀이</summary>

두 가지 길이 있다.

1. **빌드만 JDK 21로 한다.** 컴파일러는 21, 바이트코드는 17로 만든다(`options.release = 17`). 운영 이미지는 그대로지만, 테스트는 JDK 21에서 돌고 운영은 17에서 돈다. Dockerfile의 빌드 단계, CI의 `setup-java`, 개발자 PC의 JDK를 모두 바꿔야 한다.
2. **앱 전체를 Java 21로 올린다.** 빌드와 실행이 같은 JDK라 테스트 결과를 그대로 믿을 수 있다. 대신 운영 이미지가 바뀌므로 성능과 메모리를 다시 확인하고 롤백 계획을 세워야 한다.

로드맵 R-10은 두 번째 길로 잡았다. 테스트가 운영과 다른 JVM에서 도는 차이를 남기지 않기 위해서다.

</details>

지금 이 저장소에서 Prettier를 거치지 않은 커밋이 main에 들어오면 무엇이 일어날까? 실제 회사라면 어떻게 막을까?

<details>
<summary>풀이</summary>

커밋은 이미 main에 들어갔고, 그 뒤에 CI가 실패해 알림이 온다. 고치지 않고 두면 다음 사람이 `npm run format`을 실행할 때 남의 변경까지 정렬돼 자기 diff에 섞인다. 실제 회사에서는 변경을 PR로만 받고, 이 검사들을 필수 상태 검사로 걸어 병합 자체를 막는다. 커밋 전 훅을 두면 CI까지 가기 전에 대부분 잡힌다.

</details>
