import { expect } from '@playwright/test';
import { LOCAL_BACKEND_URL } from './qaHelpers.js';

// 로그인한 페이지의 세션으로 API를 호출한다. 변경 요청에 필요한 Origin·CSRF 헤더를 붙인다.
export async function api(page, method, url, data) {
  const xsrf = (await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')?.value;
  const res = await page.request.fetch(`${LOCAL_BACKEND_URL}${url}`, {
    method,
    data,
    headers: {
      Origin: new URL(page.url()).origin,
      ...(xsrf ? { 'X-XSRF-TOKEN': decodeURIComponent(xsrf) } : {}),
    },
  });
  expect(res.ok(), `${method} ${url} -> ${res.status()}`).toBe(true);
  return res.json();
}

export function userCredentials(username) {
  const password = process.env.QA_USER_PASSWORD;
  if (!password) throw new Error('환경변수 QA_USER_PASSWORD가 필요합니다. e2e/run-e2e.mjs로 실행하세요.');
  return { username, password };
}

export const navigate = async (page, key) => {
  await page.evaluate((k) => window.__QMS_NAVIGATE__(k), key);
  await page.locator('.tab-page-wrapper.tab-active').locator('h1, h2, h3, table, .ag-root').first().waitFor();
};
