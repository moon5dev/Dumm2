import { StrictMode, useState, type FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import {
  BrowserRouter,
  Link,
  Navigate,
  NavLink,
  Outlet,
  Route,
  Routes,
  useLocation,
  useParams,
} from 'react-router';
import { errorMessage, useQuery, write } from './api';
import { formText } from './form';
import { BoardDetail, BoardList, NewPost } from './board/Board';
import { ErpOrders } from './erp/ErpOrders';
import { DailyProductionReport } from './mes/DailyProductionReport';
import { MesOverview, RunSheet } from './mes/Mes';
import { WorkOrderDetail, WorkOrderList } from './mes/WorkOrders';
import { ThemeMenu } from './ThemeMenu';
import './styles.css';

type Session = { username: string | null; loginEnabled: boolean };

function App() {
  const { data: session, refresh } = useQuery<Session>('/api/session');
  const username = session?.username;

  return (
    <Routes>
      <Route element={<AppLayout session={session} refresh={refresh} />}>
        <Route index element={<HomeRoute />} />
        <Route path="board">
          <Route index element={<BoardList username={username} />} />
          <Route path="new" element={<NewPost username={username} />} />
          <Route path=":postId" element={<BoardDetailRoute username={username} />} />
        </Route>
        <Route path="mes">
          <Route index element={<MesOverview />} />
          <Route path="orders" element={<WorkOrderList />} />
          <Route path="orders/:orderId" element={<WorkOrderDetailRoute username={username} />} />
          <Route path="reports/daily" element={<DailyProductionReport />} />
          <Route path=":planId" element={<RunSheetRoute />} />
        </Route>
        <Route path="erp/orders" element={<ErpOrders username={username} />} />
        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
  );
}

function HomeRoute() {
  const { hash } = useLocation();
  const legacyPath = hash.slice(1);
  const destination = /^\/(?:board|mes)(?:[/?]|$)/i.test(legacyPath) ? legacyPath : '/board';
  return <Navigate to={destination} replace />;
}

function AppLayout({ session, refresh }: { session?: Session; refresh: () => void }) {
  return (
    <>
      <header className="site-header no-print">
        <div className="header-inner">
          <Link className="brand" to="/board">
            <span className="brand-mark">D</span> Dumm2
          </Link>
          <nav aria-label="예제 메뉴">
            <NavLink to="/board">게시판</NavLink>
            <NavLink to="/mes">mini-MES</NavLink>
            <NavLink to="/erp/orders">모의 ERP</NavLink>
          </nav>
          <div className="header-tools">
            <ThemeMenu />
            {session &&
              (session.loginEnabled ? (
                <SessionMenu username={session.username} refresh={refresh} />
              ) : (
                <span className="session-user">읽기 전용</span>
              ))}
          </div>
        </div>
      </header>
      <main className="shell">
        <Outlet />
      </main>
    </>
  );
}

function BoardDetailRoute({ username }: { username?: string | null }) {
  const { postId } = useParams<'postId'>();
  if (!postId || !/^\d+$/.test(postId)) return <NotFound />;
  return <BoardDetail key={postId} id={postId} username={username} />;
}

function RunSheetRoute() {
  const { planId } = useParams<'planId'>();
  if (!planId || !/^\d+$/.test(planId)) return <NotFound />;
  return <RunSheet key={planId} id={planId} />;
}

function WorkOrderDetailRoute({ username }: { username?: string | null }) {
  const { orderId } = useParams<'orderId'>();
  if (!orderId || !/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(orderId))
    return <NotFound />;
  return <WorkOrderDetail key={orderId} id={orderId} username={username} />;
}

function NotFound() {
  return (
    <section className="panel">
      <h1>페이지를 찾을 수 없어요.</h1>
      <Link to="/board">게시판으로 돌아가기</Link>
    </section>
  );
}

function SessionMenu({ username, refresh }: { username?: string | null; refresh: () => void }) {
  const [open, setOpen] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await write('/api/login', {
        method: 'POST',
        body: new URLSearchParams({
          username: formText(data, 'username'),
          password: formText(data, 'password'),
        }),
      });
      setOpen(false);
      refresh();
    } catch (error) {
      setError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function logout() {
    setBusy(true);
    setError('');
    try {
      await write('/api/logout', { method: 'POST' });
      refresh();
    } catch (error) {
      setError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="session">
      {username ? (
        <>
          <span className="session-user">{username}</span>
          <button className="secondary" onClick={() => void logout()} disabled={busy}>
            로그아웃
          </button>
        </>
      ) : (
        <button
          className="secondary"
          onClick={() => {
            setOpen(!open);
            setError('');
          }}
          aria-expanded={open}
        >
          로그인
        </button>
      )}
      {open && !username && (
        <form className="login-form panel stack" onSubmit={(event) => void submit(event)}>
          <strong>데모 계정으로 로그인</strong>
          <p className="muted">
            아이디 <code>demo</code>와 실행할 때 설정한 비밀번호를 사용하세요.
          </p>
          <label>
            아이디
            <input name="username" autoComplete="username" required />
          </label>
          <label>
            비밀번호
            <input name="password" type="password" autoComplete="current-password" required />
          </label>
          <button disabled={busy}>로그인</button>
          {error && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
        </form>
      )}
      {error && !open && (
        <p className="session-error error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </StrictMode>,
);
