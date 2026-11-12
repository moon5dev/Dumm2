import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { ColumnDef } from '@tanstack/react-table';
import { Link } from 'react-router';
import { errorMessage, useQuery, write } from '../api';
import { ServerMesGrid } from './MesGrid';
import { formText } from '../form';

const ORDERS = '/api/mes/work-orders';

type Order = {
  id: string;
  itemCode: string;
  planRevision: number;
  quantity: number;
  controlPlanId: number;
  torqueMin: number;
  torqueMax: number;
  erpOrderNumber: string | null;
};
type Summary = Pick<Order, 'id' | 'itemCode' | 'planRevision' | 'quantity' | 'erpOrderNumber'> & {
  releasedAt: string;
  completedAt: string | null;
  completed: boolean;
  erpStatus: DeliveryStatus | null;
};
export type DeliveryStatus = 'PENDING' | 'SENDING' | 'SENT' | 'FAILED';
type Detail = {
  order: Order;
  result: { torque: number; goodQuantity: number; badQuantity: number; completedAt: string } | null;
  erp: { id: string; status: DeliveryStatus; attempts: number; lastError: string | null } | null;
  erpPublishing: boolean;
};

export const deliveryLabel: Record<DeliveryStatus, string> = {
  PENDING: '대기',
  SENDING: '전송 중',
  SENT: '전송 완료',
  FAILED: '실패',
};

const timestamp = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul',
  dateStyle: 'short',
  timeStyle: 'short',
  hourCycle: 'h23',
});
const quantityFormat = new Intl.NumberFormat('ko-KR');

export function WorkOrderLink({ id }: { id: string }) {
  return (
    <Link to={`/mes/orders/${id}`} aria-label={`작업지시 ${id}`}>
      {id.slice(0, 8)}
    </Link>
  );
}

const orderColumns: ColumnDef<Summary>[] = [
  { id: 'order', header: '작업지시', cell: ({ row }) => <WorkOrderLink id={row.original.id} /> },
  {
    accessorKey: 'erpOrderNumber',
    header: 'ERP 주문번호',
    enableSorting: false,
    cell: ({ row }) => row.original.erpOrderNumber ?? '—',
  },
  {
    id: 'ITEM_CODE',
    accessorKey: 'itemCode',
    header: '품목',
    sortDescFirst: false,
    cell: ({ row: { original: order } }) => (
      <>
        <span className="grid-item-code">{order.itemCode}</span>
        <br />
        <small>Rev. {order.planRevision}</small>
      </>
    ),
  },
  {
    id: 'QUANTITY',
    accessorKey: 'quantity',
    header: '수량',
    sortDescFirst: true,
    cell: ({ row }) => quantityFormat.format(row.original.quantity),
  },
  {
    accessorKey: 'completed',
    header: '상태',
    enableSorting: false,
    cell: ({ row }) =>
      row.original.completed ? '완료' : row.original.erpOrderNumber ? '접수' : '발행',
  },
  {
    id: 'RELEASED_AT',
    accessorKey: 'releasedAt',
    header: '등록 시각',
    sortDescFirst: true,
    cell: ({
      row: {
        original: { releasedAt },
      },
    }) => <time dateTime={releasedAt}>{timestamp.format(new Date(releasedAt))}</time>,
  },
  {
    id: 'COMPLETED_AT',
    accessorKey: 'completedAt',
    header: '완료 시각',
    sortDescFirst: true,
    cell: ({
      row: {
        original: { completedAt },
      },
    }) =>
      completedAt ? (
        <time dateTime={completedAt}>{timestamp.format(new Date(completedAt))}</time>
      ) : (
        '—'
      ),
  },
  {
    accessorKey: 'erpStatus',
    header: 'ERP 실적 전송',
    enableSorting: false,
    cell: ({
      row: {
        original: { erpStatus },
      },
    }) => (erpStatus ? deliveryLabel[erpStatus] : '—'),
  },
];

function postJson(path: string, body: object) {
  return write(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}

export function WorkOrderList() {
  const [search, setSearch] = useState({ itemCode: '', erp: 'ALL', revision: 0 });

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const itemCode = formText(form, 'itemCode').trim();
    const erp = formText(form, 'erp');
    setSearch((previous) => ({ itemCode, erp, revision: previous.revision + 1 }));
  }

  return (
    <div className="stack">
      <div>
        <Link className="back" to="/mes">
          ← mini-MES
        </Link>
        <h1>작업지시·실적</h1>
        <p className="muted">ERP에서 받은 지시를 열고 확정된 검사 기준으로 실적을 등록합니다.</p>
        <div className="actions">
          <Link to="/erp/orders">모의 ERP에서 생산오더 전송</Link>
          <Link to="/mes/reports/daily">일일 생산실적표</Link>
        </div>
      </div>
      <section className="panel stack">
        <h2>작업지시 목록</h2>
        <form className="grid-filters" onSubmit={applyFilters}>
          <label>
            품목 코드
            <input type="search" name="itemCode" placeholder="전체 품목" maxLength={255} />
          </label>
          <label>
            ERP 실적 전송 상태
            <select name="erp" defaultValue="ALL">
              <option value="ALL">전체 상태</option>
              {Object.entries(deliveryLabel).map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
              <option value="UNTRACKED">발송 건 없음</option>
            </select>
          </label>
          <button type="submit">조회</button>
        </form>
        <ServerMesGrid
          key={search.revision}
          endpoint={`${ORDERS}/page`}
          filters={{ itemCode: search.itemCode, erp: search.erp }}
          columns={orderColumns}
          initialSort={{ id: 'RELEASED_AT', desc: true }}
          getRowId={(order) => order.id}
          label="작업지시 목록"
          refreshable
        />
      </section>
    </div>
  );
}

export function WorkOrderDetail({ id, username }: { id: string; username?: string | null }) {
  const { data, error, refresh } = useQuery<Detail>(`${ORDERS}/${id}`);
  const [busy, setBusy] = useState(false);
  const [retryError, setRetryError] = useState('');
  const status = data?.erp?.status;
  const publishing = data?.erpPublishing ?? false;

  useEffect(() => {
    // 발송기가 꺼진 환경에서는 상태가 바뀌지 않으므로 다시 묻지 않는다.
    if (!publishing || (status !== 'PENDING' && status !== 'SENDING')) return;
    const timer = window.setInterval(refresh, 2000);
    return () => window.clearInterval(timer);
  }, [publishing, status, refresh]);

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
      <Link className="back" to="/mes/orders">
        ← 작업지시
      </Link>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!data && !error && <p role="status">작업지시를 불러오는 중입니다.</p>}
      {data && (
        <article className="panel stack">
          <p className="eyebrow">
            {data.order.itemCode} · {data.order.id.slice(0, 8)}
          </p>
          <h1>작업지시 {data.result ? '완료' : data.order.erpOrderNumber ? '접수' : '발행'}</h1>
          {data.order.erpOrderNumber && (
            <p>
              ERP 주문번호 <code>{data.order.erpOrderNumber}</code>
            </p>
          )}
          <p>
            수량 {data.order.quantity.toLocaleString()}개 ·{' '}
            <Link to={`/mes/${data.order.controlPlanId}`}>
              관리계획서 Rev. {data.order.planRevision}
            </Link>
          </p>
          <p>
            확정 체결 토크 기준{' '}
            <strong>
              {data.order.torqueMin} ~ {data.order.torqueMax} N·m
            </strong>
          </p>
          {data.result ? (
            <section className="stack">
              <h2>생산실적</h2>
              <p>
                측정값 {data.result.torque} N·m · 양품 {data.result.goodQuantity}개 · 불량{' '}
                {data.result.badQuantity}개
              </p>
              {data.erp && (
                <div>
                  <p>
                    ERP {deliveryLabel[data.erp.status]} · 시도 {data.erp.attempts}회
                  </p>
                  <small>
                    이벤트 ID <code>{data.erp.id}</code>
                    {data.erp.lastError && ` · ${data.erp.lastError}`}
                  </small>
                </div>
              )}
              {data.erp && !publishing && (
                <p className="notice" role="note">
                  이 실행 환경은 ERP 발송기가 꺼져 있어 실적이 <strong>대기</strong>로 남습니다.
                  실적 저장은 끝났고, 발송기를 켠 인스턴스가 나중에 같은 이벤트를 보냅니다.
                </p>
              )}
              {status === 'FAILED' && username && (
                <div className="actions">
                  <button disabled={busy} onClick={() => void retry()}>
                    ERP 재전송
                  </button>
                </div>
              )}
              {retryError && (
                <p className="error" role="alert">
                  {retryError}
                </p>
              )}
            </section>
          ) : username ? (
            <CompletionForm id={id} onComplete={refresh} />
          ) : (
            <p>로그인하면 실적을 등록할 수 있어요.</p>
          )}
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
    <form className="stack" onSubmit={(event) => void complete(event)}>
      <label>
        측정 토크 (N·m)
        <input name="torque" type="number" min="0" max="999999999.999" step="0.001" required />
      </label>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button disabled={busy}>실적 등록</button>
      </div>
    </form>
  );
}
