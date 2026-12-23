// 조치과제 취소 요청·승인 분리, 다중 역할 대시보드, 관리자 전용 조작, 재상신 결재선을 실제 화면에서 확인한다.
import { chromium, request } from '@playwright/test';
import { BASE_URL, BACKEND_URL, ADMIN_USERNAME, ADMIN_PASSWORD, USER_PASSWORD } from './helpers/env.mjs';
import { waitForPage } from './helpers/waitForPage.mjs';

const COMPANY = '더파운더즈';
const DEPT = 'E2E권한팀';
const stamp = Date.now().toString().slice(-6);
const results = [];
const check = (name, ok, detail = '') => {
    results.push(ok);
    console.log(`${ok ? '✅' : '❌'} [TEST] ${name} ${ok ? 'PASSED' : 'FAILED'} ${detail}`);
};

async function apiSession(username, password) {
    const api = await request.newContext({ baseURL: BACKEND_URL, extraHTTPHeaders: { Origin: BASE_URL } });
    const login = await api.post('/api/auth/login', { form: { username, password } });
    if (!login.ok()) throw new Error(`로그인 실패 ${username}: ${login.status()}`);
    const send = async (method, url, data) => {
        const { cookies } = await api.storageState();
        const xsrf = cookies.find((c) => c.name === 'XSRF-TOKEN')?.value;
        return api.fetch(url, { method, data, headers: xsrf ? { 'X-XSRF-TOKEN': decodeURIComponent(xsrf) } : {} });
    };
    const call = async (method, url, data) => {
        const res = await send(method, url, data);
        if (!res.ok()) throw new Error(`${method} ${url} -> ${res.status()} ${(await res.text()).slice(0, 300)}`);
        const text = await res.text();
        try { return JSON.parse(text); } catch { return text; }
    };
    return { send, call, dispose: () => api.dispose() };
}

const browser = await chromium.launch({ headless: true });

async function openAs(username, password = USER_PASSWORD, path = '') {
    const context = await browser.newContext({ viewport: { width: 1920, height: 1600 } });
    const page = await context.newPage();
    page.setDefaultTimeout(15000);
    page.promptText = '';
    page.on('dialog', (d) => d.accept(d.type() === 'prompt' ? page.promptText : undefined));
    await page.goto(BASE_URL);
    await page.fill('input[placeholder*="아이디"]', username);
    await page.fill('input[placeholder*="비밀번호"]', password);
    await page.click('button:has-text("로그인")');
    await page.locator('.sidebar').waitFor();
    if (path) {
        await page.goto(BASE_URL + path);
        await page.locator('.sidebar').waitFor();
    }
    return page;
}

const tab = (page) => page.locator('.tab-page-wrapper.tab-active');

async function goTo(page, key) {
    await page.evaluate((k) => window.__QMS_NAVIGATE__(k), key);
    await waitForPage(page);
    await page.waitForLoadState('networkidle');
}

/** ag-grid 는 한 행을 여러 영역에 나눠 그리므로 row-index 로 묶는다. */
async function gridRow(page, text) {
    const first = tab(page).locator('.ag-row', { hasText: text }).first();
    await first.waitFor();
    return tab(page).locator(`.ag-row[row-index="${await first.getAttribute('row-index')}"]`);
}

const admin = await apiSession(ADMIN_USERNAME, ADMIN_PASSWORD);
const ids = {};

async function createUser(username, name, { role = 'ROLE_QUALITY', approve = true } = {}) {
    await admin.call('POST', '/api/auth/register', {
        username, password: USER_PASSWORD, name, companyName: COMPANY, department: DEPT,
        phone: '010-0000-0000', email: `${username}@qa.invalid`, companyType: 'HEADQUARTERS',
    });
    ids[username] = (await admin.call('GET', '/api/admin/users')).find((u) => u.username === username).id;
    if (approve) {
        await admin.call('POST', `/api/admin/users/${ids[username]}/approve`);
        await admin.call('PUT', `/api/admin/users/${ids[username]}/role`, { role });
    }
}

async function main() {
    const dept = await admin.call('POST', '/api/admin/departments', { companyName: COMPANY, code: `E2E${stamp}`, name: DEPT });
    await createUser('e2elead', 'E2E팀장');
    await createUser('e2ereq', 'E2E요청자');
    await createUser('e2eapp2', 'E2E새결재자');
    await createUser('e2eedit', 'E2E편집자', { role: 'ROLE_RESPONSIBLE_SALES' });
    await createUser('e2eoff', 'E2E비활성');
    await createUser('e2epend', 'E2E가입대기', { approve: false });
    await admin.call('POST', `/api/admin/departments/${dept.id}/roles`, { roleCode: 'DEPT_HEAD', userId: ids.e2elead });
    // 재활성화 대상은 로그인 이력이 있어야 화면에서 '재활성화'로 보인다.
    await (await apiSession('e2eoff', USER_PASSWORD)).dispose();
    await admin.call('POST', `/api/admin/users/${ids.e2eoff}/toggle-status`);

    await resubmitLine();
    await actionItemCancel();
    await multiRoleDashboard();
    await adminOnly(dept);
}

async function resubmitLine() {
    console.log('\n--- 재상신 수정 화면의 최신 결재선 ---');
    const docType = (await admin.call('GET', '/api/admin/approval-doc-types')).find((d) => d.code === 'MARKET_RELEASE');
    const template = (userId) => admin.call('POST', '/api/admin/approval-templates', {
        docTypeId: docType.id,
        steps: [{ stepOrder: 1, stepType: 'APPROVAL', assigneeType: 'USER', assigneeUserId: userId, isRequired: true }],
    });
    await template(ids.e2elead);
    const requester = await apiSession('e2ereq', USER_PASSWORD);
    const doc = await requester.call('POST', '/api/approvals', { docTypeCode: 'MARKET_RELEASE', title: `E2E 재상신 ${stamp}` });
    check('결재 상세 응답에 결재자·처리자 이름 포함',
        doc.steps?.[0]?.assigneeUserName === 'E2E팀장' && doc.historyLogs?.[0]?.actorUserName === 'E2E요청자');
    await requester.call('POST', `/api/approvals/${doc.id}/recall`);
    await template(ids.e2eapp2);
    await requester.dispose();

    const page = await openAs('e2ereq', USER_PASSWORD, `/approvals?docId=${doc.id}`);
    await page.locator('.sidebar-group-header', { hasText: '전자결재' }).click();
    await page.locator('.sidebar-item', { hasText: '기안 문서함' }).first().click();
    await page.locator('button:has-text("수정 후 재상신")').click();
    const notice = page.getByRole('status').filter({ hasText: '결재선이 이전 상신 때와 달라졌습니다' });
    await notice.waitFor();
    check('결재선 변경 안내 표시', await notice.isVisible());
    await page.getByText('E2E새결재자').first().waitFor();
    check('최신 결재자 표시, 이전 결재자 제외', await page.locator('.modal-overlay', { hasText: 'E2E팀장' }).count() === 0);
    await page.context().close();
}

async function actionItemCancel() {
    console.log('\n--- NCR·CAPA 조치과제 취소 요청·승인 ---');
    const today = new Date().toISOString().slice(0, 10);
    const ncr = await admin.call('POST', '/api/ncr', {
        title: `E2E부적합${stamp}`, stage: 'INCOMING_INSPECTION', severity: 'MINOR', itemCode: 'E2E-ITEM',
        productName: 'E2E제품', lotNumber: `E2E-LOT-${stamp}`, occurredDate: today, defectDescription: 'E2E',
    });
    await admin.call('POST', `/api/ncr/${ncr.id}/actions`, { actionType: 'CORRECTION', description: 'E2E NCR 과제', assignee: 'E2E요청자' });
    const capa = await admin.call('POST', '/api/capa', {
        title: `E2E시정${stamp}`, sourceType: 'NCR', category: 'PRODUCT_QUALITY', riskLevel: 'MEDIUM',
        problemDescription: 'E2E', assignedTo: 'E2E요청자', targetCompletionDate: today,
    });
    await admin.call('POST', `/api/capa/${capa.id}/actions`, {
        actionType: 'CORRECTIVE', title: 'E2E CAPA 과제', description: 'E2E', assignedTo: 'E2E요청자', targetDate: today,
    });

    const targets = [
        { label: 'NCR', key: 'ncrManagement', row: `E2E-LOT-${stamp}`, open: '과제(', url: `/api/ncr/${ncr.id}` },
        { label: 'CAPA', key: 'capaManagement', row: `E2E시정${stamp}`, open: '조치과제', url: `/api/capa/${capa.id}` },
    ];
    const requester = await openAs('e2ereq');
    const lead = await openAs('e2elead');
    for (const t of targets) {
        const status = async () => (await admin.call('GET', t.url)).actionItems[0].status;
        await goTo(requester, t.key);
        await (await gridRow(requester, t.row)).locator('button', { hasText: t.open }).click();
        requester.promptText = 'E2E 취소 사유';
        await requester.locator('button:has-text("과제 취소")').click();
        await requester.getByText('취소 요청을 등록했습니다').first().waitFor();
        check(`${t.label} 요청만으로는 취소되지 않음`, await status() !== 'CANCELLED');

        await goTo(requester, 'dashboard');
        await requester.reload();
        await requester.locator('.sidebar').waitFor();
        await goTo(requester, t.key);
        await (await gridRow(requester, t.row)).locator('button[title="취소 요청·승인·이력"]').click();
        check(`${t.label} 요청자 본인은 승인 버튼 비활성`, await requester.locator('button:has-text("취소 승인")').isDisabled());
        await requester.locator('button:has-text("닫기")').last().click();

        await goTo(lead, t.key);
        await (await gridRow(lead, t.row)).locator('button[title="취소 요청·승인·이력"]').click();
        await lead.locator('textarea').last().fill('E2E 승인');
        await lead.locator('button:has-text("취소 승인")').click();
        await lead.getByText('취소를 승인했습니다').first().waitFor();
        check(`${t.label} 부서 팀장 승인 후 과제 취소`, await status() === 'CANCELLED'
            && await lead.getByText('처리에 실패했습니다').count() === 0);
        await lead.reload();
        await lead.locator('.sidebar').waitFor();
    }
    await requester.context().close();
    await lead.context().close();
}

async function multiRoleDashboard() {
    console.log('\n--- 역할이 여러 개인 관리자 대시보드 ---');
    // 다중 역할을 지정하는 화면이 없어, 쉼표가 든 역할 키를 만들어 같은 저장 값을 재현한다.
    await admin.call('POST', '/api/admin/roles', {
        roleKey: 'ROLE_QUALITY,ROLE_ADMIN', displayName: 'E2E 다중역할', allowedMenus: '{"dashboard":["VIEW"]}', allowedPermissions: '[]',
    });
    await createUser('e2emulti', 'E2E다중', { role: 'ROLE_QUALITY,ROLE_ADMIN' });
    const page = await openAs('e2emulti');
    const widget = tab(page).locator('.dashboard-section', { hasText: '사용자 승인 대기' });
    await widget.getByText('E2E가입대기').waitFor();
    check('관리자 대시보드(가입 승인 대기) 표시', await widget.isVisible());
    await page.context().close();
}

async function adminOnly(dept) {
    console.log('\n--- 시스템 관리자 전용 조작 ---');
    const editor = await apiSession('e2eedit', USER_PASSWORD);
    const rename = { companyName: COMPANY, code: dept.code, name: `${DEPT}-변경` };
    const denied = [
        ['직책 지정', 'POST', `/api/admin/departments/${dept.id}/roles`, { roleCode: 'DEPUTY_HEAD', userId: ids.e2ereq }],
        ['가입 승인', 'POST', `/api/admin/users/${ids.e2epend}/approve`],
        ['재활성화', 'POST', `/api/admin/users/${ids.e2eoff}/toggle-status`],
        ['권한 변경', 'PUT', `/api/admin/users/${ids.e2ereq}/role`, { role: 'ROLE_ADMIN' }],
        ['부서 이름 변경', 'PUT', `/api/admin/departments/${dept.id}`, rename],
        ['역할 추가', 'POST', '/api/admin/roles', { roleKey: 'ROLE_E2EX', displayName: 'x' }],
    ];
    for (const [label, method, url, data] of denied) {
        const res = await editor.send(method, url, data);
        check(`편집 권한 사용자 ${label} 403`, res.status() === 403, `(${res.status()})`);
    }
    await editor.dispose();

    const userButtons = async (page) => {
        await goTo(page, 'users');
        const pending = await gridRow(page, 'e2epend');
        const off = await gridRow(page, 'e2eoff');
        const member = await gridRow(page, 'e2ereq');
        return {
            approve: pending.locator('button:has-text("가입 승인")'),
            reactivate: off.locator('button:has-text("재활성화")'),
            role: member.locator('select'),
        };
    };
    const openDept = async (page, name) => {
        await tab(page).getByRole('button', { name: /부서/ }).first().click();
        const row = await gridRow(page, name);
        await row.locator('.ag-cell', { hasText: name }).first().click();
        const assign = tab(page).locator('button:has-text("역할 지정")');
        const release = tab(page).locator('button', { hasText: /^해제$/ });
        await release.waitFor();
        return { row, assign, release };
    };
    const openDeptModal = async (page, row, name) => {
        await row.locator('.ag-cell', { hasText: name }).first().dblclick();
        return page.locator('.modal-overlay', { hasText: '부서 정보 수정' }).locator('input[placeholder*="품질관리팀"]');
    };

    const editorPage = await openAs('e2eedit');
    const locked = await userButtons(editorPage);
    check('편집 권한 화면: 가입 승인·재활성화·권한 선택 비활성',
        await locked.approve.isDisabled() && await locked.reactivate.isDisabled() && await locked.role.isDisabled());
    // 부서 관리 탭은 관리자에게만 보이므로 직책·부서 이름 조작은 화면에 들어갈 길이 없다(API 403 은 위에서 확인).
    check('편집 권한 화면: 부서/역할 관리 탭 미노출', await editorPage.locator('button:has-text("부서/역할 관리")').count() === 0);
    await editorPage.context().close();

    const adminPage = await openAs(ADMIN_USERNAME, ADMIN_PASSWORD);
    const user = async (username) => (await admin.call('GET', '/api/admin/users')).find((u) => u.username === username);
    const until = async (predicate) => {
        for (let i = 0; i < 30; i++) {
            if (await predicate()) return true;
            await adminPage.waitForTimeout(300);
        }
        return false;
    };
    // 확인·결과 안내가 화면 안 팝업이라 '확인'을 눌러 닫는다.
    const ok = () => adminPage.locator('button', { hasText: /^확인$/ }).last().click();
    let open = await userButtons(adminPage);
    await open.approve.click();
    await ok();
    check('관리자 화면에서 가입 승인', await until(async () => (await user('e2epend')).enabled));
    await ok();
    open = await userButtons(adminPage);
    await open.reactivate.click();
    await ok();
    check('관리자 화면에서 재활성화', await until(async () => (await user('e2eoff')).enabled));
    await ok();
    await open.role.selectOption('ROLE_SALES');
    await ok();
    check('관리자 화면에서 권한 변경', await until(async () => (await user('e2ereq')).role === 'ROLE_SALES'));
    await ok();
    const openedDept = await openDept(adminPage, DEPT);
    check('관리자 화면: 직책 지정·해제 활성', await openedDept.assign.isEnabled() && await openedDept.release.isEnabled());
    await openedDept.release.click();
    await ok();
    check('관리자 화면에서 직책 해제', await until(async () => (await admin.call('GET', `/api/admin/departments/${dept.id}`)).roles.length === 0));
    await ok();
    const input = await openDeptModal(adminPage, await gridRow(adminPage, DEPT), DEPT);
    await input.fill(rename.name);
    await adminPage.locator('.modal-overlay button:has-text("저장")').click();
    check('관리자 화면에서 부서 이름 변경',
        await until(async () => (await admin.call('GET', `/api/admin/departments/${dept.id}`)).name === rename.name));
    await adminPage.context().close();
}

try {
    await main();
} catch (error) {
        check('실행 중 예외', false, error.message.split('\n').slice(0, 6).join(' | '));
} finally {
    await admin.dispose();
    await browser.close();
}
console.log(`\n총 ${results.length} | 통과 ${results.filter(Boolean).length} | 실패 ${results.filter((r) => !r).length}`);
process.exit(results.every(Boolean) ? 0 : 1);
