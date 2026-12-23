import { test, expect } from '@playwright/test';
import { getLocalCredentials, loginUI } from './helpers/qaHelpers.js';
import { api, navigate } from './helpers/apiHelpers.js';

// 전자서명 설계가 바뀌는 중이라 현재 화면의 기본 흐름(재인증 실패 → 성공 → 무결성 검증)까지만 본다.
test.describe('07. 21 CFR Part 11 전자서명 발행', () => {
  test('비밀번호가 틀리면 서명되지 않고, 맞으면 해시와 함께 기록된다', async ({ page }) => {
    const { username, password } = getLocalCredentials();
    await loginUI(page, username, password);
    await navigate(page, 'officialRecords');

    const targetNumber = `REL-E2E-${Date.now()}`;
    const { id: documentId } = await api(page, 'POST', '/api/controlled-documents',
      { docNo: targetNumber, title: 'E2E 서명 대상', docType: 'SOP', content: 'E2E 본문' });
    const find = async () =>
      (await api(page, 'GET', '/api/official-records/signatures')).filter((s) => s.targetNumber === targetNumber);

    await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '전자서명 발행' }).first().click();
    const drawer = page.locator('.drawer-overlay');
    await drawer.locator('form select').first().selectOption('CONTROLLED_DOCUMENT');
    await drawer.locator('form select').nth(1).selectOption(String(documentId));
    await drawer.locator('textarea').fill('E2E 서명 검증');
    const passwordInput = drawer.locator('input[type="password"]');
    const submit = drawer.locator('button[type="submit"]');
    const respond = () =>
      page.waitForResponse((r) => r.url().endsWith('/api/official-records/signatures') && r.request().method() === 'POST');

    await passwordInput.fill(`${password}-wrong`);
    let response = respond();
    await submit.click();
    expect((await response).status()).toBeGreaterThanOrEqual(400);
    await expect(drawer).toBeVisible();
    expect(await find()).toHaveLength(0);

    await passwordInput.fill(password);
    response = respond();
    await submit.click();
    expect((await response).status()).toBe(201);
    await expect(drawer).toHaveCount(0);

    const [signature] = await find();
    expect(signature.signatureHash).toMatch(/^[0-9a-f]{64}$/i);
    await expect(page.locator('.tab-page-wrapper.tab-active').getByText(targetNumber)).toBeVisible();
  });
});
