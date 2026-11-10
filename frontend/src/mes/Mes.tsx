import { useQuery } from '../api';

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
type Point = { name: string; lower: number; upper: number; unit: string; method: string };
type Step = { number: number; name: string; workCenter: string; points: Point[] };
type Sheet = { plan: Plan; steps: Step[] };

export function MesOverview() {
  const { data, error } = useQuery<Plan[]>(PLANS);

  return (
    <>
      <div className="page-heading">
        <div><p className="eyebrow">MANUFACTURING PATTERNS</p><h1>mini-MES</h1><p className="muted">두 품목이 같은 라우팅을 쓰면서도 관리 기준을 다르게 가질 수 있어요.</p></div>
        <a className="button" href="#/mes/orders">작업지시·실적</a>
      </div>
      <section className="panel stack">
        <h2>품목별 관리계획서</h2>
        {error && <p className="error" role="alert">{error}</p>}
        {!data && !error && <p role="status">관리계획서를 불러오는 중입니다.</p>}
        {data && (
          <div className="table-scroll">
            <table>
              <thead><tr><th scope="col">품목</th><th scope="col">계획 리비전</th><th scope="col">라우팅</th><th scope="col">상태</th><th scope="col">런시트</th></tr></thead>
              <tbody>{data.map((plan) => (
                <tr key={plan.id}>
                  <td><strong>{plan.itemCode}</strong><br /><small>{plan.itemName}</small></td>
                  <td>Rev. {plan.revision}</td>
                  <td>{plan.routingCode} · Rev. {plan.routingRevision}</td>
                  <td><span className={`badge ${plan.status.toLowerCase()}`}>{plan.status === 'APPROVED' ? '승인' : '초안'}</span></td>
                  <td>{plan.status === 'APPROVED' ? <a href={`#/mes/${plan.id}`}>런시트 보기</a> : <small>승인 대기</small>}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}

export function RunSheet({ id }: { id: string }) {
  const { data, error } = useQuery<Sheet>(`${PLANS}/${id}/run-sheet`);

  return (
    <>
      <a className="back no-print" href="#/mes">← 관리계획서</a>
      {error && <p className="error" role="alert">{error}</p>}
      {!data && !error && <p role="status">런시트를 불러오는 중입니다.</p>}
      {data && (
        <article className="panel run-sheet stack">
          <div className="page-heading">
            <div><p className="eyebrow">{data.plan.itemCode} · {data.plan.itemName}</p><h1>런시트</h1></div>
            <button className="no-print" onClick={() => window.print()}>인쇄</button>
          </div>
          <dl className="sheet-meta">
            <div><dt>관리계획서</dt><dd>Rev. {data.plan.revision} · 승인</dd></div>
            <div><dt>라우팅</dt><dd>{data.plan.routingCode} · Rev. {data.plan.routingRevision}</dd></div>
          </dl>
          <div className="table-scroll">
            <table>
              <thead><tr><th scope="col">순번</th><th scope="col">공정 / 작업장</th><th scope="col">관리 항목</th><th scope="col">규격</th><th scope="col">측정 방법</th></tr></thead>
              <tbody>{data.steps.map((step) => step.points.length ? (
                step.points.map((point, index) => (
                  <tr key={`${step.number}-${point.name}`}>
                    {index === 0 && <>
                      <td rowSpan={step.points.length}>{step.number}</td>
                      <td rowSpan={step.points.length}>{step.name}<br /><small>{step.workCenter}</small></td>
                    </>}
                    <td>{point.name}</td><td>{point.lower} ~ {point.upper} {point.unit}</td><td>{point.method}</td>
                  </tr>
                ))
              ) : (
                <tr key={step.number}>
                  <td>{step.number}</td><td>{step.name}<br /><small>{step.workCenter}</small></td>
                  <td colSpan={3}>—</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        </article>
      )}
    </>
  );
}
