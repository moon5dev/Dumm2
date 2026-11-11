import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { ColumnDef } from '@tanstack/react-table';
import { Link, useNavigate } from 'react-router';
import { errorMessage, useQuery, write } from '../api';
import { ServerMesGrid } from './MesGrid';

const ORDERS = '/api/mes/work-orders';
const PLAN_LIST = '/api/mes/control-plans';

type Plan = { id: number; itemCode: string; itemName: string; revision: number; status: string };
type Order = {
  id: string; itemCode: string; planRevision: number; quantity: number;
  controlPlanId: number; torqueMin: number; torqueMax: number;
};
type Summary = Pick<Order, 'id' | 'itemCode' | 'planRevision' | 'quantity'> & {
  releasedAt: string; completedAt: string | null; completed: boolean; erpStatus: DeliveryStatus | null;
};
export type DeliveryStatus = 'PENDING' | 'SENDING' | 'SENT' | 'FAILED';
type Detail = {
  order: Order;
  result: { torque: number; goodQuantity: number; badQuantity: number; completedAt: string } | null;
  erp: { id: string; status: DeliveryStatus; attempts: number; lastError: string | null } | null;
};

export const deliveryLabel: Record<DeliveryStatus, string> = {
  PENDING: '대기', SENDING: '전송 중', SENT: '전송 완료', FAILED: '실패',
};

const timestamp = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', dateStyle: 'short', timeStyle: 'short', hourCycle: 'h23',
});
const quantityFormat = new Intl.NumberFormat('ko-KR');

export function WorkOrderLink({ id }: { id: string }) {
  return <Link to={`/mes/orders/${id}`} aria-label={`작업지시 ${id}`}>{id.slice(0, 8)}</Link>;
}

const orderColumns: ColumnDef<Summary>[] = [
  { id: 'order', header: '작업지시', cell: ({ row }) => <WorkOrderLink id={row.original.id} /> },
  { id: 'ITEM_CODE', accessorKey: 'itemCode', header: '품목', sortDescFirst: false,
    cell: ({ row: { original: order } }) => (
      <><span className="grid-item-code">{order.itemCode}</span><br /><small>Rev. {order.planRevision}</small></>
    ) },
  { id: 'QUANTITY', accessorKey: 'quantity', header: '수량', sortDescFirst: true,
    cell: ({ row }) => quantityFormat.format(row.original.quantity) },
  { accessorKey: 'completed', header: '상태', enableSorting: false,
    cell: ({ row }) => row.original.completed ? '완료' : '발행' },
  { id: 'RELEASED_AT', accessorKey: 'releasedAt', header: '발행 시각', sortDescFirst: true,
    cell: ({ row: { original: { releasedAt } } }) => (
      <time dateTime={releasedAt}>{timestamp.format(new Date(releasedAt))}</time>
    ) },
  { id: 'COMPLETED_AT', accessorKey: 'completedAt', header: '완료 시각', sortDescFirst: true,
    cell: ({ row: { original: { completedAt } } }) => completedAt
      ? <time dateTime={completedAt}>{timestamp.format(new Date(completedAt))}</time> : '—' },
  { accessorKey: 'erpStatus', header: 'ERP', enableSorting: false,
    cell: ({ row: { original: { erpStatus } } }) => erpStatus ? deliveryLabel[erpStatus] : '—' },
];

function postJson(path: string, body: object) {
  return write(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}

export function WorkOrderList({ username }: { username?: string | null }) {
  const [search, setSearch] = useState({ itemCode: '', erp: 'ALL', revision: 0 });

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const itemCode = String(form.get('itemCode')).trim();
    const erp = String(form.get('erp'));
    setSearch(previous => ({ itemCode, erp, revision: previous.revision + 1 }));
  }

  return (
    <div className="stack">
      <div>
        <Link className="back" to="/mes">← mini-MES</Link>
        <h1>작업지시·실적</h1>
        <p className="muted">발행 때 정한 검사 기준으로 실적을 등록하고 ERP 전송 상태를 확인합니다.</p>
        <Link to="/mes/reports/daily">일일 생산실적표</Link>
      </div>
      {username && <ReleaseForm />}
      <section className="panel stack">
        <h2>작업지시 목록</h2>
        <form className="grid-filters" onSubmit={applyFilters}>
          <label>품목 코드
            <input type="search" name="itemCode" placeholder="전체 품목" maxLength={255} />
          </label>
          <label>ERP 상태
            <select name="erp" defaultValue="ALL">
              <option value="ALL">전체 상태</option>
              {Object.entries(deliveryLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              <option value="UNTRACKED">발송 건 없음</option>
            </select>
          </label>
          <button type="submit">조회</button>
        </form>
        <ServerMesGrid key={search.revision} endpoint={`${ORDERS}/page`}
          filters={{ itemCode: search.itemCode, erp: search.erp }} columns={orderColumns}
          initialSort={{ id: 'RELEASED_AT', desc: true }} getRowId={order => order.id}
          label="작업지시 목록" refreshable />
      </section>
    </div>
  );
}

function ReleaseForm() {
  const navigate = useNavigate();
  const { data, error: plansError } = useQuery<Plan[]>(PLAN_LIST);
  const plans = data?.filter(plan => plan.status === 'APPROVED') ?? [];
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function release(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      const response = await postJson(ORDERS, {
        controlPlanId: Number(form.get('plan')),
        quantity: Number(form.get('quantity')),
      });
      const order: Order = await response.json();
      navigate(`/mes/orders/${order.id}`);
    } catch (error) {
      setError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="panel stack" onSubmit={release}>
      <h2>작업지시 발행</h2>
      <label>관리계획서
        <select name="plan" required defaultValue="">
          <option value="" disabled>승인된 계획을 선택하세요</option>
          {plans.map(plan => <option key={plan.id} value={plan.id}>{plan.itemCode} · {plan.itemName} · Rev. {plan.revision}</option>)}
        </select>
      </label>
      <label>생산 수량<input name="quantity" type="number" min="1" max="100000" defaultValue="100" required /></label>
      {(error || plansError) && <p className="error" role="alert">{error || plansError}</p>}
      <div className="actions"><button disabled={busy || !plans.length}>발행</button></div>
    </form>
  );
}

export function WorkOrderDetail({ id, username }: { id: string; username?: string | null }) {
  const { data, error, refresh } = useQuery<Detail>(`${ORDERS}/${id}`);
  const [busy, setBusy] = useState(false);
  const [retryError, setRetryError] = useState('');
  const status = data?.erp?.status;

  useEffect(() => {
    if (status !== 'PENDING' && status !== 'SENDING') return;
    const timer = window.setInterval(refresh, 2000);
    return () => window.clearInterval(timer);
  }, [status, refresh]);

  async function retry() {
    setBusy(true);
    setRetryError('');
    try {
      await write(`${ORDERS}/${id}/erp-retry`, { method: 'POST' });
      refresh();
    } catch (error) {
      setRetryError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <Link className="back" to="/mes/orders">← 작업지시</Link>
      {error && <p className="error" role="alert">{error}</p>}
      {!data && !error && <p role="status">작업지시를 불러오는 중입니다.</p>}
      {data && (
        <article className="panel stack">
          <p className="eyebrow">{data.order.itemCode} · {data.order.id.slice(0, 8)}</p>
          <h1>작업지시 {data.result ? '완료' : '발행'}</h1>
          <p>수량 {data.order.quantity.toLocaleString()}개 · <Link to={`/mes/${data.order.controlPlanId}`}>관리계획서 Rev. {data.order.planRevision}</Link></p>
          <p>발행 당시 체결 토크 기준 <strong>{data.order.torqueMin} ~ {data.order.torqueMax} N·m</strong></p>
          {data.result ? (
            <section className="stack">
              <h2>생산실적</h2>
              <p>측정값 {data.result.torque} N·m · 양품 {data.result.goodQuantity}개 · 불량 {data.result.badQuantity}개</p>
              {data.erp && <div>
                <p>ERP {deliveryLabel[data.erp.status]} · 시도 {data.erp.attempts}회</p>
                <small>이벤트 ID <code>{data.erp.id}</code>{data.erp.lastError && ` · ${data.erp.lastError}`}</small>
              </div>}
              {status === 'FAILED' && username && <div className="actions">
                <button disabled={busy} onClick={retry}>ERP 재전송</button>
              </div>}
              {retryError && <p className="error" role="alert">{retryError}</p>}
            </section>
          ) : username ? <CompletionForm id={id} onComplete={refresh} /> : <p>로그인하면 실적을 등록할 수 있어요.</p>}
        </article>
      )}
    </>
  );
}

function CompletionForm({ id, onComplete }: { id: string; onComplete: () => void }) {
  const attempt = useRef<{ torque: number; id: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function complete(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const torque = Number(new FormData(event.currentTarget).get('torque'));
    if (!attempt.current || attempt.current.torque !== torque) {
      attempt.current = { torque, id: crypto.randomUUID() };
    }
    setBusy(true);
    setError('');
    try {
      await postJson(`${ORDERS}/${id}/completion`, { requestId: attempt.current.id, torque });
      onComplete();
    } catch (error) {
      setError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="stack" onSubmit={complete}>
      <label>측정 토크 (N·m)<input name="torque" type="number" min="0" max="999999999.999" step="0.001" required /></label>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="actions"><button disabled={busy}>실적 등록</button></div>
    </form>
  );
}
