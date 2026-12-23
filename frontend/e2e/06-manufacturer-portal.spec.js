import { test, expect } from '@playwright/test';
import { getLocalCredentials, loginUI, openSidebarMenu } from './helpers/qaHelpers.js';
import { api, navigate, userCredentials } from './helpers/apiHelpers.js';

test.describe('06. 제조사 포털: 공유된 클레임 조회와 원인·대책 회신', () => {
  test('제조사는 자사에 공유된 클레임만 보고 회신을 저장할 수 있다', async ({ browser }) => {
    const stamp = Date.now().toString().slice(-7);
    const adminPage = await (await browser.newContext()).newPage();
    const { username, password } = getLocalCredentials();
    await loginUI(adminPage, username, password);

    const createClaim = (manufacturer, suffix) =>
      api(adminPage, 'POST', '/api/claims', {
        itemCode: `QA-PORTAL-${suffix}-${stamp}`,
        productName: `포털 검증 ${suffix} ${stamp}`,
        manufacturer,
        country: 'KR',
        receiptDate: new Date().toLocaleDateString('sv-SE'),
        complaintCategory: '용기',
        claimContent: 'E2E 포털 시나리오',
        sharedWithManufacturer: true,
      });
    const own = await createClaim('한국콜마', 'OWN');
    const other = await createClaim('코스맥스', 'OTHER');

    const page = await (await browser.newContext({ viewport: { width: 1600, height: 900 } })).newPage();
    const vendor = userCredentials('ko');
    await loginUI(page, vendor.username, vendor.password);
    await expect(page.locator('.sidebar')).not.toContainText('시스템 관리');

    await openSidebarMenu(page, '클레임 조회');
    const tab = page.locator('.tab-page-wrapper.tab-active');
    const ownCell = tab.locator('.ag-row [col-id="claimNumber"]').filter({ hasText: own.claimNumber });
    await expect(ownCell).toBeVisible();
    await expect(tab.getByText(other.claimNumber)).toHaveCount(0);

    await ownCell.dblclick();
    const drawer = page.locator('.drawer-overlay');
    await drawer.locator('textarea[name="mfrRootCauseAnalysis"]').fill(`원인 분석 ${stamp}`);
    await drawer.locator('textarea[name="mfrPreventativeAction"]').fill(`재발방지 대책 ${stamp}`);
    const saved = page.waitForResponse((r) => r.url().includes(`/api/claims/${own.id}`) && r.request().method() !== 'GET');
    await drawer.locator('button').filter({ hasText: '저장하기' }).click();
    await page.locator('.save-confirm-modal-overlay button').last().click();
    expect((await saved).status()).toBe(200);

    const stored = await api(adminPage, 'GET', `/api/claims/${own.id}`);
    expect(stored.mfrRootCauseAnalysis).toBe(`원인 분석 ${stamp}`);
    expect(stored.mfrPreventativeAction).toBe(`재발방지 대책 ${stamp}`);
    expect(other.id).toBeTruthy();
  });

  test('제조사에게 사내 화면 이동은 열리지 않는다', async ({ page }) => {
    const vendor = userCredentials('ko');
    await loginUI(page, vendor.username, vendor.password);
    await navigate(page, 'claims');
    const tabs = await page.locator('.tab-item').count();
    for (const key of ['users', 'approvals', 'products']) {
      await page.evaluate((k) => window.__QMS_NAVIGATE__(k), key);
    }
    await expect(page.locator('.tab-item')).toHaveCount(tabs);
  });
});
