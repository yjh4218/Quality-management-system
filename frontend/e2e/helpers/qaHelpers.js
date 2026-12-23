export const LOCAL_BACKEND_URL = process.env.QA_BACKEND_URL || 'http://localhost:8080';

export function attachDiagnostics(page, testInfo) {
  const diag = {
    consoleErrors: [],
    pageErrors: [],
    failedRequests: [],
    badResponses: [],
  };

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      diag.consoleErrors.push(msg.text());
    }
  });
  page.on('pageerror', (err) => {
    diag.pageErrors.push(String(err));
  });
  page.on('requestfailed', (req) => {
    diag.failedRequests.push({
      method: req.method(),
      url: req.url(),
      reason: req.failure()?.errorText || 'requestfailed',
    });
  });
  page.on('response', async (res) => {
    const status = res.status();
    if (status >= 400) {
      let summary = '';
      try {
        const ct = res.headers()['content-type'] || '';
        if (ct.includes('json') || ct.includes('text')) {
          summary = (await res.text()).slice(0, 200).replace(/\s+/g, ' ');
        }
      } catch {
        // ignore body read error
      }
      diag.badResponses.push({
        method: res.request().method(),
        url: res.url(),
        status,
        summary,
      });
    }
  });

  const attach = async () => {
    try {
      await testInfo.attach('qa-diagnostics', {
        body: Buffer.from(JSON.stringify(diag, null, 2), 'utf8'),
        contentType: 'application/json',
      });
    } catch {
      // ignore if testInfo already closed
    }
  };

  return { diag, attach };
}

export function getLocalCredentials() {
  const password = process.env.QA_LOCAL_PASSWORD;
  if (!password) throw new Error('환경변수 QA_LOCAL_PASSWORD가 필요합니다. e2e/run-e2e.mjs로 실행하세요.');
  return { username: process.env.QA_LOCAL_USERNAME || 'admin', password };
}

export async function loginUI(page, username, password) {
  await page.goto('/', { waitUntil: 'networkidle' });
  await page.locator('input[placeholder*="아이디"], input[name="username"], input[type="text"]').first().fill(username);
  await page.locator('input[type="password"]').first().fill(password);
  await Promise.all([
    page.waitForResponse((r) => r.url().includes('/api/auth/login'), { timeout: 15_000 }).catch(() => null),
    page.locator('button[type="submit"]').first().click(),
  ]);
  await page.waitForSelector('.sidebar', { timeout: 15_000 });
  await page.waitForTimeout(600);
}

export async function openSidebarMenu(page, labelSubstring) {
  const findVisibleItem = () =>
    page.locator('.sidebar .sidebar-item:visible').filter({ hasText: labelSubstring }).first();

  if ((await findVisibleItem().count()) > 0 && (await findVisibleItem().isVisible().catch(() => false))) {
    await findVisibleItem().scrollIntoViewIfNeeded();
    await findVisibleItem().click();
    await page.waitForTimeout(600);
    return;
  }

  const headers = page.locator('button.sidebar-group-header');
  const count = await headers.count();
  for (let i = 0; i < count; i++) {
    const h = headers.nth(i);
    if ((await h.locator('.arrow.open').count()) === 0) {
      await h.click();
      await page.waitForTimeout(160);
    }
    const candidate = findVisibleItem();
    if ((await candidate.count()) > 0 && (await candidate.isVisible().catch(() => false))) {
      await candidate.scrollIntoViewIfNeeded();
      await candidate.click();
      await page.waitForTimeout(600);
      return;
    }
  }
  throw new Error(`Sidebar menu not found: ${labelSubstring}`);
}

export async function ensureLocalSeedData(page, backendUrl = LOCAL_BACKEND_URL) {
  return page.evaluate(async (base) => {
    const xsrfMatch = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/);
    const xsrf = xsrfMatch ? decodeURIComponent(xsrfMatch[1]) : '';
    const jsonHeaders = { 'Content-Type': 'application/json', ...(xsrf ? { 'X-XSRF-TOKEN': xsrf } : {}) };
    const xsrfOnlyHeaders = xsrf ? { 'X-XSRF-TOKEN': xsrf } : {};

    // 1. Ensure WmsInbound exists
    const inbRes = await fetch(`${base}/api/quality/inbound`, { credentials: 'include' });
    const inbData = await inbRes.json().catch(() => []);
    if (!Array.isArray(inbData) || inbData.length === 0) {
      const tplRes = await fetch(`${base}/api/quality/import-template`, { credentials: 'include' });
      if (tplRes.ok) {
        const blob = await tplRes.blob();
        const fd = new FormData();
        fd.append('file', blob, 'InboundImport_Template.xlsx');
        await fetch(`${base}/api/quality/import`, {
          method: 'POST',
          credentials: 'include',
          headers: xsrfOnlyHeaders,
          body: fd,
        });
      }
    }

    // 2. Ensure Brand & Manufacturers exist
    const brRes = await fetch(`${base}/api/brands`, { credentials: 'include' });
    const brList = await brRes.json().catch(() => []);
    let brandObj = Array.isArray(brList) && brList.length > 0 ? brList[0] : null;
    if (!brandObj) {
      const bCreate = await fetch(`${base}/api/brands`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({ name: 'QA테스트브랜드', type: '스킨케어' }),
      });
      brandObj = await bCreate.json().catch(() => ({ id: 1 }));
    }

    const mfrRes = await fetch(`${base}/api/manufacturers`, { credentials: 'include' });
    const mfrList = await mfrRes.json().catch(() => []);
    let mfrA = Array.isArray(mfrList) ? mfrList.find((m) => m.identificationCode === 'MFR-KOLMAR') || mfrList[0] : null;
    if (!mfrA) {
      const mCreate = await fetch(`${base}/api/manufacturers`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({ name: '한국콜마', category: '화장품', identificationCode: 'MFR-KOLMAR', active: true }),
      });
      mfrA = await mCreate.json().catch(() => ({ id: 1, name: '한국콜마' }));
    }

    // 3. Ensure Product exists
    const prodRes = await fetch(`${base}/api/products?page=0&size=20`, { credentials: 'include' });
    const prodJson = await prodRes.json().catch(() => ({}));
    const prodList = prodJson?.data?.content || prodJson?.content || [];
    let firstProduct = Array.isArray(prodList) && prodList.length > 0 ? prodList[0] : null;
    if (!firstProduct) {
      const chRes = await fetch(`${base}/api/sales-channels`, { credentials: 'include' });
      const chList = await chRes.json().catch(() => []);
      const firstCh = Array.isArray(chList) && chList.length > 0 ? chList[0] : chList?.data?.[0] || { id: 1 };
      const pCreate = await fetch(`${base}/api/products`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({
          itemCode: 'PW-PROD-001',
          productName: 'Playwright 검증 품목',
          manufacturer: mfrA.name || '한국콜마',
          active: true,
          brand: { id: brandObj.id },
          manufacturerInfo: { id: mfrA.id },
          channels: [{ id: firstCh.id }],
        }),
      });
      firstProduct = await pCreate.json().catch(() => null);
    }

    return { brandId: brandObj?.id, mfrId: mfrA?.id, productId: firstProduct?.id };
  }, backendUrl);
}
