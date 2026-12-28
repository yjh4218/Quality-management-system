import { test, expect } from '@playwright/test';
import { getLocalCredentials, loginUI, openSidebarMenu } from './helpers/qaHelpers.js';
import { api } from './helpers/apiHelpers.js';

test.describe('12. 클레임 상태: 자동 판정·직접 변경·종결 취소', () => {
  test('화면에서 저장하면 규칙대로 상태가 바뀐다', async ({ page }) => {
    const stamp = Date.now().toString().slice(-7);
    const { username, password } = getLocalCredentials();
    await page.setViewportSize({ width: 1600, height: 900 });
    await loginUI(page, username, password);

    const claim = await api(page, 'POST', '/api/claims', {
      itemCode: `QA-STATUS-${stamp}`,
      productName: `상태 검증 ${stamp}`,
      manufacturer: '한국콜마',
      country: 'KR',
      receiptDate: new Date().toLocaleDateString('sv-SE'),
      claimContent: 'E2E 상태 시나리오',
    });
    expect(claim.mfrStatus).toBe('1. 접수');

    const messages = [];
    page.on('dialog', async (dialog) => {
      messages.push(dialog.message());
      await dialog.accept();
    });

    await openSidebarMenu(page, '클레임 조회');
    const tab = page.locator('.tab-page-wrapper.tab-active');
    const cell = tab.locator('.ag-row [col-id="claimNumber"]').filter({ hasText: claim.claimNumber });
    const drawer = page.locator('.drawer-overlay');
    const quality = drawer.locator('select[name="qualityStatus"]');

    const save = async () => {
      const saved = page.waitForResponse((r) => r.url().endsWith(`/api/claims/${claim.id}`) && r.request().method() === 'PUT');
      await drawer.locator('button').filter({ hasText: '저장하기' }).click();
      await page.locator('.save-confirm-modal-overlay button').last().click();
      expect((await saved).status()).toBe(200);
      await expect(drawer).toHaveCount(0);
      return api(page, 'GET', `/api/claims/${claim.id}`);
    };
    const open = async () => {
      await cell.dblclick();
      await expect(quality).toBeVisible();
    };

    // 수령일자를 채웠다가 비우면 지워지고 이전 단계로 돌아간다
    await open();
    await drawer.locator('select[name="qualityReceivedReturnedProduct"]').selectOption('수령');
    await drawer.locator('input[name="qualityReceivedDate"]').fill('2026-03-01');
    let stored = await save();
    expect(stored.qualityStatus).toBe('1. 클레임 접수');

    await open();
    await drawer.locator('input[name="qualityReceivedDate"]').fill('');
    stored = await save();
    expect(stored.qualityReceivedDate).toBeFalsy();
    expect(stored.qualityStatus).toBe('0. 접수');

    // 항목을 채우면 자동 판정하고 안내한다
    await open();
    await drawer.locator('textarea[name="preventativeAction"]').fill('대책');
    stored = await save();
    expect(stored.qualityStatus).toBe('3. 재발방지 수립/적용');
    expect(messages.at(-1)).toContain('상태가 자동으로 변경');

    // 직접 고른 상태는 유지된다
    await open();
    await quality.selectOption('1. 클레임 접수');
    stored = await save();
    expect(stored.qualityStatus).toBe('1. 클레임 접수');

    // 종결일 입력 후 사유를 적어 취소한다
    await open();
    await drawer.locator('input[name="terminationDate"]').fill('2026-03-02');
    stored = await save();
    expect(stored.qualityStatus).toBe('4. 클레임 종결');

    await open();
    await drawer.getByRole('button', { name: '종결 취소' }).click();
    await drawer.locator('button').filter({ hasText: '저장하기' }).click();
    await page.locator('.save-confirm-modal-overlay button').last().click();
    await expect.poll(() => messages.at(-1)).toContain('종결 취소 사유를 입력');
    await drawer.locator('input[name="terminationCancelReason"]').fill('재조사');
    stored = await save();
    expect(stored.terminationDate).toBeFalsy();
    expect(stored.qualityStatus).toBe('3. 재발방지 수립/적용');

    const history = await api(page, 'GET', `/api/claims/${claim.id}/history`);
    expect(history.some((h) => h.fieldName === 'TerminationCancelReason' && h.newValue === '재조사')).toBe(true);
  });
});
