// 프론트 린트 규칙. `npm run lint`로 실행한다.
// 줄바꿈과 따옴표 같은 모양은 Prettier가 맡고, 여기서는 버그가 되기 쉬운 코드만 잡는다.
import js from "@eslint/js";
import { defineConfig, globalIgnores } from "eslint/config";
import reactHooks from "eslint-plugin-react-hooks";
import globals from "globals";
import tseslint from "typescript-eslint";

export default defineConfig([
  globalIgnores(["dist/"]),
  js.configs.recommended,
  {
    // 타입 정보를 쓰는 규칙(처리하지 않은 Promise, any 전파 등)과 React Hook 규칙(의존 배열 등)을 켠다.
    files: ["**/*.{ts,tsx}"],
    extends: [
      tseslint.configs.recommendedTypeChecked,
      reactHooks.configs.flat.recommended,
    ],
    languageOptions: {
      globals: globals.browser,
      parserOptions: {
        projectService: true,
        tsconfigRootDir: import.meta.dirname,
      },
    },
  },
  {
    // 이 설정 파일처럼 Node로 실행하는 JS.
    files: ["*.js"],
    languageOptions: { globals: globals.node },
  },
]);
