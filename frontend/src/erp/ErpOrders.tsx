import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { errorMessage, write } from '../api';
import { formText } from '../form';

type Receipt = {
  id: string;
  erpOrderNumber: string;
  itemCode: string;
  quantity: number;
  planRevision: number;
};

function newOrderNumber() {
  return `ERP-${crypto.randomUUID()}`;
}

export function ErpOrders({ username }: { username?: string | null }) {
  const [orderNumber, setOrderNumber] = useState(newOrderNumber);
  const [result, setResult] = useState<{ order: Receipt; replay: boolean }>();
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);

  async function send(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setSending(true);
    setError('');
    setResult(undefined);
    try {
      const response = await write('/api/erp/production-orders', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          orderNumber: orderNumber.trim(),
          itemCode: formText(form, 'itemCode').trim(),
          quantity: Number(form.get('quantity')),
        }),
      });
      setResult({ order: (await response.json()) as Receipt, replay: response.status === 200 });
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="stack">
      <div className="page-heading">
        <div>
          <h1>모의 ERP</h1>
          <p className="muted">생산오더를 전송하고 MES의 접수 결과를 확인합니다.</p>
        </div>
        <Link className="button secondary" to="/mes/orders">
          MES 작업지시 목록
        </Link>
      </div>
      {username ? (
        <form className="panel stack" onSubmit={(event) => void send(event)}>
          <h2>생산오더 전송</h2>
          <label>
            ERP 주문번호
            <input
              required
              maxLength={80}
              value={orderNumber}
              onChange={(event) => setOrderNumber(event.target.value)}
            />
          </label>
          <label>
            품목 코드
            <input
              name="itemCode"
              list="erp-demo-items"
              defaultValue="DM-100"
              maxLength={255}
              required
            />
          </label>
          <datalist id="erp-demo-items">
            <option value="DM-100" />
            <option value="DM-200" />
          </datalist>
          <label>
            생산 수량
            <input name="quantity" type="number" min="1" max="100000" defaultValue="100" required />
          </label>
          <div className="actions">
            <button disabled={sending}>{sending ? '전송 중…' : 'MES로 전송'}</button>
            <button
              type="button"
              className="secondary"
              disabled={sending}
              onClick={() => {
                setOrderNumber(newOrderNumber());
                setResult(undefined);
                setError('');
              }}
            >
              새 주문번호
            </button>
          </div>
          {error && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
        </form>
      ) : (
        <p className="panel">생산오더를 전송하려면 로그인해 주세요.</p>
      )}
      {result && (
        <section className="panel stack">
          <h2>{result.replay ? '기존 작업지시 확인' : 'MES 접수 완료'}</h2>
          <p>
            {result.order.erpOrderNumber} · {result.order.itemCode} ·{' '}
            {result.order.quantity.toLocaleString()}개
          </p>
          <p className="muted">MES에서 확정한 관리계획서 Rev. {result.order.planRevision}</p>
          <div className="actions">
            <Link className="button secondary" to={`/mes/orders/${result.order.id}`}>
              MES 작업지시 열기
            </Link>
          </div>
        </section>
      )}
    </div>
  );
}
