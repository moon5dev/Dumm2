import { screen } from "@testing-library/react";
import { renderWithTheme } from "../../test/render";
import { afterEach, describe, expect, it, vi } from "vitest";
import { HealthStatus } from "./HealthStatus";

function respondWith(response: Response | Error) {
  const fetchMock =
    response instanceof Error
      ? vi.fn().mockRejectedValue(response)
      : vi.fn().mockResolvedValue(response);
  vi.stubGlobal("fetch", fetchMock);
}

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

describe("HealthStatus", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("shows server and DB as normal when health is UP", async () => {
    respondWith(
      json(200, { status: "UP", components: { db: { status: "UP" } } }),
    );

    renderWithTheme(<HealthStatus />);

    expect(await screen.findByText("서버: 정상")).toBeInTheDocument();
    expect(screen.getByText("DB: 정상")).toBeInTheDocument();
  });

  it("shows DB as disconnected when health is 503 DOWN", async () => {
    respondWith(
      json(503, { status: "DOWN", components: { db: { status: "DOWN" } } }),
    );

    renderWithTheme(<HealthStatus />);

    expect(await screen.findByText("서버: 정상")).toBeInTheDocument();
    expect(screen.getByText("DB: 연결 안 됨")).toBeInTheDocument();
  });

  it("shows server as unreachable when the request fails", async () => {
    respondWith(new TypeError("Failed to fetch"));

    renderWithTheme(<HealthStatus />);

    expect(await screen.findByText("서버: 응답 없음")).toBeInTheDocument();
    expect(screen.getByText("DB: 알 수 없음")).toBeInTheDocument();
  });

  it("shows server as unreachable when the proxy returns a non-JSON 502", async () => {
    respondWith(new Response("<html>502 Bad Gateway</html>", { status: 502 }));

    renderWithTheme(<HealthStatus />);

    expect(await screen.findByText("서버: 응답 없음")).toBeInTheDocument();
    expect(screen.getByText("DB: 알 수 없음")).toBeInTheDocument();
  });

  it("disables the recheck button while a check is in progress", async () => {
    // 응답을 붙잡아 두었다가 원하는 시점에 돌려준다.
    let respond!: (response: Response) => void;
    vi.stubGlobal(
      "fetch",
      vi.fn(() => new Promise<Response>((resolve) => (respond = resolve))),
    );

    renderWithTheme(<HealthStatus />);

    expect(screen.getByText("확인 중…")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "다시 확인" })).toBeDisabled();

    respond(json(200, { status: "UP", components: { db: { status: "UP" } } }));

    expect(await screen.findByText("서버: 정상")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "다시 확인" })).toBeEnabled();
  });
});
