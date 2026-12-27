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

test('첨부한 성적서가 저장되고 다시 열어도 남는다', async ({ page }) => {
    const admin = { ...user, roles: [{ ...user.roles[0], authority: 'ROLE_ADMIN' }] };
    let record = { ...inbound };
    const fileUrl = '/uploads/coa/e2e-coa.pdf';
    await page.addInitScript((value) => {
        localStorage.setItem('user_info', JSON.stringify(value));
        sessionStorage.setItem('qms_authenticated', 'true');
    }, admin);
    await page.route((url) => url.pathname.startsWith('/api/'), (route) => {
        const request = route.request();
        const path = new URL(request.url()).pathname;
        const headers = {
            'access-control-allow-origin': request.headers().origin || '*', 'access-control-allow-credentials': 'true',
            'access-control-allow-methods': 'GET,POST,PUT,OPTIONS', 'access-control-allow-headers': 'content-type,x-xsrf-token',
        };
        if (request.method() === 'OPTIONS') return route.fulfill({ status: 204, headers });
        if (path === '/api/quality/inbound/upload-coa') return route.fulfill({ body: fileUrl, contentType: 'text/plain', headers });
        let body = [];
        if (path === '/api/auth/me') body = admin;
        else if (path === '/api/quality/inbound') body = [record];
        else if (request.method() === 'PUT' && path === '/api/quality/inbound/4321') body = record = request.postDataJSON();
        return route.fulfill({ json: body, headers });
    });
    const openDetail = async () => {
        await page.goto('/#/qualityDashboard');
        await page.locator('.recharts-bar-rectangle').first().click();
        await page.getByRole('row', { name: /ITEM-E2E|검수 품목/ }).getByRole('button').last().click();
    };
    await openDetail();
    await page.locator('input[type="file"][accept=".pdf"]').first()
        .setInputFiles({ name: 'e2e-coa.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4') });
    await expect(page.getByText('✓ e2e-coa.pdf')).toBeVisible();
    await page.getByRole('button', { name: '💾 변경 사항 저장' }).click();
    await page.getByRole('button', { name: '💾 저장', exact: true }).click();
    await expect.poll(() => record.coaFileUrl).toBe(fileUrl);
    await page.goto('about:blank');
    await openDetail();
    await expect(page.getByText('✓ e2e-coa.pdf')).toBeVisible();
});
