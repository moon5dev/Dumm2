import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import { renderWithTheme } from "../../test/render";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { OrderList } from "./OrderList";

function renderOrderList() {
  const queryClient = new QueryClient();
  renderWithTheme(
    <QueryClientProvider client={queryClient}>
      <OrderList />
    </QueryClientProvider>,
  );
}

function respondWith(status: number, body: unknown) {
  vi.stubGlobal(
    "fetch",
    vi.fn().mockResolvedValue(
      new Response(JSON.stringify(body), {
        status,
        headers: { "Content-Type": "application/json" },
      }),
    ),
  );
}

describe("OrderList", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("shows received orders in a table", async () => {
    respondWith(200, [
      {
        orderNo: "PO-1001",
        productCode: "D2-P60",
        productType: "CELL",
        quantity: 1200,
        dueDate: "2027-01-15",
        receivedAt: "2026-12-08T12:02:24Z",
      },
    ]);

    renderOrderList();

    expect(await screen.findByText("PO-1001")).toBeInTheDocument();
    expect(screen.getByText("D2-P60")).toBeInTheDocument();
    expect(screen.getByText("1,200")).toBeInTheDocument();
    expect(screen.getByText("2027-01-15")).toBeInTheDocument();
  });

  it("says there are no orders when the list is empty", async () => {
    respondWith(200, []);

    renderOrderList();

    expect(
      await screen.findByText("받은 생산오더가 없습니다."),
    ).toBeInTheDocument();
  });

  it("shows an error when the server returns 500", async () => {
    respondWith(500, { title: "Internal Server Error" });

    renderOrderList();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "생산오더를 불러오지 못했습니다.",
    );
  });

  it("keeps the last orders on refresh failure and shows new arrivals after retry", async () => {
    const user = userEvent.setup();
    const order = {
      orderNo: "PO-1001",
      productCode: "D2-P60",
      productType: "CELL",
      quantity: 1200,
      dueDate: "2027-01-15",
      receivedAt: "2026-12-08T12:02:24Z",
    };
    respondWith(200, [order]);
    renderOrderList();
    await screen.findByText(order.orderNo);

    respondWith(503, {});
    await user.click(screen.getByRole("button", { name: "새로고침" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "마지막 조회 결과",
    );
    expect(screen.getByText(order.orderNo)).toBeInTheDocument();

    respondWith(200, [{ ...order, orderNo: "PO-1002" }, order]);
    await user.click(screen.getByRole("button", { name: "새로고침" }));
    expect(await screen.findByText("PO-1002")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});
