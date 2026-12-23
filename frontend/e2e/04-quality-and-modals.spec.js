import { test, expect } from '@playwright/test';
import {
  LOCAL_BACKEND_URL,
  attachDiagnostics,
  getLocalCredentials,
  loginUI,
  openSidebarMenu,
  ensureLocalSeedData,
} from './helpers/qaHelpers.js';

test.describe('04. Quality Dropdown Alignment, COA Staging, Role Modal & Packaging 409', () => {
  test('role modal renders inside viewport via Portal at 1366x768 and 1024x768', async ({ page }) => {
    const { username, password } = getLocalCredentials();
    await loginUI(page, username, password);

    await openSidebarMenu(page, '권한 관리');
    await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규' }).first().click();

    const drawer = page.locator('body > .drawer-overlay .drawer');
    await expect(drawer).toBeVisible();
    const box1366 = await drawer.boundingBox();
    expect(box1366.x).toBeGreaterThanOrEqual(0);
    expect(box1366.x + box1366.width).toBeLessThanOrEqual(1366);

    await page.setViewportSize({ width: 1024, height: 768 });
    await page.waitForTimeout(200);
    const box1024 = await drawer.boundingBox();
    expect(box1024.x).toBeGreaterThanOrEqual(0);
    expect(box1024.x + box1024.width).toBeLessThanOrEqual(1024);

    await drawer.locator('button').filter({ hasText: '닫기' }).first().click();
  });

  test('inbound dropdown aligns within 20px, height delta <= 10px, COA upload stages yellow & clears on save', async ({ page }, testInfo) => {
    const { attach } = attachDiagnostics(page, testInfo);
    try {
    const { username, password } = getLocalCredentials();
    await loginUI(page, username, password);
    const seed = await ensureLocalSeedData(page, LOCAL_BACKEND_URL);

    await openSidebarMenu(page, '입고 품질 관리');
    await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 15_000 });

    const gridContainer = page.locator('.tab-page-wrapper.tab-active .ag-theme-alpine').first();
    const heightBefore = (await gridContainer.boundingBox()).height;

    const stageCell = page.locator('.tab-page-wrapper.tab-active .ag-row[row-index="0"] [col-id="inboundInspectionStatus"]').first();
    // 그리드가 열 너비를 잡기 전에 준 가로 스크롤은 무시되고, 화면 밖 열은 DOM에 없으므로 나타날 때까지 다시 스크롤한다.
    await expect(async () => {
      await page.evaluate(() => {
        const hvp = document.querySelector('.tab-page-wrapper.tab-active .ag-body-horizontal-scroll-viewport');
        if (hvp) hvp.scrollLeft = 450;
      });
      await expect(stageCell).toBeVisible({ timeout: 1000 });
    }).toPass({ timeout: 15_000 });
    await page.waitForTimeout(250);
    const initialStageText = (await stageCell.innerText()).trim();
    const targetStageText = initialStageText.includes('검사 중') ? '검사 완료' : '검사 중';
    const cellBox = await stageCell.boundingBox();
    await stageCell.dblclick();
    await page.waitForTimeout(250);

    // 편집 가능한 셀 더블클릭 시 상세 드로어가 잘못 열리지 않아야 함
    await expect(page.locator('.drawer-overlay')).toHaveCount(0);

    const dropdown = page.locator('body > .portal-select-backdrop .portal-select-dropdown').first();
    await expect(dropdown).toBeVisible();
    const dropdownBox = await dropdown.boundingBox();
    const heightDuring = (await gridContainer.boundingBox()).height;

    expect(Math.abs(dropdownBox.x - cellBox.x)).toBeLessThanOrEqual(20);
    expect(Math.abs(heightDuring - heightBefore)).toBeLessThanOrEqual(10);

    await dropdown.locator('.portal-select-option').filter({ hasText: targetStageText }).first().click();
    await page.waitForTimeout(250);

    await expect(stageCell).toContainText(targetStageText);
    await expect(page.locator('.tab-page-wrapper.tab-active .ag-row[row-index="0"].row-dirty-yellow').first()).toBeVisible();

    // COA Upload -> 200 OK & yellow dirty row + banner -> save clears
    await page.evaluate(() => {
      const hvp = document.querySelector('.tab-page-wrapper.tab-active .ag-body-horizontal-scroll-viewport');
      if (hvp) hvp.scrollLeft = 1400;
    });
    await page.waitForTimeout(250);

    const coaInput = page.locator('.tab-page-wrapper.tab-active .coa-upload-pill input[type="file"]').first();
    const uploadPromise = page.waitForResponse((r) => r.url().includes('/api/quality/inbound/upload-coa'));
    await coaInput.setInputFiles({
      name: 'qa-coa-test.pdf',
      mimeType: 'application/pdf',
      buffer: Buffer.from('%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF'),
    });
    const uploadRes = await uploadPromise;
    expect(uploadRes.status()).toBe(200);
    await page.waitForTimeout(300);

    await expect(page.locator('.tab-page-wrapper.tab-active .ag-row.row-dirty-yellow').first()).toBeVisible();
    await expect(page.locator('.tab-page-wrapper.tab-active').filter({ hasText: '상단 [저장] 버튼을 눌러야 최종 반영됩니다' })).toBeVisible();

    const saveBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /저장/ }).first();
    const batchPromise = page.waitForResponse((r) => r.url().includes('/api/quality/inbound/batch'));
    await saveBtn.click();
    await page.waitForTimeout(250);
    const confirmBtn = page.locator('body .modal-overlay button, body .drawer-overlay button, body [role="dialog"] button').filter({ hasText: /저장|확인|Save/ }).first();
    if (await confirmBtn.isVisible().catch(() => false)) {
      await confirmBtn.click();
    }
    const batchRes = await batchPromise;
    expect(batchRes.status()).toBe(200);
    await page.waitForTimeout(400);
    expect(await page.locator('.tab-page-wrapper.tab-active .ag-row.row-dirty-yellow').count()).toBe(0);

    // 새로고침 후 DB 반영 유지 확인
    await page.reload({ waitUntil: 'networkidle' });
    await openSidebarMenu(page, '입고 품질 관리');
    await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 15_000 });
    await page.evaluate(() => {
      const hvp = document.querySelector('.tab-page-wrapper.tab-active .ag-body-horizontal-scroll-viewport');
      if (hvp) hvp.scrollLeft = 450;
    });
    await page.waitForTimeout(250);
    await expect(page.locator('.tab-page-wrapper.tab-active .ag-row[row-index="0"] [col-id="inboundInspectionStatus"]').first()).toContainText(targetStageText);

    // Packaging spec consecutive save + Excel export without 409 conflict
    if (seed.productId) {
      const pkgCheck = await page.evaluate(async ({ base, productId }) => {
        const xsrfMatch = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/);
        const xsrf = xsrfMatch ? decodeURIComponent(xsrfMatch[1]) : '';
        const headers = { 'Content-Type': 'application/json', ...(xsrf ? { 'X-XSRF-TOKEN': xsrf } : {}) };
        const payload = {
          spec: { product: { id: productId }, outboxQty: 40, palletTierQty: 10, palletTierCount: 4 },
          components: [{ bomCode: 'BOM-QA-01', componentName: '단상자', quantity: 1 }],
          revisions: [{ revisionNo: 1, content: 'QA 테스트' }],
        };
        const r1 = await fetch(`${base}/api/packaging-specs/save-full`, { method: 'POST', credentials: 'include', headers, body: JSON.stringify(payload) });
        if (!r1.ok) return { step: 'save1', status: r1.status };
        const dto = await r1.json();
        dto.spec.product = { id: productId };
        dto.components[0].componentName = '단상자 수정';
        const r2 = await fetch(`${base}/api/packaging-specs/save-full`, { method: 'POST', credentials: 'include', headers, body: JSON.stringify(dto) });
        const exp = await fetch(`${base}/api/packaging-specs/export-excel/${productId}`, { credentials: 'include' });
        return { save1: r1.status, save2: r2.status, exportStatus: exp.status };
      }, { base: LOCAL_BACKEND_URL, productId: seed.productId });

      expect(pkgCheck.save1).toBe(200);
      expect(pkgCheck.save2).toBe(200);
      expect(pkgCheck.exportStatus).toBe(200);
    }
    } finally {
      await attach();
    }
  });
});
