# React: 화면을 컴포넌트로 만들기

> 처음 보는 사람을 위한 기초 문서다. 다 읽고 나면 Dumm2 화면이 어떻게 시작되는지, 작업지시 상세 화면이 데이터를 어떻게 가져와 다시 그리는지 설명하고, 화면 코드를 고쳐서 바로 확인할 수 있다. 모르는 용어는 [용어집](../glossary.md)에서 찾는다.

## 왜 필요한가

작업지시 상세 화면은 상황마다 다르게 보여야 한다. 아직 불러오는 중인지, 실적이 있는지, ERP 상태가 대기인지 실패인지, 로그인했는지에 따라 달라진다. 이 모든 경우에 HTML 요소를 직접 찾아 고치는 코드를 쓰면 금방 꼬인다.

React는 반대로 접근한다. **"지금 데이터가 이렇다면 화면은 이렇게 생겼다"만 적으면,** 데이터가 바뀔 때 React가 화면을 다시 그린다. 개발자는 화면을 고치는 순서가 아니라 데이터와 화면의 관계만 관리한다.

## 핵심 개념

| 개념 | 한 줄 설명 | Dumm2 예 |
|---|---|---|
| 컴포넌트 | 화면 조각을 돌려주는 함수. 이름은 대문자로 시작한다 | `WorkOrderDetail`, `CompletionForm` |
| JSX | JavaScript 안에 HTML처럼 쓰는 화면 코드. `{ }` 안에 JavaScript 값을 넣는다 | `<h1>작업지시 {data.result ? '완료' : '접수'}</h1>` |
| props | 부모 컴포넌트가 자식에게 넘기는 값. 자식은 읽기만 한다 | `<CompletionForm id={id} onComplete={refresh} />` |
| state | 컴포넌트가 기억하는 값. 바꾸면 그 컴포넌트를 다시 그린다 | `const [busy, setBusy] = useState(false)` |
| effect | 화면을 그린 **뒤에** 할 일. 서버 호출, 타이머 등 | `useEffect(() => { ...setInterval... }, [status])` |
| 훅(hook) | `use`로 시작하는 함수. 컴포넌트 맨 위에서만, 항상 같은 순서로 부른다 | `useState`, `useEffect`, `useQuery` |
| TypeScript | 값의 모양(타입)을 적는 JavaScript. 잘못 쓰면 빌드 전에 잡힌다 | `type Detail = { order: Order; result: ... }` |

Java로 비유하면 컴포넌트는 "필드(state)를 가진 객체의 `render()` 메서드"에 가깝다. 다만 개발자가 직접 `render()`를 부르지 않는다. state가 바뀌면 React가 부른다.

## Dumm2에서 보기

### 1. 화면이 시작되는 곳

브라우저는 먼저 [index.html](../../frontend/index.html)을 받는다. 거기에는 빈 `<div id="root"></div>` 하나와 스크립트 한 줄뿐이다. 나머지는 [main.tsx](../../frontend/src/main.tsx)의 마지막 줄이 그린다.

```tsx
createRoot(document.getElementById('root')!).render(
  <StrictMode><BrowserRouter><App /></BrowserRouter></StrictMode>,
);
```

- `App`이 맨 위 컴포넌트다. 그 안의 `<Routes>`가 URL을 보고 그릴 컴포넌트를 고른다. 예를 들어 `/mes/orders/:orderId`이면 `WorkOrderDetail`이다. URL과 화면을 잇는 부분은 [라우팅 수업](../lessons/05-react-router.md)에서 자세히 본다.
- 이렇게 HTML 한 장에서 JavaScript가 화면을 바꾸는 방식을 SPA라고 한다. 그래서 `/mes/orders` 같은 주소로 바로 접속해도 Nginx와 Spring이 같은 `index.html`을 돌려준다.

### 2. 서버에서 데이터 가져오기: `useQuery`

[api.ts](../../frontend/src/api.ts)에 Dumm2가 직접 만든 훅 `useQuery`가 있다. 주소를 주면 `data`, `error`, `pending`, `refresh`를 돌려준다.

```tsx
export function useQuery<T>(path: string) {
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<...>();
  useEffect(() => {
    const controller = new AbortController();
    api<T>(path, { signal: controller.signal })
      .then((data) => { if (!controller.signal.aborted) setResult({ path, revision, data }); })
      ...
    return () => controller.abort();
  }, [path, revision]);
  const refresh = useCallback(() => setRevision((current) => current + 1), []);
  ...
}
```

읽는 순서는 이렇다.

1. 처음 그릴 때는 `result`가 비어 있다. 그래서 `pending`이 참이다.
2. 화면을 그린 뒤 effect가 서버를 부른다. 응답이 오면 `setResult`로 state를 바꾸고, React가 다시 그린다. 이번에는 `data`가 있다.
3. `[path, revision]`은 의존성 목록이다. 이 값이 바뀔 때만 effect를 다시 실행한다. `refresh()`는 `revision`을 1 올려 같은 주소를 다시 부르게 한다.
4. effect가 돌려주는 함수(`return () => controller.abort()`)는 **정리 함수**다. 화면을 떠나거나 주소가 바뀌면 이전 요청을 취소해서, 늦게 온 옛 응답이 새 화면을 덮어쓰지 않게 한다.

쓰기 요청은 같은 파일의 `write`가 맡는다. 매번 `/api/csrf`로 토큰을 받아 헤더에 붙인 뒤 보낸다. 왜 그래야 하는지는 [웹 보안 기초](04-web-security.md)에 있다.

### 3. 작업지시 상세 화면 읽기

[WorkOrders.tsx](../../frontend/src/mes/WorkOrders.tsx)의 `WorkOrderDetail`은 지금까지의 개념이 다 들어 있는 컴포넌트다.

```tsx
export function WorkOrderDetail({ id, username }: { id: string; username?: string | null }) {
  const { data, error, refresh } = useQuery<Detail>(`${ORDERS}/${id}`);
  const status = data?.erp?.status;
  const publishing = data?.erpPublishing ?? false;

  useEffect(() => {
    if (!publishing || (status !== 'PENDING' && status !== 'SENDING')) return;
    const timer = window.setInterval(refresh, 2000);
    return () => window.clearInterval(timer);
  }, [publishing, status, refresh]);
  ...
```

- `{ id, username }`는 props다. 부모(`WorkOrderDetailRoute`)가 URL에서 꺼낸 ID와 로그인 사용자 이름을 넘긴다.
- effect는 ERP 상태가 대기나 전송 중일 때만 2초마다 `refresh`를 부른다. 상태가 **전송 완료**나 **실패**로 바뀌면 의존성 `status`가 바뀌므로, 정리 함수가 타이머를 끄고 effect가 다시 돌다가 `return`으로 끝난다. 그래서 폴링이 저절로 멈춘다.
- 아래 JSX는 조건에 따라 다른 화면을 그린다. `조건 && <화면>`은 조건이 참일 때만 그리고, `조건 ? <A> : <B>`는 둘 중 하나를 그린다.

```tsx
{data.result ? (
  <section>... 생산실적, ERP 상태, 재전송 버튼 ...</section>
) : username ? <CompletionForm id={id} onComplete={refresh} /> : <p>로그인하면 실적을 등록할 수 있어요.</p>}
```

### 4. 업무 규칙이 화면 코드에 들어간 곳

`CompletionForm`은 실적 등록 폼이다. 여기에 MES의 중요한 규칙 하나가 숨어 있다.

```tsx
const attempt = useRef<{ torque: number; id: string } | null>(null);
...
if (!attempt.current || attempt.current.torque !== torque) {
  attempt.current = { torque, id: crypto.randomUUID() };
}
await postJson(`${ORDERS}/${id}/completion`, { requestId: attempt.current.id, torque });
```

작업자가 **실적 등록**을 눌렀는데 응답을 못 받아 다시 누르면, 같은 토크 값에는 같은 `requestId`가 나간다. 서버는 이 ID를 보고 실적을 두 번 만들지 않는다. `useRef`는 state처럼 값을 기억하지만, 바꿔도 화면을 다시 그리지 않는다. 화면에 보일 필요가 없는 값을 담기에 알맞다. [중복 처리 수업](../lessons/01-completion-and-outbox.md)

### 5. Vite: 개발 서버와 빌드

[Vite](https://vite.dev/)는 두 가지 일을 한다.

- **개발 중(`npm run dev`):** 5173 포트에서 화면을 바로 보여 주고, 파일을 저장하면 브라우저가 즉시 바뀐다. [vite.config.ts](../../frontend/vite.config.ts)의 `proxy` 설정 때문에 `/api` 요청은 8080으로 넘어간다.
- **배포용(`npm run build`):** 먼저 `tsc`로 타입을 검사하고, 통과하면 화면 코드를 몇 개의 파일로 묶어 `dist/`에 만든다. Docker의 `frontend` 단계가 이 명령을 실행하고, Nginx가 `dist/`를 제공한다.

## 직접 해보기

[Node.js](https://nodejs.org/) 22.12 이상이 필요하다. Compose 스택이 떠 있는 상태에서 시작한다([Compose 기초](02-compose.md)). Vite가 `/api`를 8080으로 넘기면, 그 8080에서 Nginx가 다시 앱으로 넘겨 준다. 그래서 Java를 따로 실행하지 않아도 된다.

**1. 개발 서버를 띄운다.**

```bash
cd frontend
npm ci
npm run dev
```

`Local: http://localhost:5173/`이 보이면 [localhost:5173/mes/orders](http://localhost:5173/mes/orders)를 연다. 8080과 같은 데이터가 보인다. 로그인도 그대로 된다.

**2. 코드를 고쳐 본다.** `frontend/src/mes/WorkOrders.tsx`에서 `<h1>작업지시·실적</h1>`의 글자를 바꾸고 저장한다. 새로고침하지 않아도 브라우저의 제목이 바뀐다. 확인했으면 되돌린다.

```bash
git restore frontend/src/mes/WorkOrders.tsx
```

**3. 데이터가 오가는 것을 본다.** 브라우저 개발자 도구(F12)의 **Network** 탭을 열고 작업지시 상세로 들어간다. `work-orders/…` 요청이 보이고, 응답(Response)에서 `order`, `result`, `erp`, `erpPublishing`을 확인한다. ERP 상태가 대기라면 2초마다 같은 요청이 반복되다가 전송 완료 뒤 멈춘다.

**4. 타입 검사가 막아 주는 것을 본다.** `WorkOrders.tsx`의 `deliveryLabel`에서 `FAILED: '실패',` 줄을 지우고 `npm run build`를 실행한다. `Property 'FAILED' is missing in type ...` 오류로 빌드가 멈춘다. ERP 상태가 하나 늘었는데 화면 문구를 빼먹는 실수를 배포 전에 잡는 것이다. 확인 후 `git restore`로 되돌린다.

개발 서버는 터미널에서 `Ctrl+C`로 멈춘다.

## 자주 막히는 곳

- **개발 중에는 요청이 두 번 나간다.** `main.tsx`의 `StrictMode`는 개발 모드에서 effect를 일부러 한 번 더 실행해, 정리 함수를 빠뜨린 실수를 드러낸다. Network 탭에 첫 요청이 취소(canceled)로 보이는 것이 정상이다. 배포 빌드에서는 한 번만 나간다.
- **`setBusy(true)` 바로 다음 줄에서 `busy`가 아직 `false`다.** state는 다음 렌더링에서 바뀐다. 바뀐 값으로 할 일은 그 값을 쓰는 JSX나 effect에 둔다.
- **훅을 `if` 안에서 불렀다는 오류.** 훅은 컴포넌트 맨 위에서, 매번 같은 순서로 불러야 한다. 조건은 훅 **안**에 둔다. `WorkOrderDetail`의 effect가 `if (...) return;`으로 시작하는 이유다.
- **목록에 `key` 경고가 뜬다.** `map`으로 그린 각 항목에는 바뀌지 않는 고유 값(`key={post.id}`)을 줘야 React가 어느 줄이 바뀌었는지 안다.
- **5173에서 API가 502다.** Vite 뒤의 8080이 떠 있지 않다. Compose(`docker compose ps`)나 `bootRun`이 실행 중인지 본다.

## 확인 질문

**1.** `CompletionForm`이 `requestId`를 `useState`가 아니라 `useRef`에 두는 이유는? 매번 `crypto.randomUUID()`로 새로 만들면 어떤 문제가 생길까?

<details>
<summary>풀이</summary>

`requestId`는 화면에 보일 필요가 없으므로 다시 그리기를 일으키지 않는 `useRef`가 알맞다. 제출할 때마다 새 ID를 만들면, 응답을 못 받고 다시 누른 요청을 서버가 "다른 요청"으로 본다. 그러면 이미 완료된 지시라며 409를 받는다. 같은 토크 값이면 같은 ID를 재사용해야 서버가 기존 실적을 그대로 돌려줄 수 있다.

</details>

**2.** 작업지시 상세에서 ERP 상태가 **실패**가 되면 2초 폴링은 어떻게 멈추나?

<details>
<summary>풀이</summary>

새 응답으로 `status`가 `FAILED`가 되면 effect의 의존성이 바뀐다. React는 먼저 이전 effect의 정리 함수(`clearInterval`)로 타이머를 끄고, effect를 다시 실행한다. 이번에는 `status`가 `PENDING`·`SENDING`이 아니므로 `return`해서 새 타이머를 만들지 않는다.

</details>

**3.** 게시판 검색어는 왜 `useState`가 아니라 URL(`useSearchParams`)에 둘까?

<details>
<summary>풀이</summary>

state는 화면을 떠나면 사라진다. 검색어를 URL에 두면 상세를 보고 뒤로 가거나, 주소를 동료에게 보내거나, 새로고침해도 같은 검색 결과가 나온다. [라우팅 수업](../lessons/05-react-router.md)

</details>

이전: [Compose 기초](02-compose.md) · 다음: [웹 보안 기초](04-web-security.md)
