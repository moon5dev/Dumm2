import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach } from "vitest";

// jsdom에는 MantineProvider가 색상 모드 확인에 쓰는 matchMedia가 없다.
Object.defineProperty(window, "matchMedia", {
  configurable: true,
  value: (media: string) =>
    Object.assign(new EventTarget(), { media, matches: false }),
});

afterEach(() => {
  cleanup();
});
