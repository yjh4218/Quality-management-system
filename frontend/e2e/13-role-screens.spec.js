/**
 * 역할별 화면 권한. 실제 백엔드에 로그인해 화면과 API 응답을 함께 본다.
 * 다른 spec 이 이미 보는 것은 다시 보지 않는다: 관리자 전 메뉴(02), 제조사 자사 클레임 목록·회신(06),
 * 종결 취소 사유·날짜 지우기의 저장 버튼 흐름(12).
 */
import { test, expect } from '@playwright/test';
import { LOCAL_BACKEND_URL, getLocalCredentials, loginUI } from './helpers/qaHelpers.js';
import { api, navigate, userCredentials } from './helpers/apiHelpers.js';

const stamp = Date.now().toString().slice(-7);
const today = () => new Date().toLocaleDateString('sv-SE');
const MAKER_A = '한국콜마';
const MAKER_B = '코스맥스';
const users = {
  responsible: { username: `s13r${stamp}`, name: `책임판매 ${stamp}`, role: 'ROLE_RESPONSIBLE_SALES' },
  sales: { username: `s13s${stamp}`, name: `영업 ${stamp}`, role: 'ROLE_SALES' },
  quality: { username: 'qc' },
  makerA: { username: 'ko' },
  makerB: { username: 'cosmax' },
};
const data = {};
const sessions = {};
let admin;

/** 성공을 기대하지 않는 호출. 상태 코드와 본문을 돌려준다. */
async function call(page, method, url, body) {
  const xsrf = (await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')?.value;
  const res = await page.request.fetch(`${LOCAL_BACKEND_URL}${url}`, {
    method,
    data: body,
    headers: { Origin: new URL(page.url()).origin, ...(xsrf ? { 'X-XSRF-TOKEN': decodeURIComponent(xsrf) } : {}) },
  });
  return { status: res.status(), text: await res.text() };
}

async function open(browser, key) {
  const context = await browser.newContext({ viewport: { width: 1600, height: 900 }, storageState: sessions[key] });
  const page = await context.newPage();
  if (key !== 'admin') pages.push(page);
  if (sessions[key]) {
    await page.goto('/', { waitUntil: 'networkidle' });
    await page.waitForSelector('.sidebar');
  } else {
    const { username, password } = key === 'admin' ? getLocalCredentials() : userCredentials(users[key].username);
    await loginUI(page, username, password);
    sessions[key] = await context.storageState();
  }
  return page;
}

const setPermissions = (key, items) =>
  api(admin, 'PUT', `/api/admin/users/${users[key].id}/permissions`, {
    items: items.map(([menuKey, action, effect]) => ({ menuKey, action, effect, reason: 'E2E' })),
    reason: 'E2E',
  });

const tabOf = (page) => page.locator('.tab-page-wrapper.tab-active');

/** 사이드바는 한 번에 한 묶음만 펼치므로 묶음마다 펼쳐 메뉴를 훑는다. */
async function eachMenu(page, visit = async () => {}) {
  await expect(page.locator('.sidebar .sidebar-item').first()).toBeAttached();
  const headers = page.locator('button.sidebar-group-header');
  const labels = new Set();
  for (let group = -1; group < await headers.count(); group++) {
    if (group >= 0 && (await headers.nth(group).locator('.arrow.open').count()) === 0) await headers.nth(group).click();
    const items = page.locator('.sidebar .sidebar-item:visible');
    for (let i = 0; i < await items.count(); i++) {
      const label = (await items.nth(i).innerText()).trim();
      if (labels.has(label)) continue;
      labels.add(label);
      await visit(label, items.nth(i));
    }
  }
  return [...labels];
}

async function search(page, placeholder, value) {
  // 조회 중에는 버튼 글자가 '⏳'로 바뀐다. 화면의 첫 조회가 끝난 뒤에 누른다.
  await page.waitForLoadState('networkidle');
  // 실패하면 그 창이 화면 갱신(requestAnimationFrame)을 하고 있었는지가 오류에 나온다.
  await expect.poll(async () => {
    if (!(await tabOf(page).getByRole('button', { name: /⏳/ }).count())) return '조회 끝남';
    return page.evaluate(() => new Promise((resolve) => {
      setTimeout(() => resolve(`조회 중, 화면 갱신 멈춤, ${document.visibilityState}`), 1000);
      requestAnimationFrame(() => resolve(`조회 중, 화면 갱신 동작, ${document.visibilityState}`));
    }));
  }, '화면의 첫 조회가 끝나지 않음').toBe('조회 끝남');
  await tabOf(page).getByPlaceholder(placeholder).fill(value);
  await tabOf(page).getByRole('button', { name: /조회$/ }).click();
  await page.waitForLoadState('networkidle');
}

const pages = [];

async function openProduct(page, product) {
  await navigate(page, 'products');
  await search(page, '제품명 검색', product.productName);
  await tabOf(page).locator('.ag-row [col-id="itemCode"]').filter({ hasText: product.itemCode }).first().dblclick();
  const drawer = page.locator('.drawer-overlay').first();
  await expect(drawer.locator('h2').first()).toContainText('제품');
  return drawer;
}

const packagingTab = (drawer) => drawer.locator('.drawer-tab-btn', { hasText: '포장재 정보 및 사양서' });

async function openClaim(page, claim) {
  await navigate(page, 'claims');
  // 클레임의 제품명은 서버가 품목의 제품명으로 저장한다.
  await search(page, '제품명 검색', stamp);
  await tabOf(page).locator('.ag-row [col-id="claimNumber"]').filter({ hasText: claim.claimNumber }).dblclick();
  const drawer = page.locator('.drawer-overlay');
  await expect(drawer.locator('.drawer-tab-btn').first()).toBeVisible();
  return drawer;
}

/** 창 안의 글자와 입력칸 값 전부 */
const everything = (locator) => locator.evaluate((el) =>
  [el.innerText, ...[...el.querySelectorAll('input, textarea')].map((input) => input.value)].join('\n'));

test.describe('13. 역할별 화면 권한', () => {
  test.describe.configure({ timeout: 240_000 });

  test.beforeAll(async ({ browser }) => {
    admin = await open(browser, 'admin');

    for (const user of [users.responsible, users.sales]) {
      const { password } = userCredentials(user.username);
      await api(admin, 'POST', '/api/auth/register', {
        username: user.username, password, name: user.name, companyName: '더파운더즈', department: '영업팀',
        phone: '010-0000-0000', email: `${user.username}@qa.invalid`, companyType: 'HEADQUARTERS',
      }).catch(async (error) => {
        // 가입 응답이 JSON 이 아닐 수 있다. 계정이 생겼으면 계속한다.
        const list = await api(admin, 'GET', '/api/admin/users');
        if (!list.some((u) => u.username === user.username)) throw error;
      });
    }
    let accounts = await api(admin, 'GET', '/api/admin/users');
    for (const user of Object.values(users)) user.id = accounts.find((u) => u.username === user.username).id;
    for (const user of [users.responsible, users.sales]) {
      expect((await call(admin, 'POST', `/api/admin/users/${user.id}/approve`)).status).toBe(200);
      expect((await call(admin, 'PUT', `/api/admin/users/${user.id}/role`, { role: user.role })).status).toBe(200);
    }

    const makers = await api(admin, 'GET', '/api/manufacturers');
    data.makerA = makers.find((m) => m.name === MAKER_A);
    data.makerB = makers.find((m) => m.name === MAKER_B);
    data.makerEmail = `owner${stamp}@qa.invalid`;
    await api(admin, 'PUT', `/api/manufacturers/${data.makerA.id}`, { ...data.makerA, email: data.makerEmail });

    const brands = await api(admin, 'GET', '/api/brands');
    const brand = brands[0] || await api(admin, 'POST', '/api/brands', { name: `S13브랜드${stamp}`, type: '스킨케어' });
    const channels = await api(admin, 'GET', '/api/admin/master-data/sales-channels');
    const channel = (Array.isArray(channels) ? channels : channels.data)[0]
      || await api(admin, 'POST', '/api/admin/master-data/sales-channels', { name: `S13채널${stamp}` });
    const createProduct = (suffix, maker, outbox) => api(admin, 'POST', '/api/products', {
      itemCode: `S13${suffix}-${stamp}`, productName: `S13 제품 ${suffix} ${stamp}`, manufacturer: maker.name,
      manufacturerInfo: { id: maker.id }, brand: { id: brand.id }, channels: [{ id: channel.id }], active: true,
      dimensions: { width: '50', length: '50', height: '100' },
      inboxInfo: { hasInbox: false },
      outboxInfo: { outboxWidth: outbox[0], outboxLength: outbox[1], outboxHeight: outbox[2], outboxQuantity: '40' },
    });
    data.productA = await createProduct('A', data.makerA, ['400', '400', '300']);
    data.productB = await createProduct('B', data.makerB, ['60', '60', '60']);

    const createClaim = (suffix, product) => api(admin, 'POST', '/api/claims', {
      itemCode: product.itemCode, productName: `S13 클레임 ${suffix} ${stamp}`, manufacturer: product.manufacturer,
      country: 'KR', receiptDate: today(), claimContent: 'E2E 권한 시나리오', sharedWithManufacturer: true,
    });
    data.claimA = await createClaim('A', data.productA);
    data.claimB = await createClaim('B', data.productB);
    data.secret = `품질분석-${stamp}`;
    const stored = await api(admin, 'GET', `/api/claims/${data.claimA.id}`);
    await api(admin, 'PUT', `/api/claims/${data.claimA.id}`, {
      ...stored, rootCauseAnalysis: data.secret, preventativeAction: `${data.secret}-대책`,
      terminationDate: today(), mfrRecallStatus: '회수', mfrRecallDate: '2026-03-02',
      qualityReceivedReturnedProduct: '수령', qualityReceivedDate: '2026-03-01',
    });

    const createAudit = (product) => api(admin, 'POST', '/api/production-audits', {
      itemCode: product.itemCode, productName: product.productName, manufacturerName: product.manufacturer,
      productionDate: today(), status: 'SUBMITTED', isDisclosed: true,
    });
    data.auditA = await createAudit(data.productA);
    data.auditB = await createAudit(data.productB);
  });

  test.afterEach(async () => {
    for (const page of pages.splice(0)) await page.context().close();
  });

  for (const key of ['responsible', 'quality', 'sales', 'makerA', 'makerB']) {
    test(`${key}: 보이는 메뉴가 모두 오류 없이 열린다`, async ({ browser }) => {
      const page = await open(browser, key);
      const problems = [];
      let current = '시작';
      // 메뉴를 빠르게 넘기면 접근 로그 요청이 요청 제한에 걸리므로 로그 기록은 대신 답한다.
      await page.route('**/api/logs/access/page-move', (route) => route.fulfill({
        status: route.request().method() === 'OPTIONS' ? 204 : 200,
        headers: {
          'access-control-allow-origin': new URL(page.url()).origin, 'access-control-allow-credentials': 'true',
          'access-control-allow-methods': 'POST,OPTIONS', 'access-control-allow-headers': 'content-type,x-xsrf-token',
        },
      }));
      page.on('pageerror', (e) => problems.push(`${current}: ${e}`));
      page.on('console', (m) => { if (m.type() === 'error') problems.push(`${current}: console ${m.text()}`); });
      page.on('dialog', async (d) => { problems.push(`${current}: 알림창 ${d.message()}`); await d.dismiss(); });
      page.on('response', (res) => {
        const status = res.status();
        if (!res.url().includes('/api/')) return;
        if (status === 404 && res.url().includes('/api/products/master/')) return;
        if ([400, 401, 403, 404].includes(status) || status >= 500) {
          problems.push(`${current}: ${status} ${res.url().replace(LOCAL_BACKEND_URL, '')}`);
        }
      });

      const labels = await eachMenu(page, async (label, item) => {
        current = label;
        await item.click();
        await page.waitForLoadState('networkidle');
        await page.waitForTimeout(500);
        const screen = (await tabOf(page).innerText()).trim();
        if (screen.length < 10) problems.push(`${current}: 빈 화면`);
        if (screen.includes('접근 권한 없음')) problems.push(`${current}: 접근 권한 없음`);
        if (label.includes('제조사 점검항목 관리')) {
          // 등급 기준은 읽을 수 있고, 저장 버튼은 관리자에게만 보인다.
          await expect(tabOf(page).getByText('등급 산정 기준 관리')).toBeVisible();
          await expect(tabOf(page).getByRole('button', { name: '기준 저장' })).toHaveCount(0);
        }
        const toasts = await page.locator('.Toastify__toast--error, .Toastify__toast--warning').allInnerTexts();
        for (const text of toasts) problems.push(`${current}: 안내 ${text}`);
        // 다음 메뉴에 섞이지 않게 안내를 닫고, 탭 상한에 걸리지 않게 다른 탭을 닫는다.
        for (const close of await page.locator('.Toastify__close-button').all()) await close.click().catch(() => {});
        const others = page.locator('.tab-item:not(.active) .tab-close');
        while (await others.count()) await others.first().click();
      });
      test.info().annotations.push({ type: 'menus', description: labels.join(' | ') });
      console.log(`[13] ${key} 메뉴: ${labels.join(' | ')}`);
      expect([...new Set(problems)]).toEqual([]);
      expect(labels.filter((label) => label.includes('제품코드 대시보드')), '권한 없는 메뉴').toEqual([]);
      if (key === 'responsible' || key === 'quality') {
        expect(labels.some((label) => label.includes('제조사 점검항목 관리')), '제조사 점검항목 관리').toBe(true);
      }
    });
  }

  test('영업·제조사는 제품을 수정할 수 없다', async ({ browser }) => {
    await setPermissions('makerA', [['products', 'VIEW', 'ALLOW']]);
    try {
      for (const key of ['sales', 'makerA']) {
        const page = await open(browser, key);
        const drawer = await openProduct(page, data.productA);
        await expect(drawer.locator('h2').first()).toContainText('조회 전용');
        await expect(drawer.getByRole('button', { name: /저장/ })).toHaveCount(0);
        const current = await api(page, 'GET', `/api/products/${data.productA.id}`);
        const changed = await call(page, 'PUT', `/api/products/${data.productA.id}`, { ...current, productName: '변경 시도' });
        expect(changed.status, key).toBe(403);
      }
    } finally {
      await setPermissions('makerA', []);
    }
  });

  test('포장 정보는 기본으로 안 보이고, 권한 부여 화면에서 켜고 끄는 대로 반영된다', async ({ browser }) => {
    const sales = await open(browser, 'sales');
    const specUrl = `/api/packaging-specs/full/product/${data.productA.id}`;
    const expectVisible = async (visible) => {
      await sales.reload({ waitUntil: 'networkidle' });
      const drawer = await openProduct(sales, data.productA);
      await expect(packagingTab(drawer)).toHaveCount(visible ? 1 : 0);
      return drawer;
    };
    const toggle = async (effect) => {
      await admin.reload({ waitUntil: 'networkidle' });
      await navigate(admin, 'users');
      await tabOf(admin).getByPlaceholder('성명 검색').fill(users.sales.name);
      await tabOf(admin).getByPlaceholder('성명 검색').press('Enter');
      await tabOf(admin).getByRole('button', { name: '권한', exact: true }).first().click();
      const modal = admin.locator('.modal-overlay').filter({ hasText: users.sales.username });
      await modal.getByLabel('PRODUCT_PACKAGING_VIEW:MANAGE').selectOption(effect);
      await modal.getByPlaceholder('변경 사유 (필수)').fill('E2E');
      const saved = admin.waitForResponse((r) => r.url().includes(`/api/admin/users/${users.sales.id}/permissions`)
        && r.request().method() === 'PUT', { timeout: 60_000 });
      await modal.getByRole('button', { name: '저장', exact: true }).click();
      expect((await saved).status()).toBe(200);
    };

    try {
      await expectVisible(false);
      expect((await call(sales, 'GET', specUrl)).status).toBe(403);

      await toggle('ALLOW');
      const drawer = await expectVisible(true);
      const loaded = sales.waitForResponse((r) => r.url().includes(specUrl));
      await packagingTab(drawer).click();
      expect((await loaded).status()).toBeLessThan(400);

      await toggle('');
      await expectVisible(false);
      expect((await call(sales, 'GET', specUrl)).status).toBe(403);
    } finally {
      await setPermissions('sales', []);
    }
  });

  test('계정별 추가·차단이 역할 권한보다 먼저 화면에 반영되고, 제조사 메일은 권한이 없으면 가려진다', async ({ browser }) => {
    const sales = await open(browser, 'sales');
    let menus = [];
    const reload = async () => {
      await sales.reload({ waitUntil: 'networkidle' });
      menus = await eachMenu(sales);
    };
    const shows = (name) => menus.some((label) => label.includes(name));
    const masked = `own***@qa.invalid`;
    const emailColumn = async () => {
      await navigate(sales, 'manufacturers');
      return tabOf(sales).locator('.ag-row [col-id="email"]').filter({ hasText: 'qa.invalid' }).first();
    };
    try {
      await reload();
      expect(shows('제조사 정보 관리'), '제조사 정보 관리').toBe(false);
      expect(shows('제품코드 마스터'), '제품코드 마스터').toBe(true);

      await setPermissions('sales', [['manufacturers', 'VIEW', 'ALLOW'], ['products', 'VIEW', 'DENY']]);
      await reload();
      expect(shows('제품코드 마스터'), '제품코드 마스터').toBe(false);
      expect((await call(sales, 'GET', `/api/products/${data.productA.id}`)).status).toBe(403);
      expect(shows('제조사 정보 관리'), '제조사 정보 관리').toBe(true);
      await expect(await emailColumn()).toHaveText(masked);
      expect((await call(sales, 'GET', '/api/manufacturers')).text).not.toContain(data.makerEmail);

      await setPermissions('sales', [['manufacturers', 'VIEW', 'ALLOW'], ['claims', 'SEND_MAIL', 'ALLOW']]);
      await reload();
      expect(shows('제품코드 마스터'), '제품코드 마스터').toBe(true);
      await expect(await emailColumn()).toHaveText(data.makerEmail);

      await setPermissions('sales', []);
      await reload();
      expect(shows('제조사 정보 관리'), '제조사 정보 관리').toBe(false);
      expect((await call(sales, 'GET', '/api/manufacturers')).text).not.toContain(data.makerEmail);
    } finally {
      await setPermissions('sales', []);
    }
  });

  test('품질 담당자는 입고 품질 대시보드에서 성적서를 첨부하고 상세를 저장한다', async ({ browser }) => {
    const template = await admin.request.fetch(`${LOCAL_BACKEND_URL}/api/quality/import-template`);
    const xsrf = (await admin.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')?.value;
    if ((await api(admin, 'GET', '/api/quality/inbound')).length === 0) {
      const imported = await admin.request.fetch(`${LOCAL_BACKEND_URL}/api/quality/import`, {
        method: 'POST',
        headers: { Origin: new URL(admin.url()).origin, 'X-XSRF-TOKEN': decodeURIComponent(xsrf) },
        multipart: { file: { name: 'inbound.xlsx', mimeType: template.headers()['content-type'], buffer: await template.body() } },
      });
      expect(imported.status()).toBe(200);
    }
    const [record] = await api(admin, 'GET', '/api/quality/inbound?startDate=2000-01-01&endDate=2099-12-31');
    const lot = `S13LOT-${stamp}`;
    await api(admin, 'PUT', `/api/quality/inbound/${record.id}`, {
      // 비중값이 있고 성적서가 없는 입고 건으로 확인한다.
      ...record, manufacturer: MAKER_A, lotNumber: lot, specificGravity: 1.02, inboundDate: `${today()}T00:00:00`,
      coaFileUrl: null, coaFileUrlEng: null,
    });

    // 시험 DB 시드는 품질 담당자 역할의 대시보드 조회 칸(V205)을 담지 않아 계정에 따로 준다.
    await setPermissions('quality', [['qualityDashboard', 'VIEW', 'ALLOW']]);
    const page = await open(browser, 'quality');
    await page.reload({ waitUntil: 'networkidle' });
    await navigate(page, 'qualityDashboard');
    // 제조사별 막대를 차례로 열어 준비한 입고 건의 행을 찾는다.
    const bars = tabOf(page).locator('.recharts-bar-rectangle');
    await expect(bars.first()).toBeVisible();
    const title = page.getByText(/\] 입고 검수 및 판정 목록/);
    const row = page.getByRole('row').filter({ hasText: lot });
    for (let i = 0; i < await bars.count(); i += 1) {
      await bars.nth(i).click();
      await expect(title).toBeVisible();
      if (await row.count()) break;
      await title.locator('xpath=ancestor::div[.//button[normalize-space()="✕"]][1]')
        .getByRole('button', { name: '✕' }).click();
    }
    await row.getByRole('button', { name: /상세 현황/ }).click();
    const remarks = page.locator('.form-group', { hasText: '완제품 검사 중 특이사항' }).locator('textarea');
    const uploaded = page.waitForResponse((r) => r.url().includes('/api/quality/inbound/upload-coa'));
    await page.locator('.drawer-overlay input[type="file"][accept=".pdf"]').first()
      .setInputFiles({ name: 's13-coa.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4') });
    expect((await uploaded).status()).toBe(200);
    // 실패하면 열린 창의 첨부 표시와 안내 문구가 오류에 나온다.
    await expect.poll(async () => [
      ...await page.locator('.drawer-overlay').getByText(/✓/).allInnerTexts(),
      ...await page.locator('.Toastify__toast').allInnerTexts(),
    ].join(' | ')).toMatch(/✓ .*s13-coa/);
    await remarks.fill(`품질 저장 ${stamp}`);
    const saved = page.waitForResponse((r) => r.url().includes('/api/quality/inbound/') && r.request().method() === 'PUT');
    await page.getByRole('button', { name: '💾 변경 사항 저장' }).click();
    await page.getByRole('button', { name: '💾 저장', exact: true }).click();
    expect((await saved).status()).toBe(200);

    const all = await api(admin, 'GET', '/api/quality/inbound?startDate=2000-01-01&endDate=2099-12-31');
    const stored = all.find((item) => item.id === record.id);
    expect(stored.finalInspectionRemarks).toBe(`품질 저장 ${stamp}`);
    expect(stored.coaFileUrl).toContain((await (await uploaded).text()).replaceAll('"', ''));
    await setPermissions('quality', []);
  });

  test('적재 판정이 적합과 초과로 표시된다', async ({ browser }) => {
    const page = await open(browser, 'quality');
    for (const [product, verdict] of [[data.productA, '아웃박스 규격 적합'], [data.productB, '아웃박스 내부 규격 초과']]) {
      await page.reload({ waitUntil: 'networkidle' });
      const drawer = await openProduct(page, product);
      await packagingTab(drawer).click();
      await expect(drawer.getByText(verdict).first()).toBeVisible();
    }
  });

  test('메일 공유의 사전 저장에 종결 취소와 지운 날짜가 반영된다', async () => {
    const smtp = await api(admin, 'GET', '/api/system-settings/SMTP_HOST');
    expect(smtp.settingValue || '', '모의 발송 설정이 아니면 메일 단계를 진행하지 않는다').toBe('');

    const messages = [];
    const accept = async (dialog) => { messages.push(dialog.message()); await dialog.accept(); };
    admin.on('dialog', accept);
    try {
      await admin.reload({ waitUntil: 'networkidle' });
      const drawer = await openClaim(admin, data.claimA);
      const openMail = async () => {
        await drawer.getByRole('button', { name: '메일 발송하기' }).click();
        return drawer.page().getByRole('button', { name: /확인 및 발송/ });
      };
      await drawer.getByRole('button', { name: '종결 취소' }).first().click();
      await drawer.locator('input[name="qualityReceivedDate"]').fill('');
      await (await openMail()).click();
      await expect.poll(() => messages.join('\n')).toContain('종결 취소 사유를 입력');
      let stored = await api(admin, 'GET', `/api/claims/${data.claimA.id}`);
      expect(stored.terminationDate).toBeTruthy();

      await admin.reload({ waitUntil: 'networkidle' });
      await openClaim(admin, data.claimA);
      await drawer.getByRole('button', { name: '종결 취소' }).first().click();
      await drawer.locator('input[name="terminationCancelReason"]').fill('재조사');
      await drawer.locator('input[name="qualityReceivedDate"]').fill('');
      const send = await openMail();
      const sent = admin.waitForResponse((r) => r.url().includes(`/api/claims/${data.claimA.id}/send-email`));
      await send.click();
      const response = await sent;
      expect(response.status()).toBe(200);
      expect((await response.json()).isMock).toBe(true);

      stored = await api(admin, 'GET', `/api/claims/${data.claimA.id}`);
      expect(stored.terminationDate).toBeFalsy();
      expect(stored.qualityReceivedDate).toBeFalsy();
      const history = await api(admin, 'GET', `/api/claims/${data.claimA.id}/history`);
      expect(history.some((h) => h.fieldName === 'TerminationCancelReason' && h.newValue === '재조사')).toBe(true);
    } finally {
      admin.off('dialog', accept);
    }
  });

  test('제조사는 품질팀 분석과 변경 이력을 보지 못하고 회수일을 지울 수 있다', async ({ browser }) => {
    const page = await open(browser, 'makerA');
    page.on('dialog', (dialog) => dialog.accept());
    const drawer = await openClaim(page, data.claimA);
    await expect(drawer.locator('input[name="mfrRecallDate"]')).toHaveValue('2026-03-02');
    expect(await everything(drawer)).not.toContain(data.secret);
    await expect(drawer.locator('.drawer-tab-btn', { hasText: '변경 이력' })).toHaveCount(0);
    expect((await call(page, 'GET', `/api/claims/${data.claimA.id}`)).text).not.toContain(data.secret);
    expect((await call(page, 'GET', `/api/claims/${data.claimA.id}/history`)).status).toBe(403);

    await drawer.locator('input[name="mfrRecallDate"]').fill('');
    const saved = page.waitForResponse((r) => r.url().endsWith(`/api/claims/${data.claimA.id}`) && r.request().method() === 'PUT');
    await drawer.locator('button').filter({ hasText: '저장하기' }).click();
    await page.locator('.save-confirm-modal-overlay button').last().click();
    expect((await saved).status()).toBe(200);
    const stored = await api(admin, 'GET', `/api/claims/${data.claimA.id}`);
    expect(stored.mfrRecallDate).toBeFalsy();
    expect(stored.rootCauseAnalysis).toBe(data.secret);
  });

  test('제조사 A 에게 제조사 B 의 제품·클레임·생산감리가 화면과 API 에서 보이지 않는다', async ({ browser }) => {
    await setPermissions('makerA', [['products', 'VIEW', 'ALLOW']]);
    try {
      const page = await open(browser, 'makerA');
      for (const [screen, column, placeholder, mine, other] of [
        ['products', 'itemCode', '제품명 검색', data.productA.itemCode, data.productB.itemCode],
        ['claims', 'claimNumber', '제품명 검색', data.claimA.claimNumber, data.claimB.claimNumber],
        ['qualityPhotoAudit', 'itemCode', '품목명 입력', data.productA.itemCode, data.productB.itemCode],
      ]) {
        await navigate(page, screen);
        if (screen === 'qualityPhotoAudit') await tabOf(page).getByRole('button', { name: /전체 내역/ }).click();
        await search(page, placeholder, stamp);
        await expect(tabOf(page).locator(`.ag-row [col-id="${column}"]`).filter({ hasText: mine }).first()).toBeVisible();
        await expect(tabOf(page).getByText(other)).toHaveCount(0);
      }

      for (const [url, mine, other] of [
        ['/api/products?page=0&size=200', data.productA.itemCode, data.productB.itemCode],
        ['/api/claims', data.claimA.claimNumber, data.claimB.claimNumber],
        ['/api/production-audits?all=true', data.productA.itemCode, data.productB.itemCode],
      ]) {
        const list = await call(page, 'GET', url);
        expect(list.status, url).toBe(200);
        expect(list.text, url).toContain(mine);
        expect(list.text, url).not.toContain(other);
      }
      for (const url of [`/api/products/${data.productB.id}`, `/api/claims/${data.claimB.id}`,
        `/api/production-audits/${data.auditB.id}`, `/api/products/master/${data.productB.itemCode}`]) {
        const denied = await call(page, 'GET', url);
        expect(denied.status, url).toBeGreaterThanOrEqual(400);
        expect(denied.status, url).toBeLessThan(500);
        expect(denied.text, url).not.toContain(data.productB.productName);
      }
      const write = await call(page, 'PUT', `/api/claims/${data.claimB.id}`, { ...data.claimB, claimContent: '변경 시도' });
      expect(write.status).toBeGreaterThanOrEqual(400);
      expect(write.status).toBeLessThan(500);
      expect((await api(admin, 'GET', `/api/claims/${data.claimB.id}`)).claimContent).toBe('E2E 권한 시나리오');
    } finally {
      await setPermissions('makerA', []);
    }
  });

  test('점검 양식은 권한을 켜도 제조사에게 열리지 않는다', async ({ browser }) => {
    const grant = await call(admin, 'PUT', `/api/admin/users/${users.makerA.id}/permissions`, {
      items: [{ menuKey: 'manufacturerAuditItems', action: 'VIEW', effect: 'ALLOW', reason: 'E2E' }], reason: 'E2E',
    });
    expect(grant.status).toBe(400);

    const role = (await api(admin, 'GET', '/api/admin/roles')).find((r) => r.roleKey === 'ROLE_MANUFACTURER');
    try {
      const menus = { ...JSON.parse(role.allowedMenus), manufacturerAuditItems: ['VIEW', 'EDIT'] };
      await call(admin, 'PUT', `/api/admin/roles/${role.id}`, { ...role, allowedMenus: JSON.stringify(menus) });
      const page = await open(browser, 'makerA');
      expect((await call(page, 'GET', '/api/audit-templates')).status).toBe(403);
      expect((await call(page, 'POST', '/api/audit-templates', { templateName: '시도' })).status).toBeGreaterThanOrEqual(400);
      const shown = await page.locator('.sidebar .sidebar-item', { hasText: '제조사 점검항목 관리' }).count();
      console.log(`[13] 역할에 점검항목 칸을 준 제조사의 메뉴 표시 수: ${shown}`);
    } finally {
      await api(admin, 'PUT', `/api/admin/roles/${role.id}`, role);
    }
  });
});
