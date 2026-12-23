import { defineConfig } from 'vitest/config';

// e2e/ 의 Playwright 파일은 제외하고 unit/ 만 돌린다.
export default defineConfig({
  test: { include: ['unit/**/*.test.js'], environment: 'node' },
});
