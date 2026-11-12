import { useState } from 'react';
import {
  getCoreRowModel,
  getFilteredRowModel,
  getSortedRowModel,
  useReactTable,
  type ColumnDef,
} from '@tanstack/react-table';
import { Link } from 'react-router';
import { useQuery } from '../api';
import { MesGrid } from './MesGrid';

const PLANS = '/api/mes/control-plans';

type Plan = {
  id: number;
  itemCode: string;
  itemName: string;
  revision: number;
  status: 'APPROVED' | 'DRAFT';
  routingCode: string;
  routingRevision: number;
};
type Point = {
  characteristic: 'TORQUE' | 'SPEED';
  name: string;
  lower: number;
  upper: number;
  unit: string;
  method: string;
};
type Step = { number: number; name: string; workCenter: string; points: Point[] };
type Sheet = { plan: Plan; steps: Step[] };

const planColumns: ColumnDef<Plan>[] = [
  {
    accessorKey: 'itemCode',
    header: '품목 코드',
    sortDescFirst: false,
    cell: ({ row }) => <strong className="grid-item-code">{row.original.itemCode}</strong>,
  },
  { accessorKey: 'itemName', header: '품목명', sortDescFirst: false },
  {
    accessorKey: 'revision',
    header: '계획 리비전',
    enableGlobalFilter: false,
    cell: ({ row }) => `Rev. ${row.original.revision}`,
  },
  {
    accessorKey: 'routingCode',
    header: '라우팅',
    enableGlobalFilter: false,
    enableSorting: false,
    cell: ({ row: { original: plan } }) => `${plan.routingCode} · Rev. ${plan.routingRevision}`,
  },
  {
    accessorKey: 'status',
    header: '상태',
    enableGlobalFilter: false,
    enableSorting: false,
    cell: ({ row: { original: plan } }) => (
      <span className={`badge ${plan.status.toLowerCase()}`}>
        {plan.status === 'APPROVED' ? '승인' : '초안'}
      </span>
    ),
  },
  {
    id: 'runSheet',
    header: '런시트',
    cell: ({ row: { original: plan } }) =>
      plan.status === 'APPROVED' ? (
        <Link to={`/mes/${plan.id}`}>런시트 보기</Link>
      ) : (
        <small>승인 대기</small>
      ),
  },
];

function ControlPlanGrid({ plans }: { plans: Plan[] }) {
  const [search, setSearch] = useState('');
  const table = useReactTable({
    data: plans,
    columns: planColumns,
    getRowId: (plan) => String(plan.id),
    state: { globalFilter: search.trim() },
    enableMultiSort: false,
    getCoreRowModel: getCoreRowModel(),
    getFilteredRowModel: getFilteredRowModel(),
    getSortedRowModel: getSortedRowModel(),
  });
  return (
    <>
      <label className="grid-search">
        품목 코드 또는 이름
        <input type="search" value={search} onChange={(event) => setSearch(event.target.value)} />
      </label>
      <MesGrid
        table={table}
        label="품목별 관리계획서"
        emptyLabel="조건에 맞는 관리계획서가 없습니다."
      />
    </>
  );
}

export function MesOverview() {
  const { data, error } = useQuery<Plan[]>(PLANS);

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">MANUFACTURING PATTERNS</p>
          <h1>mini-MES</h1>
          <p className="muted">
            두 품목이 같은 라우팅을 쓰면서도 관리 기준을 다르게 가질 수 있어요.
          </p>
        </div>
        <div className="actions no-print">
          <Link className="button secondary" to="/mes/reports/daily">
            일일 생산실적표
          </Link>
          <Link className="button" to="/mes/orders">
            작업지시·실적
          </Link>
        </div>
      </div>
      <section className="panel stack">
        <h2>품목별 관리계획서</h2>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {!data && !error && <p role="status">관리계획서를 불러오는 중입니다.</p>}
        {data && <ControlPlanGrid plans={data} />}
      </section>
    </>
  );
}

export function RunSheet({ id }: { id: string }) {
  const { data, error } = useQuery<Sheet>(`${PLANS}/${id}/run-sheet`);

  return (
    <>
      <Link className="back no-print" to="/mes">
        ← 관리계획서
      </Link>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!data && !error && <p role="status">런시트를 불러오는 중입니다.</p>}
      {data && (
        <article className="panel run-sheet stack">
          <div className="page-heading">
            <div>
              <p className="eyebrow">
                {data.plan.itemCode} · {data.plan.itemName}
              </p>
              <h1>런시트</h1>
            </div>
            <button className="no-print" onClick={() => window.print()}>
              인쇄
            </button>
          </div>
          <dl className="sheet-meta">
            <div>
              <dt>관리계획서</dt>
              <dd>Rev. {data.plan.revision} · 승인</dd>
            </div>
            <div>
              <dt>라우팅</dt>
              <dd>
                {data.plan.routingCode} · Rev. {data.plan.routingRevision}
              </dd>
            </div>
          </dl>
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th scope="col">순번</th>
                  <th scope="col">공정 / 작업장</th>
                  <th scope="col">관리 항목</th>
                  <th scope="col">규격</th>
                  <th scope="col">측정 방법</th>
                </tr>
              </thead>
              <tbody>
                {data.steps.map((step) =>
                  step.points.length ? (
                    step.points.map((point, index) => (
                      <tr key={`${step.number}-${point.characteristic}`}>
                        {index === 0 && (
                          <>
                            <td rowSpan={step.points.length}>{step.number}</td>
                            <td rowSpan={step.points.length}>
                              {step.name}
                              <br />
                              <small>{step.workCenter}</small>
                            </td>
                          </>
                        )}
                        <td>
                          {point.name}
                          <br />
                          <small>{point.characteristic}</small>
                        </td>
                        <td>
                          {point.lower} ~ {point.upper} {point.unit}
                        </td>
                        <td>{point.method}</td>
                      </tr>
                    ))
                  ) : (
                    <tr key={step.number}>
                      <td>{step.number}</td>
                      <td>
                        {step.name}
                        <br />
                        <small>{step.workCenter}</small>
                      </td>
                      <td colSpan={3}>—</td>
                    </tr>
                  ),
                )}
              </tbody>
            </table>
          </div>
        </article>
      )}
    </>
  );
}
