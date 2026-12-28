/** 대시보드 입고 합격률 표시. 서버 응답을 흉내 내므로 백엔드와 계정이 필요 없다. */
import { test, expect } from '@playwright/test';

const user = { username: 'e2e_viewer', name: '조회', roles: [{ authority: 'ROLE_USER', allowedMenus: '{"dashboard":["VIEW"]}' }], permissions: [] };

async function open(page, stats) {
    await page.addInitScript((saved) => {
        localStorage.setItem('user_info', JSON.stringify(saved));
        sessionStorage.setItem('qms_authenticated', 'true');
    }, user);
    await page.route((url) => url.pathname.startsWith('/api/'), (route) => {
        const path = new URL(route.request().url()).pathname;
        let body = [];
        if (path === '/api/auth/me') body = user;
        else if (path === '/api/dashboard') body = { widgetConfig: ['WIDGET_QUALITY_STATS'] };
        else if (path === '/api/dashboard/stats') body = stats;
        const origin = route.request().headers().origin || '*';
        return route.fulfill({
            json: body,
            headers: { 'access-control-allow-origin': origin, 'access-control-allow-credentials': 'true' },
        });
    });
    await page.goto('/');
    return page.locator('section', { hasText: '입고 품질 합격률' });
}

test('입고 조회 권한이 없으면 합격률 대신 권한 없음을 보인다', async ({ page }) => {
    const card = await open(page, { claimCountThisMonth: 0 });
    await expect(card).toContainText('권한 없음');
    await expect(card).not.toContainText('%');
    await expect(card).not.toContainText('건');
});

test('권한이 있고 자료가 없으면 자료 없음을 보인다', async ({ page }) => {
    const card = await open(page, { qualityPassRate: null, qualityTotal: 0 });
    await expect(card).toContainText('자료 없음');
    await expect(card).not.toContainText('%');
    await expect(card).not.toContainText('권한 없음');
});

test('합격률이 0이면 0%를 보인다', async ({ page }) => {
    const card = await open(page, { qualityPassRate: 0, qualityTotal: 2 });
    await expect(card).toContainText('0%');
    await expect(card).toContainText('합격 (0%)');
});
