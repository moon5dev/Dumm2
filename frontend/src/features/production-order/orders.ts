// 생산오더 API(/api/production-orders)의 응답 모양과 호출 함수.
export type ProductionOrder = {
  orderNo: string;
  productCode: string;
  productType: "CELL" | "MODULE" | "PACK";
  quantity: number;
  dueDate: string; // "2027-01-15"
  receivedAt: string; // ISO 8601 시각(UTC)
};

// TanStack Query는 Promise가 reject되면 오류 상태로 바꾼다. 그래서 2xx가 아니면 예외를 던진다.
export async function fetchProductionOrders(): Promise<ProductionOrder[]> {
  const response = await fetch("/api/production-orders", {
    signal: AbortSignal.timeout(5000),
  });
  if (!response.ok) {
    throw new Error(`생산오더 조회 실패: HTTP ${response.status}`);
  }
  return (await response.json()) as ProductionOrder[];
}
