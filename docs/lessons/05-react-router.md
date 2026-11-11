# 상세를 보고 돌아와도 검색 조건을 기억하기

> React가 처음이라면 [React 기초](../basics/03-react.md)부터 읽는다. 컴포넌트, state, effect를 이 수업은 설명 없이 쓴다.

일일 생산실적표에서 날짜와 품목을 고른 뒤 작업지시 상세를 연다. 브라우저에서 뒤로 가기를 눌렀을 때 같은 날짜와 품목의 실적표가 보여야 한다. 상세 주소를 복사해 새 탭에서 열어도 같은 작업지시를 조회할 수 있어야 한다.

## 먼저 지킬 규칙

- 게시판, 관리계획서, 런시트, 작업지시, 일일 실적표는 고유한 화면 주소를 가진다.
- 게시판 검색어·페이지와 일일 실적표의 완료일·품목은 URL에 저장한다. 뒤로 가거나 새로고침하면 해당 주소의 조건으로 조회한다.
- 화면 이동 후에도 공통 헤더에서 로그인 상태와 화면 테마를 확인할 수 있다.
- 기존에 복사한 `/#/board/…`와 `/#/mes/…` 주소를 열면 해시 뒤의 경로와 검색 조건으로 이동한다.

## 무엇을 언제 쓰나

Dumm2는 `BrowserRouter`로 `/mes/orders/…` 같은 주소를 브라우저 기록에 저장한다. 주소를 직접 열거나 새로고침하면 Nginx가 그 경로로 HTTP 요청을 받는다. 화면 경로에는 공통 `index.html`을 제공하고, React Router가 주소에 맞는 상세 화면을 연다. 프론트를 담은 단독 JAR에서는 Spring이 게시판과 MES 화면 경로를 `index.html`로 전달한다. [React Router BrowserRouter](https://reactrouter.com/api/declarative-routers/BrowserRouter) · [Nginx 실습](06-nginx.md)

조회 조건을 주소로 공유하거나 브라우저 기록으로 복원하려면 `useSearchParams`를 쓴다. 입력 중인 값은 폼에 두고 **검색**이나 **조회**를 눌렀을 때 주소를 갱신한다. 주소가 바뀌면 그 주소의 조건으로 데이터를 요청한다. [React Router useSearchParams](https://reactrouter.com/7.18.5/api/hooks/useSearchParams)

## 코드 따라 읽기

1. **경로와 공통 화면.** `main.tsx`의 `Routes`에서 게시판과 MES의 경로를 확인한다. `Outlet` 위치에 현재 화면이 들어가고, `NavLink`가 활성 메뉴를 표시한다. 상세 경로의 ID는 `useParams`로 받는다. 예전 해시 주소로 진입하면 `HomeRoute`에서 브라우저 기록의 현재 주소를 새 주소로 바꾼다. [공통 레이아웃과 경로](../../frontend/src/main.tsx)
2. **검색과 뒤로 가기.** 게시판의 `q`와 `page`, 실적표의 `date`와 `itemCode`가 폼 제출, 화면 링크, API 요청으로 이어지는 곳을 읽는다. 새 조건을 불러오는 동안 이전 조회 결과를 가리는 지점도 확인한다. [게시판](../../frontend/src/board/Board.tsx) · [생산실적표](../../frontend/src/mes/DailyProductionReport.tsx)
3. **응답의 ID로 상세 열기.** 글을 작성하면 상세로 이동한다. ERP 오더를 보내면 접수 결과에서 같은 ID의 MES 상세 링크를 연다. 실패했을 때는 폼에서 오류를 보여준다. [글 작성](../../frontend/src/board/Board.tsx) · [ERP 생산오더 전송](../../frontend/src/erp/ErpOrders.tsx)
4. **파일 다운로드.** 첨부파일 링크를 누르면 브라우저가 Spring의 다운로드 주소로 직접 요청한다. [첨부파일 링크](../../frontend/src/board/Board.tsx)

## 직접 재현하기

README의 Compose 실행 절차를 따라 앱을 연다. 이미 앱 이미지를 실행 중이면 변경된 프론트를 포함하도록 다시 빌드한다. [Docker 실행](../../README.md#앱-모니터링)

```bash
docker compose up --build -d
```

1. 게시판에서 제목을 검색하고 검색 결과의 글을 연다. 브라우저에서 뒤로 가면 검색어와 결과가 복원된다.
2. MES에서 일일 실적표의 완료일과 품목을 선택해 조회한다. 원본 작업지시를 열고 뒤로 간 뒤, 주소와 조회 조건을 확인한다.
3. 작업지시 상세 주소를 새 탭에서 열고 새로고침한다. 같은 작업지시가 열린다.
4. `/board/invalid`를 열면 페이지를 찾을 수 없다는 안내가 나온다. 안내 링크를 눌러 게시판으로 돌아간다.
5. 이전 주소인 `/#/board?q=DM-100`을 열면 `/board?q=DM-100`으로 이동하고 검색어가 남는다.

## 먼저 답해보기

일일 실적표의 완료일을 컴포넌트 상태에만 두면, 상세를 보고 뒤로 왔을 때 어떤 날짜를 조회할까?

<details>
<summary>풀이</summary>

실적표 화면이 다시 열릴 때는 화면의 기본 날짜부터 시작할 수 있다. 완료일과 품목을 URL에 두면 브라우저가 이전 주소를 복원하고, 실적표가 그 주소를 읽어 같은 조건으로 조회한다.

</details>
