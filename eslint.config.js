// 저장소 전체의 JS·TS 린트 규칙이다. 저장소 루트에서 `npm run lint`로 실행한다.
// 줄바꿈·따옴표 같은 모양은 Prettier가 맡고, 여기서는 버그가 되기 쉬운 코드만 잡는다.
import js from '@eslint/js';
import { defineConfig, globalIgnores } from 'eslint/config';
import reactHooks from 'eslint-plugin-react-hooks';
import globals from 'globals';
import tseslint from 'typescript-eslint';

export default defineConfig([
  globalIgnores(['**/dist/', '**/build/']),
  js.configs.recommended,
  {
    // 화면 코드. 타입 정보를 쓰는 규칙(처리하지 않은 Promise 등)과 React Hook 규칙을 켠다.
    files: ['frontend/**/*.{ts,tsx}'],
    extends: [tseslint.configs.recommendedTypeChecked, reactHooks.configs.flat.recommended],
    languageOptions: {
      globals: globals.browser,
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
    },
    rules: {
      // React Compiler가 자동 메모이제이션을 건너뛴다는 안내다. Dumm2는 React Compiler를 쓰지 않으므로 끈다.
      // 컴파일러를 도입할 때 다시 켜고 TanStack Table을 쓰는 컴포넌트를 확인한다.
      'react-hooks/incompatible-library': 'off',
    },
  },
  {
    // Node.js로 실행하는 스크립트(ERP 전송 경로, 이 설정 파일).
    files: ['integration/**/*.mjs', '*.js'],
    languageOptions: { globals: globals.node },
  },
  {
    // k6 부하 시험 스크립트. k6가 넣어 주는 전역 변수만 허용한다.
    files: ['performance/**/*.js'],
    languageOptions: {
      globals: { __ENV: 'readonly', __VU: 'readonly', __ITER: 'readonly' },
    },
  },
]);
