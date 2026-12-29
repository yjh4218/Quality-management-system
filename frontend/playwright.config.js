import { defineConfig } from '@playwright/test';

const baseURL = process.env.QA_BASE_URL || 'http://localhost:4173';

export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  expect: {
    timeout: 12_000,
  },
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: [
    ['list'],
    ['html', { open: 'never', outputFolder: 'playwright-report' }],
    ['json', { outputFile: '../qa-reports/results.json' }],
    // CI에서 실패한 시험을 검사 결과 화면에 표시한다. 실계정을 쓰는 운영 스모크에서는 끈다.
    ...(process.env.CI && !process.env.QA_PASSWORD ? [['github']] : []),
  ],
  use: {
    baseURL,
    headless: true,
    viewport: { width: 1366, height: 768 },
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
    actionTimeout: 15_000,
    navigationTimeout: 20_000,
  },
  projects: [
    {
      name: 'local',
      testIgnore: /05-prod-readonly-smoke\.spec\.js/,
    },
    {
      name: 'prod',
      testMatch: /05-prod-readonly-smoke\.spec\.js/,
    },
  ],
});
