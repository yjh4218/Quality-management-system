import { test, expect } from '@playwright/test';
import {
  LOCAL_BACKEND_URL,
  attachDiagnostics,
  getLocalCredentials,
  loginUI,
  openSidebarMenu,
  ensureLocalSeedData,
} from './helpers/qaHelpers.js';

test.describe('03. MDI Tab Switching Data Persistence', () => {
  test('switching across 4 tabs preserves period preset, filters, and rows without No Rows To Show', async ({ page }, testInfo) => {
    const { attach } = attachDiagnostics(page, testInfo);
    try {
      const { username, password } = getLocalCredentials();
      await loginUI(page, username, password);
      await ensureLocalSeedData(page, LOCAL_BACKEND_URL);

      // 1. Open 입고 품질 관리, set 1년 preset, search
      await openSidebarMenu(page, '입고 품질 관리');
      const inboundRows = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row');
      await inboundRows.first().waitFor({ state: 'visible', timeout: 15_000 });

      const yearBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /^1년$|^년$/ }).first();
      if (await yearBtn.isVisible().catch(() => false)) {
        await yearBtn.click();
        await page.waitForTimeout(150);
      }
      await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '조회' }).first().click();
      await page.waitForTimeout(600);
      const inboundCountBefore = await inboundRows.count();
      expect(inboundCountBefore).toBeGreaterThan(0);

      // 2. Open 제품코드 마스터, enter keyword and search
      await openSidebarMenu(page, '제품코드 마스터');
      await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 15_000 });
      const prodInput = page.locator('.tab-page-wrapper.tab-active input[placeholder*="품목"], .tab-page-wrapper.tab-active input[type="text"]').first();
      if (await prodInput.isVisible().catch(() => false)) {
        await prodInput.fill('PW-PROD-001');
      }
      const prodSearchBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '조회' }).first();
      if (await prodSearchBtn.isVisible().catch(() => false)) {
        await prodSearchBtn.click();
        await page.waitForTimeout(500);
      }

      // 3. Open 변경관리 and 공급업체
      await openSidebarMenu(page, '변경관리');
      await openSidebarMenu(page, '공급업체');

      // Verify hidden tabs have inert=true and aria-hidden="true"
      const inertState = await page.evaluate(() => {
        const hidden = Array.from(document.querySelectorAll('.tab-page-wrapper.tab-hidden'));
        return {
          hiddenCount: hidden.length,
          allInert: hidden.every((el) => el.inert === true && el.getAttribute('aria-hidden') === 'true'),
        };
      });
      expect(inertState.hiddenCount).toBeGreaterThanOrEqual(3);
      expect(inertState.allInert).toBe(true);

      // 4. Return to 입고 품질 관리 tab -> rows preserved & no No Rows To Show overlay
      await page.locator('.tab-item').filter({ hasText: '입고 품질 관리' }).first().click();
      await page.waitForTimeout(400);

      const inboundCountAfter = await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').count();
      const noRowsVisible = await page.locator('.tab-page-wrapper.tab-active .ag-overlay-no-rows-center:visible').count();
      expect(inboundCountAfter).toBe(inboundCountBefore);
      expect(noRowsVisible).toBe(0);

      // 5. Return to 제품코드 마스터 tab -> search keyword & rows preserved
      await page.locator('.tab-item').filter({ hasText: '제품코드 마스터' }).first().click();
      await page.waitForTimeout(400);
      const prodInputAfter = await page.locator('.tab-page-wrapper.tab-active input[placeholder*="품목"], .tab-page-wrapper.tab-active input[type="text"]').first().inputValue();
      const prodRowsAfter = await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').count();
      expect(prodInputAfter).toBe('PW-PROD-001');
      expect(prodRowsAfter).toBeGreaterThan(0);
    } finally {
      await attach();
    }
  });
});
