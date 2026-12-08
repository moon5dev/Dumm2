# Dumm2

가상의 전기차 배터리 회사 **Dumm2 Factory**의 제조 운영 시스템을 처음부터 다시 만드는 프로젝트다. 셀 조립부터 화성·에이징, 등급 판정, 모듈·팩 조립, 출하까지의 현장 작업 실행(MES)과, 그 데이터를 근거로 품질 문제를 조사하는 AI Agent를 작은 단위로 하나씩 만든다.

**현재 상태: 뼈대.** 서버와 DB가 살아 있는지 보여 주는 화면까지 있다. 업무 기능은 아직 없다.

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
| `frontend/` | React, TypeScript, Vite. Docker에서는 nginx가 서빙하고 `/api`, `/actuator`를 백엔드로 넘긴다. | http://localhost:3000 |
| `compose.yaml` | PostgreSQL 19, 백엔드, 프론트를 한 번에 띄운다. | DB: `localhost:5432` |

## 실행

필요한 것: Docker. 로컬에서 테스트하거나 개발 모드로 돌리려면 Java 25와 Node 26도 필요하다.

처음 한 번, 로컬 설정 파일을 만든다. DB 계정과 비밀번호가 들어 있고 git에는 올라가지 않는다.

```bash
cp .env.example .env
```

전체를 띄운다.

```bash
docker compose up --build
```

http://localhost:3000 을 열면 `서버: 정상`, `DB: 정상`이 보인다.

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
