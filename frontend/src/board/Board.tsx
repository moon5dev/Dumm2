import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { errorMessage, useQuery, write } from '../api';
import { formText } from '../form';

const POSTS = '/api/board/posts';

type Summary = { id: number; title: string; author: string; createdAt: string };
type Attachment = { id: number; name: string; byteSize: number };
type Post = Summary & { body: string; attachments: Attachment[] };
type PostPage = { items: Summary[]; page: number; totalPages: number; totalItems: number };

function listUrl(query: string, page = 0) {
  return new URLSearchParams({ q: query, page: String(page) }).toString();
}

const formatDate = (date: string) =>
  new Intl.DateTimeFormat('ko-KR', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(date));

function fileSize(bytes: number) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

export function BoardList({ username }: { username?: string | null }) {
  const [query, setQuery] = useSearchParams();
  const queryKey = query.toString();
  const search = (query.get('q') ?? '').slice(0, 120);
  const page = Number(query.get('page') ?? 0);
  const index = Number.isInteger(page) && page >= 0 && page <= 100000 ? page : 0;
  const { data, error, pending } = useQuery<PostPage>(`${POSTS}?${listUrl(search, index)}`);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const value = formText(new FormData(event.currentTarget), 'q').trim();
    const nextQuery = listUrl(value);
    if (queryKey !== nextQuery) setQuery(nextQuery);
  }

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">WEB PATTERNS</p>
          <h1>게시판</h1>
          <p className="muted">검색, 페이지네이션, 세션 인증과 첨부파일을 살펴볼 수 있어요.</p>
        </div>
        {username && (
          <Link className="button" to="/board/new">
            글 작성
          </Link>
        )}
      </div>
      <section className="panel stack">
        <form key={queryKey} className="search" onSubmit={submit} role="search">
          <input
            aria-label="게시글 제목 검색"
            name="q"
            placeholder="제목 검색"
            defaultValue={search}
            maxLength={120}
          />
          <button className="secondary">검색</button>
          {search && <Link to="/board">초기화</Link>}
        </form>
        {pending && <p role="status">게시글을 불러오는 중입니다.</p>}
        {!pending && error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {!pending && data && (
          <>
            <p className="muted">게시글 {data.totalItems}건</p>
            {data.items.length ? (
              <div className="table-scroll">
                <table>
                  <thead>
                    <tr>
                      <th scope="col">제목</th>
                      <th scope="col">작성자</th>
                      <th scope="col">작성일</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.items.map((post) => (
                      <tr key={post.id}>
                        <td>
                          <Link to={`/board/${post.id}`}>{post.title}</Link>
                        </td>
                        <td>{post.author}</td>
                        <td>{formatDate(post.createdAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="empty">
                {search
                  ? '검색 결과가 없습니다.'
                  : '아직 작성된 글이 없습니다. 로그인 후 첫 글을 작성해 보세요.'}
              </p>
            )}
            {data.totalPages > 1 && (
              <nav className="actions" aria-label="게시판 페이지">
                {data.page > 0 && <Link to={`?${listUrl(search, data.page - 1)}`}>이전</Link>}
                <span>
                  {data.page + 1} / {data.totalPages}
                </span>
                {data.page + 1 < data.totalPages && (
                  <Link to={`?${listUrl(search, data.page + 1)}`}>다음</Link>
                )}
              </nav>
            )}
          </>
        )}
      </section>
    </>
  );
}

export function NewPost({ username }: { username?: string | null }) {
  return (
    <>
      <Link className="back" to="/board">
        ← 게시판
      </Link>
      <h1>글 작성</h1>
      <section className="panel">
        {username ? <PostForm /> : <p>글을 작성하려면 로그인해 주세요.</p>}
      </section>
    </>
  );
}

function PostForm({ post, onSaved }: { post?: Post; onSaved?: () => void }) {
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    const data = new FormData(event.currentTarget);
    if (!post) {
      const files = data
        .getAll('files')
        .filter((file): file is File => file instanceof File && file.name !== '');
      if (files.length > 5 || files.some((file) => file.size > 5 * 1024 * 1024)) {
        setError('첨부파일은 최대 5개, 파일당 5MB까지 등록할 수 있습니다.');
        return;
      }
      if (files.length === 0) data.delete('files');
    }
    setBusy(true);
    try {
      if (post) {
        await write(`${POSTS}/${post.id}`, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ title: data.get('title'), body: data.get('body') }),
        });
        onSaved?.();
      } else {
        const response = await write(POSTS, { method: 'POST', body: data });
        const created = (await response.json()) as { id: number };
        void navigate(`/board/${created.id}`);
      }
    } catch (error) {
      setError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="stack" onSubmit={(event) => void submit(event)}>
      <label>
        제목
        <input name="title" required maxLength={120} defaultValue={post?.title} />
      </label>
      <label>
        본문
        <textarea name="body" required maxLength={10000} rows={8} defaultValue={post?.body} />
      </label>
      {!post && (
        <div>
          <label>
            첨부파일
            <input name="files" type="file" multiple aria-describedby="file-limits" />
          </label>
          <small id="file-limits">최대 5개, 파일당 5MB</small>
        </div>
      )}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button disabled={busy}>{busy ? '저장 중…' : '저장'}</button>
      </div>
    </form>
  );
}

export function BoardDetail({ id, username }: { id: string; username?: string | null }) {
  const navigate = useNavigate();
  const { data: post, error, refresh } = useQuery<Post>(`${POSTS}/${id}`);
  const [editing, setEditing] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState('');

  async function remove() {
    if (!window.confirm('글과 첨부파일을 삭제할까요?')) return;
    setDeleteError('');
    setDeleting(true);
    try {
      await write(`${POSTS}/${id}`, { method: 'DELETE' });
      void navigate('/board');
    } catch (error) {
      setDeleteError(errorMessage(error));
    } finally {
      setDeleting(false);
    }
  }

  return (
    <>
      <Link className="back" to="/board">
        ← 게시판
      </Link>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!post && !error && <p role="status">게시글을 불러오는 중입니다.</p>}
      {post && (
        <article className="panel stack">
          <h1>{post.title}</h1>
          <p className="muted">
            {post.author} · {formatDate(post.createdAt)}
          </p>
          {editing && username === post.author ? (
            <PostForm
              post={post}
              onSaved={() => {
                setEditing(false);
                refresh();
              }}
            />
          ) : (
            <p className="post-body">{post.body}</p>
          )}
          {post.attachments.length > 0 && (
            <section className="attachments" aria-label="첨부파일">
              <h2>첨부파일</h2>
              <ul>
                {post.attachments.map((file) => (
                  <li key={file.id}>
                    <a href={`${POSTS}/${post.id}/attachments/${file.id}`} download>
                      {file.name}
                    </a>{' '}
                    <small>{fileSize(file.byteSize)}</small>
                  </li>
                ))}
              </ul>
            </section>
          )}
          {username === post.author && (
            <div className="actions">
              <button className="secondary" onClick={() => setEditing(!editing)}>
                {editing ? '수정 취소' : '수정'}
              </button>
              {!editing && (
                <button className="danger" onClick={() => void remove()} disabled={deleting}>
                  삭제
                </button>
              )}
            </div>
          )}
          {deleteError && (
            <p className="error" role="alert">
              {deleteError}
            </p>
          )}
        </article>
      )}
    </>
  );
}
