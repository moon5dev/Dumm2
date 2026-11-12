import { useMemo, useState, type FormEvent } from 'react';
import type { ColumnDef } from '@tanstack/react-table';
import { Link, useSearchParams } from 'react-router';
import { useQuery } from '../api';
import { ServerMesGrid } from './MesGrid';
import { deliveryLabel, WorkOrderLink, type DeliveryStatus } from './WorkOrders';
import { formText } from '../form';

const API = '/api/mes/reports/daily-production';
const REPORT_ZONE = 'Asia/Seoul';
const dateParts = new Intl.DateTimeFormat('en-CA', {
  timeZone: REPORT_ZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});
const count = new Intl.NumberFormat('ko-KR');
const percent = new Intl.NumberFormat('ko-KR', { style: 'percent', maximumFractionDigits: 1 });

type Filters = { date: string; itemCode: string };
type Totals = { goodQuantity: number; badQuantity: number; erpPendingOrders: number };
type Summary = {
  date: string;
  zone: string;
  totals: Totals;
  items: (Totals & { itemCode: string })[];
};
type Result = 'ALL' | 'GOOD' | 'BAD' | 'ERP_PENDING';
type OrderRow = {
  workOrderId: string;
  itemCode: string;
  completedAt: string;
  goodQuantity: number;
  badQuantity: number;
  erpStatus: DeliveryStatus | null;
};

const resultLabel: Record<Result, string> = {
  ALL: '전체',
  GOOD: '양품 포함',
  BAD: '불량 포함',
  ERP_PENDING: 'ERP 미전송',
};

function reportDate() {
  const parts = Object.fromEntries(
    dateParts.formatToParts(new Date()).map(({ type, value }) => [type, value]),
  );
  return [parts.year, parts.month, parts.day].join('-');
}

function yieldLabel({ goodQuantity, badQuantity }: Totals) {
  const total = goodQuantity + badQuantity;
  return total ? percent.format(goodQuantity / total) : '—';
}

export function DailyProductionReport() {
  const [query, setQuery] = useSearchParams();
  const queryKey = query.toString();
  const [today] = useState(reportDate);
  const filters = { date: query.get('date') || today, itemCode: query.get('itemCode') ?? '' };
  const [revision, setRevision] = useState(0);

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const date = formText(form, 'date');
    const itemCode = formText(form, 'itemCode').trim();
    const params = new URLSearchParams({ date });
    if (itemCode) params.set('itemCode', itemCode);
    if (queryKey === params.toString()) {
      setRevision((previous) => previous + 1);
    } else {
      setQuery(params);
    }
  }

  return (
    <div className="stack report-page">
      <Link className="back no-print" to="/mes">
        ← mini-MES
      </Link>
      <form key={queryKey} className="panel report-filters no-print" onSubmit={search}>
        <label>
          완료일 (한국 시간)
          <input
            type="date"
            name="date"
            required
            min="0001-01-01"
            max="9999-12-31"
            defaultValue={filters.date}
          />
        </label>
        <label>
          품목 코드
          <input
            name="itemCode"
            defaultValue={filters.itemCode}
            placeholder="전체 품목"
            maxLength={255}
          />
        </label>
        <button type="submit">조회</button>
      </form>
      <ReportResults key={`${queryKey}:${revision}`} filters={filters} />
    </div>
  );
}

function ReportResults({ filters }: { filters: Filters }) {
  const { data, error } = useQuery<Summary>(`${API}?${new URLSearchParams(filters)}`);
  const [result, setResult] = useState<Result>('ALL');
  const [item, setItem] = useState(filters.itemCode);
  if (error)
    return (
      <p className="error" role="alert">
        {error}
      </p>
    );
  if (!data) return <p role="status">생산실적표를 불러오는 중입니다.</p>;

  const { goodQuantity, badQuantity, erpPendingOrders } = data.totals;
  const metrics: { label: string; value: number; result: Result; unit: string }[] = [
    { label: '생산 수량', value: goodQuantity + badQuantity, result: 'ALL', unit: '개' },
    { label: '양품 수량', value: goodQuantity, result: 'GOOD', unit: '개' },
    { label: '불량 수량', value: badQuantity, result: 'BAD', unit: '개' },
    { label: 'ERP 미전송', value: erpPendingOrders, result: 'ERP_PENDING', unit: '건' },
  ];

  return (
    <>
      <article className="panel stack daily-report">
        <div className="page-heading">
          <div>
            <p className="eyebrow">MINI-MES · REPORTS</p>
            <h1>일일 생산실적표</h1>
            <p className="muted">
              {data.date} 완료 기준 · {data.zone} · {filters.itemCode || '전체 품목'}
            </p>
          </div>
          <button type="button" className="secondary no-print" onClick={() => window.print()}>
            인쇄 / PDF
          </button>
        </div>
        <div className="report-metrics" aria-label="생산 지표">
          {metrics.map((metric) => (
            <div className="report-metric" key={metric.result}>
              <p>
                <button
                  className="report-link no-print"
                  type="button"
                  aria-controls="report-orders"
                  aria-pressed={result === metric.result && item === filters.itemCode}
                  onClick={() => {
                    setResult(metric.result);
                    setItem(filters.itemCode);
                  }}
                >
                  {metric.label}
                </button>
                <span className="print-only">{metric.label}</span>
              </p>
              <strong>
                {count.format(metric.value)} <small>{metric.unit}</small>
              </strong>
            </div>
          ))}
          <div className="report-metric">
            <p>수율</p>
            <strong>{yieldLabel(data.totals)}</strong>
          </div>
        </div>
        <h2>품목별 실적</h2>
        {data.items.length === 0 ? (
          <p className="empty">조회 조건에 완료된 작업이 없습니다.</p>
        ) : (
          <div className="table-scroll">
            <table className="report-table" aria-label="품목별 실적">
              <thead>
                <tr>
                  <th scope="col">품목</th>
                  <th scope="col">생산</th>
                  <th scope="col">양품</th>
                  <th scope="col">불량</th>
                  <th scope="col">수율</th>
                  <th scope="col">ERP 미전송</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((row) => (
                  <tr key={row.itemCode}>
                    <th scope="row" className="report-item-code">
                      <button
                        type="button"
                        className="report-link no-print"
                        aria-controls="report-orders"
                        aria-pressed={item === row.itemCode}
                        onClick={() => setItem(row.itemCode)}
                      >
                        {row.itemCode}
                      </button>
                      <span className="print-only">{row.itemCode}</span>
                    </th>
                    <td>{count.format(row.goodQuantity + row.badQuantity)}</td>
                    <td>{count.format(row.goodQuantity)}</td>
                    <td>{count.format(row.badQuantity)}</td>
                    <td>{yieldLabel(row)}</td>
                    <td>{count.format(row.erpPendingOrders)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <p className="muted">ERP 미전송은 조회 시점의 대기·전송 중·실패 작업지시 건수입니다.</p>
      </article>
      <section
        id="report-orders"
        className="panel stack no-print"
        aria-labelledby="report-orders-title"
      >
        <div className="page-heading">
          <div>
            <h2 id="report-orders-title">원본 작업지시</h2>
            <p className="muted">
              {item || '전체 품목'} · {resultLabel[result]}
            </p>
          </div>
          {item !== filters.itemCode && (
            <button className="secondary" type="button" onClick={() => setItem(filters.itemCode)}>
              전체 품목 보기
            </button>
          )}
        </div>
        <ReportOrders
          key={JSON.stringify([item, result])}
          filters={{ date: data.date, itemCode: item }}
          result={result}
          zone={data.zone}
        />
      </section>
    </>
  );
}

function ReportOrders({
  filters,
  result,
  zone,
}: {
  filters: Filters;
  result: Result;
  zone: string;
}) {
  const columns = useMemo<ColumnDef<OrderRow>[]>(() => {
    const time = new Intl.DateTimeFormat('ko-KR', {
      timeZone: zone,
      timeStyle: 'medium',
      hourCycle: 'h23',
    });
    return [
      {
        id: 'order',
        header: '작업지시',
        cell: ({ row }) => <WorkOrderLink id={row.original.workOrderId} />,
      },
      {
        id: 'ITEM_CODE',
        accessorKey: 'itemCode',
        header: '품목',
        sortDescFirst: false,
        cell: ({ row }) => <span className="grid-item-code">{row.original.itemCode}</span>,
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
        }) => <time dateTime={completedAt}>{time.format(new Date(completedAt))}</time>,
      },
      {
        id: 'GOOD_QUANTITY',
        accessorKey: 'goodQuantity',
        header: '양품',
        sortDescFirst: true,
        cell: ({ row }) => count.format(row.original.goodQuantity),
      },
      {
        id: 'BAD_QUANTITY',
        accessorKey: 'badQuantity',
        header: '불량',
        sortDescFirst: true,
        cell: ({ row }) => count.format(row.original.badQuantity),
      },
      {
        accessorKey: 'erpStatus',
        header: 'ERP',
        enableSorting: false,
        cell: ({
          row: {
            original: { erpStatus },
          },
        }) => (erpStatus ? deliveryLabel[erpStatus] : '—'),
      },
    ];
  }, [zone]);

  return (
    <ServerMesGrid
      endpoint={`${API}/orders`}
      filters={{ ...filters, result }}
      columns={columns}
      initialSort={{ id: 'COMPLETED_AT', desc: true }}
      getRowId={(row) => row.workOrderId}
      label="원본 작업지시"
    />
  );
}
