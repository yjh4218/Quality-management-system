import { test, expect } from '@playwright/test';
import { getLocalCredentials, loginUI } from './helpers/qaHelpers.js';
import { navigate } from './helpers/apiHelpers.js';

test.describe('08. 3D 포장 뷰어 조작', () => {
  test('캔버스가 그려지고 드래그·휠 조작에 화면이 바뀐다', async ({ page }) => {
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await page.setViewportSize({ width: 1600, height: 900 });
    const { username, password } = getLocalCredentials();
    await loginUI(page, username, password);
    await navigate(page, 'outboxCalculator');

    await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '적재 산출' }).click();
    const canvas = page.locator('.tab-page-wrapper.tab-active canvas').first();
    await canvas.scrollIntoViewIfNeeded();
    await expect(canvas).toBeVisible();
    await page.waitForTimeout(1500); // 최초 배치 애니메이션
    const before = await canvas.screenshot();

    const box = await canvas.boundingBox();
    const x = box.x + box.width / 2;
    const y = box.y + box.height / 2;
    await page.mouse.move(x, y);
    await page.mouse.down();
    await page.mouse.move(x + 180, y + 60, { steps: 12 });
    await page.mouse.up();
    await expect.poll(async () => (await canvas.screenshot()).equals(before)).toBe(false);

    const rotated = await canvas.screenshot();
    await page.mouse.wheel(0, -600);
    await expect.poll(async () => (await canvas.screenshot()).equals(rotated)).toBe(false);
    expect(errors).toEqual([]);
  });
});
