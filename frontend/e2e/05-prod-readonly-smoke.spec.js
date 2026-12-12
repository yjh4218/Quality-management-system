import { test, expect } from '@playwright/test';
import { attachDiagnostics, loginUI, openSidebarMenu } from './helpers/qaHelpers.js';

const PROD_USERNAME = process.env.QA_USERNAME;
const PROD_PASSWORD = process.env.QA_PASSWORD;

const READONLY_MENUS = [
  '공급업체',
  '변경관리',
  '입고 품질 관리',
  '제품코드 마스터',
  '신제품 생산감리',
  '클레임',
  '결재 대기함',
  '성적서 요청 이력',
  '부적합품',
  'CAPA',
  '시설·교정',
  '교육',
  '내부심사',
  '통제문서',
  'API 문서',
];

test.describe('05. Production Read-Only Smoke (Incognito + Same-Origin Proxy)', () => {
  test.skip(!PROD_USERNAME || !PROD_PASSWORD, 'QA_USERNAME and QA_PASSWORD must be set for prod smoke');

  test('login, session persist on F5, same-origin proxy API 200s, 15 menus, role modal & dropdown alignment (Read-Only)', async ({ browser }, testInfo) => {
    test.setTimeout(180_000);
    const context = await browser.newContext({ viewport: { width: 1366, height: 768 } });
    const page = await context.newPage();
    const { attach } = attachDiagnostics(page, testInfo);
    try {

    const pageErrors = [];
    const directHfRequests = [];
    const badApiResponses = [];
    const corsFailures = [];

    page.on('pageerror', (e) => pageErrors.push(String(e)));
    page.on('request', (req) => {
      if (req.url().includes('hf.space') && req.url().includes('/api/')) {
        directHfRequests.push(req.url());
      }
    });
    page.on('requestfailed', (req) => {
      if (req.url().includes('/api/')) {
        corsFailures.push({ url: req.url(), error: req.failure()?.errorText });
      }
    });
    page.on('response', (res) => {
      const url = res.url();
      if (url.includes('/api/') && res.status() >= 400) {
        if (!(res.status() === 404 && url.includes('/api/products/master/'))) {
          badApiResponses.push({ url, status: res.status() });
        }
      }
    });

    await loginUI(page, PROD_USERNAME, PROD_PASSWORD);

    // F5 session persistence
    await page.reload({ waitUntil: 'networkidle' });
    await expect(page.locator('.sidebar')).toBeVisible({ timeout: 15_000 });

    // Read-only traversal across 15 core screens
    for (const label of READONLY_MENUS) {
      await openSidebarMenu(page, label).catch(() => {});
      await page.waitForTimeout(350);
    }

    // Role modal bounds check (open and close without saving)
    await openSidebarMenu(page, '권한 관리');
    const newRoleBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규' }).first();
    if (await newRoleBtn.isVisible().catch(() => false)) {
      await newRoleBtn.click();
      const drawer = page.locator('body > .drawer-overlay .drawer');
      await expect(drawer).toBeVisible();
      const box = await drawer.boundingBox();
      expect(box.x).toBeGreaterThanOrEqual(0);
      expect(box.x + box.width).toBeLessThanOrEqual(1366);
      await drawer.locator('button').filter({ hasText: '닫기' }).first().click();
    }

    // Quality dropdown alignment check (open and press Escape without saving)
    await openSidebarMenu(page, '입고 품질 관리');
    const firstRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
    if (await firstRow.isVisible().catch(() => false)) {
      await page.evaluate(() => {
        const hvp = document.querySelector('.tab-page-wrapper.tab-active .ag-body-horizontal-scroll-viewport');
        if (hvp) hvp.scrollLeft = 450;
      });
      await page.waitForTimeout(250);
      const stageCell = page.locator('.tab-page-wrapper.tab-active .ag-row[row-index="0"] [col-id="inboundInspectionStatus"]').first();
      if (await stageCell.isVisible().catch(() => false)) {
        const cellBox = await stageCell.boundingBox();
        await stageCell.dblclick();
        await page.waitForTimeout(250);
        const dropdown = page.locator('body > .portal-select-backdrop .portal-select-dropdown').first();
        if (await dropdown.isVisible().catch(() => false)) {
          const dropBox = await dropdown.boundingBox();
          expect(Math.abs(dropBox.x - cellBox.x)).toBeLessThanOrEqual(20);
          await page.keyboard.press('Escape');
        }
      }
    }

    expect(directHfRequests).toEqual([]);
    expect(corsFailures).toEqual([]);
    expect(badApiResponses).toEqual([]);
    expect(pageErrors).toEqual([]);

    await context.close();
    } finally {
      await attach();
    }
  });
});
