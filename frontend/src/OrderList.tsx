import { useQuery } from "@tanstack/react-query";
import { fetchProductionOrders } from "./orders";

// 수신 시각을 한국 시간으로 보여 준다. 예: 2026. 12. 8. 오후 9:02:24
const receivedAtFormat = new Intl.DateTimeFormat("ko-KR", {
  dateStyle: "medium",
  timeStyle: "medium",
  timeZone: "Asia/Seoul",
});

export function OrderList() {
  const { data, isError, isFetching, refetch } = useQuery({
    queryKey: ["production-orders"],
    queryFn: fetchProductionOrders,
    retry: false,
  });

  return (
    <section aria-labelledby="orders">
      <header>
        <h2 id="orders">생산오더</h2>
        <button
          type="button"
          onClick={() => void refetch()}
          disabled={isFetching}
        >
          {isFetching ? "조회 중…" : "새로고침"}
        </button>
      </header>
      {isError && (
        <p role="alert">
          {data
            ? "새로고침에 실패했습니다. 마지막 조회 결과를 표시합니다."
            : "생산오더를 불러오지 못했습니다."}
        </p>
      )}
      {data === undefined ? null : data.length === 0 ? (
        <p>받은 생산오더가 없습니다.</p>
      ) : (
        <div className="order-table">
          <table aria-labelledby="orders">
            <thead>
              <tr>
                <th>오더번호</th>
                <th>제품</th>
                <th>수량</th>
                <th>납기</th>
                <th>수신 시각 (한국)</th>
              </tr>
            </thead>
            <tbody>
              {data.map((order) => (
                <tr key={order.orderNo}>
                  <td>{order.orderNo}</td>
                  <td>{order.productCode}</td>
                  <td>{order.quantity.toLocaleString("ko-KR")}</td>
                  <td>{order.dueDate}</td>
                  <td>{receivedAtFormat.format(new Date(order.receivedAt))}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
