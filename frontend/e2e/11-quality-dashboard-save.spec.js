/** 입고 품질 대시보드에서 연 상세 창의 저장. 서버 응답을 흉내 내므로 백엔드와 계정이 필요 없다. */
import { test, expect } from '@playwright/test';

const user = {
    username: 'e2e_quality', name: '품질', manufacturerAccount: false, permissions: [],
    roles: [{ authority: 'ROLE_QUALITY', allowedMenus: '{"qualityDashboard":["VIEW"],"quality":["VIEW","EDIT"]}', allowedPermissions: '[]' }],
};

const inbound = {
    id: 4321, grnNumber: 'GRN-E2E', itemCode: 'ITEM-E2E', productName: '검수 품목', manufacturer: 'E2E 제조사',
    lotNumber: 'LOT-1', quantity: 10, inboundDate: '2026-01-05T09:00:00', overallStatus: 'STEP1_WAITING',
    inboundInspectionResult: '대기', finalInspectionRemarks: '', specificGravity: null,
};

async function saveFromDashboard(page, saveStatus) {
    const saved = [];
    await page.addInitScript((value) => {
        localStorage.setItem('user_info', JSON.stringify(value));
        sessionStorage.setItem('qms_authenticated', 'true');
    }, user);
    await page.route((url) => url.pathname.startsWith('/api/'), (route) => {
        const request = route.request();
        const path = new URL(request.url()).pathname;
        const origin = request.headers().origin || '*';
        const headers = {
            'access-control-allow-origin': origin, 'access-control-allow-credentials': 'true',
            'access-control-allow-methods': 'GET,POST,PUT,OPTIONS', 'access-control-allow-headers': 'content-type,x-xsrf-token',
        };
        if (request.method() === 'OPTIONS') return route.fulfill({ status: 204, headers });
        let body = [];
        if (path === '/api/auth/me') body = user;
        else if (path.startsWith('/api/manufacturers')) body = [{ id: 1, name: inbound.manufacturer, active: true }];
        else if (path === '/api/quality/inbound') body = [inbound];
        else if (request.method() === 'PUT' && path.startsWith('/api/quality/inbound')) {
            saved.push({ path, body: request.postDataJSON() });
            return route.fulfill({ status: saveStatus, json: saveStatus === 200 ? request.postDataJSON() : { message: '저장 거부' }, headers });
        }
        return route.fulfill({ json: body, headers });
    });
    await page.goto('/#/qualityDashboard');
    await page.locator('.recharts-bar-rectangle').first().click();
    await page.getByRole('row', { name: /ITEM-E2E|검수 품목/ }).getByRole('button').last().click();
    const remarks = page.locator('.form-group', { hasText: '완제품 검사 중 특이사항' }).locator('textarea');
    await remarks.fill('대시보드 수정값');
    await page.getByRole('button', { name: '💾 변경 사항 저장' }).click();
    await page.getByRole('button', { name: '💾 저장', exact: true }).click();
    await expect.poll(() => saved.length).toBe(1);
    return { saved, remarks };
}

test('저장하면 해당 입고 건 주소로 고친 값을 보내고 창을 닫는다', async ({ page }) => {
    const { saved, remarks } = await saveFromDashboard(page, 200);
    expect(saved[0].path).toBe('/api/quality/inbound/4321');
    expect(saved[0].body.finalInspectionRemarks).toBe('대시보드 수정값');
    await expect(remarks).toHaveCount(0);
});

test('저장에 실패하면 창과 입력값이 남는다', async ({ page }) => {
    const { saved, remarks } = await saveFromDashboard(page, 400);
    expect(saved[0].path).toBe('/api/quality/inbound/4321');
    await expect(page.getByText('저장 거부').first()).toBeVisible();
    await expect(remarks).toHaveValue('대시보드 수정값');
});
