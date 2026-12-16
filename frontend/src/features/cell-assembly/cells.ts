export type Lots = {
  cathodeLot: string;
  anodeLot: string;
  separatorLot: string;
};
export type Cell = Lots & {
  cellId: string;
  orderNo: string;
  stackerCode: string;
  assembledAt: string;
};

export async function fetchCells(orderNo: string): Promise<Cell[]> {
  const response = await fetch(
    "/api/cells?" + new URLSearchParams({ orderNo }).toString(),
    { signal: AbortSignal.timeout(5000) },
  );
  if (!response.ok) throw new Error("셀 이력을 불러오지 못했습니다.");
  return response.json() as Promise<Cell[]>;
}

export type Stacker = {
  code: string;
  revision: number;
  cathodeLot: string | null;
  anodeLot: string | null;
  separatorLot: string | null;
};

export type Slot = "CATHODE" | "ANODE" | "SEPARATOR";

export async function fetchStackers(): Promise<Stacker[]> {
  const response = await fetch("/api/stackers", {
    signal: AbortSignal.timeout(5000),
  });
  if (!response.ok) throw new Error("적층기 장착 상태를 불러오지 못했습니다.");
  return response.json() as Promise<Stacker[]>;
}

export class RequestError extends Error {
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

async function send<T>(
  url: string,
  method: "POST" | "PUT",
  request: object,
): Promise<T> {
  const response = await fetch(url, {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(request),
    signal: AbortSignal.timeout(10000),
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as {
      detail?: string;
    } | null;
    throw new RequestError(
      problem?.detail ?? "요청을 처리하지 못했습니다.",
      response.status,
    );
  }
  return response.json() as Promise<T>;
}

export function mountMaterial({
  stackerCode,
  ...request
}: {
  stackerCode: string;
  slot: Slot;
  lot: string;
  revision: number;
}) {
  return send<Stacker>(
    "/api/stackers/" + encodeURIComponent(stackerCode) + "/materials",
    "PUT",
    request,
  );
}

export function assembleCell(
  request: Lots & { orderNo: string; stackerCode: string; requestId: string },
) {
  return send<Cell>("/api/cells", "POST", request);
}
