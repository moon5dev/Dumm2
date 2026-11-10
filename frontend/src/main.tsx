import { StrictMode, useState, useSyncExternalStore, type FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import { errorMessage, useQuery, write } from './api';
import { BoardDetail, BoardList, NewPost } from './board/Board';
import { DailyProductionReport } from './mes/DailyProductionReport';
import { MesOverview, RunSheet } from './mes/Mes';
import { WorkOrderDetail, WorkOrderList } from './mes/WorkOrders';
import { ThemeMenu } from './ThemeMenu';
import './styles.css';

function subscribeToHash(listener: () => void) {
  window.addEventListener('hashchange', listener);
  return () => window.removeEventListener('hashchange', listener);
}

function App() {
  const location = useSyncExternalStore(subscribeToHash, () => window.location.hash.slice(1) || '/board');
  const [path, query] = location.split('?');
  const session = useQuery<{ username: string | null; loginEnabled: boolean }>('/api/session');
  const username = session.data?.username;
  const isMes = path.startsWith('/mes');
  const postId = path.match(/^\/board\/(\d+)$/)?.[1];
  const planId = path.match(/^\/mes\/(\d+)$/)?.[1];
  const orderId = path.match(/^\/mes\/orders\/([0-9a-f-]{36})$/i)?.[1];

  let screen;
  if (path === '/board') {
    screen = <BoardList key={location} query={new URLSearchParams(query)} username={username} />;
  } else if (path === '/board/new') {
    screen = <NewPost username={username} />;
  } else if (postId) {
    screen = <BoardDetail key={postId} id={postId} username={username} />;
  } else if (path === '/mes') {
    screen = <MesOverview />;
  } else if (path === '/mes/orders') {
    screen = <WorkOrderList username={username} />;
  } else if (path === '/mes/reports/daily') {
    screen = <DailyProductionReport key={location} query={new URLSearchParams(query)} />;
  } else if (orderId) {
    screen = <WorkOrderDetail key={orderId} id={orderId} username={username} />;
  } else if (planId) {
    screen = <RunSheet key={planId} id={planId} />;
  } else {
    screen = <section className="panel"><h1>페이지를 찾을 수 없어요.</h1><a href="#/board">게시판으로 돌아가기</a></section>;
  }

  return (
    <>
      <header className="site-header no-print">
        <div className="header-inner">
          <a className="brand" href="#/board"><span className="brand-mark">D</span> Dumm2</a>
          <nav aria-label="예제 메뉴">
            <a href="#/board" aria-current={!isMes ? 'page' : undefined}>게시판</a>
            <a href="#/mes" aria-current={isMes ? 'page' : undefined}>mini-MES</a>
          </nav>
          <div className="header-tools">
            <ThemeMenu />
            {session.data && (session.data.loginEnabled
              ? <SessionMenu username={username} refresh={session.refresh} />
              : <span className="session-user">읽기 전용</span>)}
          </div>
        </div>
      </header>
      <main className="shell">{screen}</main>
    </>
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
          username: String(data.get('username')),
          password: String(data.get('password')),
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
          <button className="secondary" onClick={logout} disabled={busy}>로그아웃</button>
        </>
      ) : (
        <button className="secondary" onClick={() => { setOpen(!open); setError(''); }} aria-expanded={open}>로그인</button>
      )}
      {open && !username && (
        <form className="login-form panel stack" onSubmit={submit}>
          <strong>데모 계정으로 로그인</strong>
          <p className="muted">아이디 <code>demo</code>와 실행할 때 설정한 비밀번호를 사용하세요.</p>
          <label>아이디<input name="username" autoComplete="username" required /></label>
          <label>비밀번호<input name="password" type="password" autoComplete="current-password" required /></label>
          <button disabled={busy}>로그인</button>
          {error && <p className="error" role="alert">{error}</p>}
        </form>
      )}
      {error && !open && <p className="session-error error" role="alert">{error}</p>}
    </div>
  );
}

createRoot(document.getElementById('root')!).render(
  <StrictMode><App /></StrictMode>,
);
