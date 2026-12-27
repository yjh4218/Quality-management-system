/** 계정별 권한 화면. 서버 응답을 흉내 내므로 백엔드와 계정이 필요 없다. */
import { test, expect } from '@playwright/test';

const admin = { username: 'e2e_admin', name: '관리자', roles: [{ authority: 'ROLE_ADMIN', allowedMenus: '{}' }] };
const target = { id: 7, username: 'e2e_staff', name: '담당', role: 'ROLE_USER', enabled: true, emailVerified: true };

test('칸을 차단하고 사유와 함께 저장한다', async ({ page }) => {
    let sent = null;
    const permissions = {
        userId: 7, manufacturer: false, editable: true, roleMenus: '{"quality":["VIEW","EDIT"],"claims":["EDIT"]}', rolePermissions: '[]',
        items: [], catalog: { quality: ['VIEW', 'EDIT'], claims: ['EDIT'] }, features: [], makerAllowable: [], pendingApprovals: 0, screenOnly: ['quality:VIEW'], shared: { 'quality:EDIT': ['claims'] },
    };
    await page.addInitScript((saved) => {
        localStorage.setItem('user_info', JSON.stringify(saved));
        sessionStorage.setItem('qms_authenticated', 'true');
    }, admin);
    await page.route((url) => url.pathname.startsWith('/api/'), (route) => {
        const path = new URL(route.request().url()).pathname;
        let body = [];
        if (path === '/api/auth/me') body = admin;
        else if (path === '/api/admin/users') body = [target];
        else if (path === '/api/admin/users/7/permissions') {
            if (route.request().method() === 'PUT') sent = route.request().postDataJSON();
            body = permissions;
        }
        const origin = route.request().headers().origin || '*';
        return route.fulfill({
            json: body,
            headers: { 'access-control-allow-origin': origin, 'access-control-allow-credentials': 'true' },
        });
    });
    await page.goto('/');
    await page.getByText('시스템 관리', { exact: false }).first().click();
    await page.getByText('사용자 승인 관리').first().click();
    await page.getByRole('button', { name: '권한', exact: true }).click();
    await page.getByLabel('quality:EDIT').selectOption('DENY');
    await expect(page.getByLabel('quality:EDIT').locator('..')).toContainText('다음 권한으로도 열림');
    await expect(page.getByLabel('quality:VIEW').locator('..')).toContainText('화면 표시만');
    await expect(page.getByText('수정에 포함').first()).toBeVisible();
    await page.getByPlaceholder('변경 사유 (필수)').fill('담당 변경');
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect.poll(() => sent).toEqual({ items: [{ menuKey: 'quality', action: 'EDIT', effect: 'DENY', reason: '담당 변경' }], reason: '담당 변경' });
});
