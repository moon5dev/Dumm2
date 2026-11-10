# Dumm2

게시판과 mini-MES를 한 앱에서 실행하는 웹 개발 예제입니다. React + TypeScript 화면과 Spring Boot + JPA 백엔드가 REST API로 연결됩니다. 게시글과 첨부파일은 로컬 H2에 저장됩니다.

## 실행

JDK 17과 Node.js 22.12 이상을 사용합니다. 아래 명령은 저장소 루트에서 실행합니다. macOS에서 기본 Java가 다르면 먼저 `export JAVA_HOME="$(/usr/libexec/java_home -v 17)"`을 실행합니다.

개발할 때는 터미널 두 개를 열고 실행합니다.

```bash
# 터미널 1
cd backend
./gradlew bootRun
```

```bash
# 터미널 2
cd frontend
npm ci
npm run dev
```

브라우저에서 [http://localhost:5173](http://localhost:5173)을 엽니다. Vite가 `/api` 요청을 Spring Boot의 8080 포트로 전달합니다. 단독 실행은 기본적으로 읽기 전용입니다. 쓰기 실습은 백엔드에 `DUMM2_DEMO_PASSWORD`를 설정한 뒤 `demo`로 로그인합니다.

프론트 빌드를 포함한 JAR 하나로 실행할 수도 있습니다.

```bash
(cd frontend && npm ci && npm run build)
(cd backend && ./gradlew test bootJar && java -jar build/libs/dumm2-1.0.0.jar)
```

JAR 실행 후에는 [http://127.0.0.1:8080](http://127.0.0.1:8080)을 엽니다. 위 명령 기준 DB는 `backend/data/dumm2.mv.db`에 남습니다.

## 구현 찾아보기

| 기능 | 따라갈 코드 |
|---|---|
| 글 등록, 제목 검색, 페이지 이동, 수정·삭제 | [게시판 화면](frontend/src/board/Board.tsx) → [REST 컨트롤러](backend/src/main/java/dev/moon5/dumm2/board/PostController.java) → [서비스](backend/src/main/java/dev/moon5/dumm2/board/PostService.java) |
| 세션 로그인과 CSRF | [React 요청 코드](frontend/src/api.ts) → [Spring Security 설정](backend/src/main/java/dev/moon5/dumm2/auth/SecurityConfig.java) |
| 첨부파일 저장과 다운로드 | [첨부 엔티티](backend/src/main/java/dev/moon5/dumm2/board/Attachment.java) · [첨부파일 통합 테스트](backend/src/test/java/dev/moon5/dumm2/board/BoardFlowTest.java) |
| 공용 라우팅과 품목별 관리계획서 | [초기 데이터](backend/src/main/java/dev/moon5/dumm2/mes/MesSeed.java) · [관리계획서 규칙](backend/src/main/java/dev/moon5/dumm2/mes/ControlPlan.java) |
| 승인된 계획의 런시트 조회와 A4 인쇄 | [런시트 조합](backend/src/main/java/dev/moon5/dumm2/mes/MesService.java) → [MES 화면](frontend/src/mes/Mes.tsx) |

### 첨부파일 흐름

1. 로그인한 사용자가 글 작성 폼에서 파일을 고릅니다. 브라우저는 제목, 본문, `files`를 하나의 `multipart/form-data` 요청으로 보냅니다.
2. 서버는 요청을 검증하고, 파일의 원래 이름과 크기, 바이너리 데이터를 글과 같은 트랜잭션으로 저장합니다. 최대 5개, 파일당 5MB입니다.
3. 글 상세에는 파일 ID, 이름, 크기가 표시됩니다. 다운로드 요청에서만 해당 글에 속한 파일의 바이트를 읽고 `Content-Disposition: attachment`로 내려줍니다.
4. 글 수정은 제목과 본문에 적용됩니다. 글을 삭제하면 첨부 데이터도 함께 삭제됩니다.

### MES 흐름

`DM-100`과 `DM-200`은 같은 `RT-FAN` 라우팅을 공유합니다. 각 품목의 관리계획서는 토크나 회전수처럼 품목마다 다른 기준을 보유합니다. 런시트는 승인된 관리계획서의 항목을 라우팅 순서대로 펼쳐서 만들며, 화면의 **인쇄** 버튼으로 A4에 출력할 수 있습니다.
