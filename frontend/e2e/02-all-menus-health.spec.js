import { test, expect } from '@playwright/test';
import {
  LOCAL_BACKEND_URL,
  attachDiagnostics,
  getLocalCredentials,
  loginUI,
  openSidebarMenu,
  ensureLocalSeedData,
} from './helpers/qaHelpers.js';

test.describe('02. All Sidebar Menus Health & Responsive Layout', () => {
  test('all visible sidebar menus load with 0 pageerror, 0 HTTP 400/500, 0 CORS errors', async ({ page }, testInfo) => {
    test.setTimeout(180_000);
    const { attach } = attachDiagnostics(page, testInfo);
    try {
    const pageErrors = [];
    const failedRequests = [];
    const badApiResponses = [];

    page.on('pageerror', (e) => pageErrors.push(String(e)));
    page.on('requestfailed', (req) => {
      if (req.url().includes('/api/')) {
        failedRequests.push({ url: req.url(), reason: req.failure()?.errorText });
      }
    });
    page.on('response', (res) => {
      const url = res.url();
      const status = res.status();
      if (url.includes('/api/') && (status === 400 || status === 401 || status === 403 || status >= 500)) {
        // Ignore expected optional product master 404 when inspecting non-master items
        if (!(status === 404 && url.includes('/api/products/master/'))) {
          badApiResponses.push({ url: url.replace(LOCAL_BACKEND_URL, ''), status });
        }
      }
    });

    const { username, password } = getLocalCredentials();
    await loginUI(page, username, password);
    await ensureLocalSeedData(page, LOCAL_BACKEND_URL);

    // Clear pre-login / seed transient events before scanning all menus
    pageErrors.length = 0;
    failedRequests.length = 0;
    badApiResponses.length = 0;

    // Expand all sidebar accordion groups
    const headers = page.locator('button.sidebar-group-header');
    const groupCount = await headers.count();
    for (let i = 0; i < groupCount; i++) {
      const h = headers.nth(i);
      if ((await h.locator('.arrow.open').count()) === 0) {
        await h.click();
        await page.waitForTimeout(100);
      }
    }

    const items = page.locator('.sidebar .sidebar-item:visible');
    const itemCount = await items.count();
    expect(itemCount).toBeGreaterThan(10);

    // Visit every registered menu item sequentially
    for (let i = 0; i < itemCount; i++) {
      const item = items.nth(i);
      await item.scrollIntoViewIfNeeded();
      await item.click();
      await page.waitForTimeout(350);
    }

    expect(pageErrors).toEqual([]);
    expect(failedRequests).toEqual([]);
    expect(badApiResponses).toEqual([]);

    // Verify floating bottom-right stack is removed (header buttons present)
    await expect(page.locator('.floating-actions-stack')).toHaveCount(0);
    await expect(page.locator('.tab-header-tools button').filter({ hasText: '개선 제안' }).first()).toBeVisible();
    await expect(page.locator('.tab-header-tools button').filter({ hasText: '가이드' }).first()).toBeVisible();

    // Responsive horizontal scroll check at 1024x768 & 390x844 on 입고 품질 관리
    await openSidebarMenu(page, '입고 품질 관리');
    await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 15_000 });

    for (const vp of [
      { width: 1366, height: 768 },
      { width: 1024, height: 768 },
      { width: 390, height: 844 },
    ]) {
      await page.setViewportSize(vp);
      await page.waitForTimeout(250);
      const scrollMetrics = await page.evaluate(() => {
        const hvp = document.querySelector('.tab-page-wrapper.tab-active .ag-body-horizontal-scroll-viewport');
        return hvp ? { scrollWidth: hvp.scrollWidth, clientWidth: hvp.clientWidth } : null;
      });
      expect(scrollMetrics).not.toBeNull();
      if (vp.width <= 1024) {
        expect(scrollMetrics.scrollWidth).toBeGreaterThan(scrollMetrics.clientWidth);
      }
    }
    } finally {
      await attach();
    }
  });
});
