import { test, expect } from '@playwright/test';
import {
  LOCAL_BACKEND_URL,
  attachDiagnostics,
  getLocalCredentials,
  loginUI,
  ensureLocalSeedData,
} from './helpers/qaHelpers.js';

test.describe('01. Auth, Session Persistence, Signup & Security Isolation', () => {
  test('unauthenticated /uploads and /api/manufacturers are blocked with 401', async ({ request }) => {
    const mfrRes = await request.get(`${LOCAL_BACKEND_URL}/api/manufacturers`);
    expect(mfrRes.status()).toBe(401);

    const uploadRes = await request.get(`${LOCAL_BACKEND_URL}/uploads/nonexistent-qa-test.png`);
    expect(uploadRes.status()).toBe(401);
  });

  test('signup modal opens on login page, loads HQ depts, and verifies manufacturer code without leaking list', async ({ page }, testInfo) => {
    const { attach } = attachDiagnostics(page, testInfo);
    try {
    const pageErrors = [];
    page.on('pageerror', (e) => pageErrors.push(String(e)));

    await page.goto('/', { waitUntil: 'networkidle' });
    await page.locator('button').filter({ hasText: '회원가입하기' }).first().click();

    const modal = page.locator('body > .modal-overlay .modal-content');
    await expect(modal).toBeVisible();

    // HQ departments auto-loaded
    await expect.poll(async () => modal.locator('select option').count()).toBeGreaterThan(1);

    // Switch to manufacturer -> no company dropdown list exposed, code verification works
    await modal.locator('button').filter({ hasText: '협력 제조사' }).first().click();
    await expect(modal.locator('select option', { hasText: '한국콜마' })).toHaveCount(0);

    await modal.locator('input[placeholder*="식별코드"]').first().fill('INVALID-QA-CODE');
    await modal.locator('button').filter({ hasText: /^확인$/ }).first().click();
    await expect(modal).toContainText('유효하지 않은 회사 식별코드');

    await modal.locator('button').filter({ hasText: '닫기' }).first().click();
    await expect(modal).toBeHidden();
    expect(pageErrors).toEqual([]);
    } finally {
      await attach();
    }
  });

  test('incognito login persists across F5 reload and seeds manufacturer isolation check', async ({ browser }) => {
    const context = await browser.newContext();
    const page = await context.newPage();
    const { username, password } = getLocalCredentials();

    await loginUI(page, username, password);
    await ensureLocalSeedData(page, LOCAL_BACKEND_URL);

    // Verify valid manufacturer code using seeded MFR-KOLMAR
    await page.reload({ waitUntil: 'networkidle' });
    await expect(page.locator('.sidebar')).toBeVisible({ timeout: 15_000 });

    const verifyOk = await page.evaluate(async (base) => {
      const res = await fetch(`${base}/api/auth/verify-company`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ type: 'MANUFACTURER', companyCode: 'MFR-KOLMAR' }),
      });
      const json = await res.json().catch(() => ({}));
      return { status: res.status, companyName: json?.data?.companyName };
    }, LOCAL_BACKEND_URL);

    expect(verifyOk.status).toBe(200);
    expect(verifyOk.companyName).toBe('한국콜마');
    await context.close();
  });
});
