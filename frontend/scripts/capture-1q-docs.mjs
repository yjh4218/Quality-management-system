import { spawn, execSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from '@playwright/test';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const frontendDir = path.resolve(__dirname, '..');
const repoRoot = path.resolve(frontendDir, '..');
const backendDir = path.join(repoRoot, 'backend');
const jarPath = path.join(backendDir, 'target', 'demo-0.0.1-SNAPSHOT.jar');
const distIndex = path.join(frontendDir, 'dist', 'index.html');
const screenshotsDir = path.join(repoRoot, 'docs', '1q-deliverables', 'screenshots');

const BACKEND_URL = process.env.QA_BACKEND_URL || 'http://localhost:8080';
const FRONTEND_URL = process.env.QA_BASE_URL || 'http://localhost:4173';
const isWindows = process.platform === 'win32';

const QA_USER = process.env.QA_LOCAL_USERNAME || 'admin';
const QA_PASS = process.env.QA_LOCAL_PASSWORD || 'admin';

function ensureArtifactsReady() {
  if (!fs.existsSync(jarPath)) {
    console.log('[capture-1q] Building backend jar...');
    const mvnCmd = isWindows ? '.\\mvnw.cmd' : './mvnw';
    execSync(`${mvnCmd} package -DskipTests`, { cwd: backendDir, stdio: 'inherit' });
  }
  if (!fs.existsSync(distIndex)) {
    console.log('[capture-1q] Building frontend dist...');
    execSync('npm run build', { cwd: frontendDir, stdio: 'inherit' });
  }
  fs.mkdirSync(screenshotsDir, { recursive: true });
}

function cleanupPorts() {
  if (!isWindows) return;
  try {
    execSync(
      'powershell -NoProfile -Command "Get-NetTCPConnection -LocalPort 8080,4173 -State Listen -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }"',
      { stdio: 'ignore' }
    );
  } catch {
    // ignore
  }
}

function killProcessTree(proc) {
  if (!proc || proc.killed || proc.exitCode !== null) return;
  try {
    if (isWindows) {
      execSync(`taskkill /PID ${proc.pid} /T /F`, { stdio: 'ignore' });
    } else {
      proc.kill('SIGTERM');
    }
  } catch {
    // ignore
  }
}

async function waitForServers() {
  let lastState = '';
  for (let i = 0; i < 60; i++) {
    try {
      const [b, f] = await Promise.all([
        fetch(`${BACKEND_URL}/actuator/health`).catch((e) => ({ ok: false, err: String(e) })),
        fetch(FRONTEND_URL).catch((e) => ({ ok: false, err: String(e) })),
      ]);
      lastState = `backend=${b?.status || b?.err}, frontend=${f?.status || f?.err}`;
      if (b && b.ok && f && f.ok) {
        await new Promise((r) => setTimeout(r, 4500));
        return;
      }
    } catch (e) {
      lastState = String(e);
    }
    await new Promise((r) => setTimeout(r, 1500));
  }
  throw new Error(`[capture-1q] Servers did not become ready (${lastState})`);
}

async function clearUnsavedModalIfAny(page) {
  for (let attempt = 0; attempt < 3; attempt++) {
    const unsaved = page.locator('.unsaved-changes-modal-overlay');
    if (await unsaved.isVisible().catch(() => false)) {
      const discardBtn = unsaved.locator('button').filter({ hasText: /저장하지 않고|버리|확인/ }).first();
      if (await discardBtn.isVisible().catch(() => false)) {
        await discardBtn.click();
        await page.waitForTimeout(350);
        continue;
      }
    }
    break;
  }
}

async function openSidebarMenu(page, labelCandidates) {
  const candidates = Array.isArray(labelCandidates) ? labelCandidates : [labelCandidates];
  await clearUnsavedModalIfAny(page);

  for (const lbl of candidates) {
    const loc = page.locator('.sidebar .sidebar-item:visible').filter({ hasText: lbl }).first();
    if ((await loc.count()) > 0 && (await loc.isVisible().catch(() => false))) {
      await loc.scrollIntoViewIfNeeded();
      await loc.click();
      await page.waitForTimeout(350);
      await clearUnsavedModalIfAny(page);
      await page.waitForTimeout(450);
      return;
    }
  }

  const headers = page.locator('button.sidebar-group-header');
  const count = await headers.count();
  for (let i = 0; i < count; i++) {
    const h = headers.nth(i);
    if ((await h.locator('.arrow.open').count()) === 0) {
      await h.click();
      await page.waitForTimeout(160);
    }
    for (const lbl of candidates) {
      const candidate = page.locator('.sidebar .sidebar-item:visible').filter({ hasText: lbl }).first();
      if ((await candidate.count()) > 0 && (await candidate.isVisible().catch(() => false))) {
        await candidate.scrollIntoViewIfNeeded();
        await candidate.click();
        await page.waitForTimeout(350);
        await clearUnsavedModalIfAny(page);
        await page.waitForTimeout(450);
        return;
      }
    }
  }
  // Fallback: Open via Global Command Palette (Ctrl+K) for menus defined in menuRegistry but not seeded into CI H2 dynamic_menu
  await page.keyboard.press('Control+k');
  await page.waitForTimeout(350);
  const cpInput = page.locator('input[placeholder*="메뉴"], input[placeholder*="검색"], input[placeholder*="화면명"]').last();
  if (await cpInput.isVisible().catch(() => false)) {
    await cpInput.fill(candidates[0]);
    await page.waitForTimeout(300);
    await page.keyboard.press('Enter');
    await page.waitForTimeout(350);
    await clearUnsavedModalIfAny(page);
    await page.waitForTimeout(600);
    return;
  }
  const allTexts = await page.locator('.sidebar .sidebar-item').allInnerTexts().catch(() => []);
  throw new Error(`Sidebar menu not found: ${candidates.join(' | ')} (available: ${allTexts.join(', ')})`);
}

async function waitForGridOrIdle(page, timeoutMs = 8000) {
  await page.waitForTimeout(500);
  await page
    .locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row')
    .first()
    .waitFor({ state: 'visible', timeout: timeoutMs })
    .catch(() => null);
  await page.waitForTimeout(450);
}

async function seed1QData(page) {
  return page.evaluate(async (base) => {
    const xsrfMatch = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/);
    const xsrf = xsrfMatch ? decodeURIComponent(xsrfMatch[1]) : '';
    const jsonHeaders = { 'Content-Type': 'application/json', ...(xsrf ? { 'X-XSRF-TOKEN': xsrf } : {}) };
    const xsrfOnly = xsrf ? { 'X-XSRF-TOKEN': xsrf } : {};

    // 1. Brand & Manufacturer
    const brRes = await fetch(`${base}/api/brands`, { credentials: 'include' });
    const brList = await brRes.json().catch(() => []);
    let brandObj = Array.isArray(brList) && brList.length > 0 ? brList[0] : null;
    if (!brandObj) {
      const r = await fetch(`${base}/api/brands`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({ name: '아누아(ANUA)', type: '스킨케어' }),
      });
      brandObj = await r.json().catch(() => ({ id: 1 }));
    }

    const mfrRes = await fetch(`${base}/api/manufacturers`, { credentials: 'include' });
    const mfrList = await mfrRes.json().catch(() => []);
    let mfr = Array.isArray(mfrList) ? mfrList.find((m) => m.identificationCode === 'MFR-KOLMAR') || mfrList[0] : null;
    if (!mfr) {
      const r = await fetch(`${base}/api/manufacturers`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({
          name: '한국콜마',
          category: '화장품',
          identificationCode: 'MFR-KOLMAR',
          email: 'qa@kolmar.example.com',
          contactPerson: '김품질',
          active: true,
        }),
      });
      mfr = await r.json().catch(() => ({ id: 1, name: '한국콜마' }));
    }

    // 2. Sales Channel
    const chRes = await fetch(`${base}/api/admin/master-data/sales-channels`, { credentials: 'include' });
    const chList = await chRes.json().catch(() => []);
    let channel = Array.isArray(chList) && chList.length > 0 ? chList[0] : null;
    if (!channel) {
      const r = await fetch(`${base}/api/admin/master-data/sales-channels`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({ name: '올리브영(국내)', description: '국내 H&B 대표 채널', active: true }),
      });
      channel = await r.json().catch(() => ({ id: 1, name: '올리브영(국내)' }));
    }

    // 3. Prepare 1x1 PNG helper for Claim response upload after claim creation
    let uploadedUrl = '';

    // 4. Product
    const prodRes = await fetch(`${base}/api/products?page=0&size=20`, { credentials: 'include' });
    const prodJson = await prodRes.json().catch(() => ({}));
    const prodList = prodJson?.data?.content || prodJson?.content || [];
    let prod = Array.isArray(prodList) && prodList.length > 0 ? prodList[0] : null;
    if (!prod) {
      const r = await fetch(`${base}/api/products`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({
          itemCode: 'ANU-77-001',
          productName: '어성초 77 수딩 토너 250ml',
          manufacturer: mfr.name || '한국콜마',
          active: true,
          isMaster: true,
          brand: { id: brandObj.id },
          manufacturerInfo: { id: mfr.id },
          channels: [{ id: channel.id }],
        }),
      });
      prod = await r.json().catch(() => ({ id: 1, itemCode: 'ANU-77-001' }));
    }

    // 5. Claim Mail Template + Claim
    const tplRes = await fetch(`${base}/api/mail-templates`, { credentials: 'include' });
    const tplList = await tplRes.json().catch(() => []);
    if (!Array.isArray(tplList) || tplList.length === 0) {
      await fetch(`${base}/api/mail-templates`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({
          templateCode: 'CLAIM_NOTIFY_1Q',
          templateName: '[클레임] 제조사 원인분석 및 대책서 요청',
          category: 'CLAIM',
          subject: '[QMS 클레임 알림] {{productName}} ({{claimNumber}})',
          body: '<p>안녕하세요, {{manufacturer}} 품질담당자님.</p><p>클레임 건({{claimNumber}}) 원인 분석 및 대책서 회신 부탁드립니다.</p>',
          active: true,
        }),
      });
    }

    const clmRes = await fetch(`${base}/api/claims/paged?page=0&size=20`, { credentials: 'include' });
    const clmJson = await clmRes.json().catch(() => ({}));
    const clmList = clmJson?.content || clmJson?.data?.content || [];
    let targetClaim = Array.isArray(clmList) && clmList.length > 0 ? clmList[0] : null;
    if (!targetClaim) {
      const today = new Date().toISOString().slice(0, 10);
      const cCreate = await fetch(`${base}/api/claims`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({
          claimNumber: 'CLM-2027-001',
          receiptDate: today,
          itemCode: prod?.itemCode || 'ANU-77-001',
          productName: prod?.productName || '어성초 77 수딩 토너 250ml',
          manufacturer: mfr.name || '한국콜마',
          lotNumber: 'LOT270115A',
          country: 'KR',
          claimType: '용기 누액',
          qualityStatus: '조사중',
          sharedWithManufacturer: true,
          consumerReplyNeeded: '필요',
          isCriticalClaim: false,
          claimDetails: '캡 결합부 미세 누액 확인 요청',
        }),
      });
      targetClaim = await cCreate.json().catch(() => null);
    }
    if (targetClaim?.id && !targetClaim?.manufacturerResponsePdf) {
      const pngBase64 = 'iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAAFUlEQVR42mNk+M9Qz0AEYBxVSF+FAAhKDveksOjmAAAAAElFTkSuQmCC';
      const byteChars = atob(pngBase64);
      const byteNums = new Array(byteChars.length);
      for (let i = 0; i < byteChars.length; i++) byteNums[i] = byteChars.charCodeAt(i);
      const pngBlob = new Blob([new Uint8Array(byteNums)], { type: 'image/png' });
      const fd = new FormData();
      fd.append('file', pngBlob, 'claim-response-sample.png');
      const upRes = await fetch(`${base}/api/claims/${targetClaim.id}/upload-response`, {
        method: 'POST',
        credentials: 'include',
        headers: xsrfOnly,
        body: fd,
      });
      uploadedUrl = await upRes.text().catch(() => '');
    }

    // 6. Announcement
    const annRes = await fetch(`${base}/api/announcements`, { credentials: 'include' });
    const annList = await annRes.json().catch(() => []);
    if (!Array.isArray(annList) || annList.length === 0) {
      await fetch(`${base}/api/announcements`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({
          title: '[전사 공지] 2027년 1Q QMS 기초정보 및 클레임 통합 이관 안내',
          content: '<p>품목 마스터·제조사·클레임 데이터 조회 및 입력이 QMS 시스템으로 일원화되었습니다.</p>',
          targetType: 'ALL',
          pinned: true,
        }),
      });
    }

    // 7. BOM Category
    const bcRes = await fetch(`${base}/api/admin/bom-categories`, { credentials: 'include' });
    const bcList = await bcRes.json().catch(() => []);
    if (!Array.isArray(bcList) || bcList.length === 0) {
      await fetch(`${base}/api/admin/bom-categories`, {
        method: 'POST',
        credentials: 'include',
        headers: jsonHeaders,
        body: JSON.stringify({ name: '1차 용기(병)', code: 'CONTAINER', active: true }),
      });
    }

    return { uploadedUrl, itemCode: prod?.itemCode || 'ANU-77-001' };
  }, BACKEND_URL);
}

async function snap(page, filename) {
  const out = path.join(screenshotsDir, filename);
  await page.waitForTimeout(350);
  await page.screenshot({ path: out, fullPage: false });
  const stat = fs.statSync(out);
  if (stat.size < 3000) {
    throw new Error(`Captured screenshot too small/blank: ${filename} (${stat.size} bytes)`);
  }
  console.log(`[capture-1q] OK ${filename} (${(stat.size / 1024).toFixed(1)} KB)`);
  return { filename, bytes: stat.size };
}

async function runCaptures() {
  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();
  const captured = [];

  try {
    // 1. Login Page
    await page.goto(FRONTEND_URL, { waitUntil: 'networkidle' });
    await page.locator('button[type="submit"]').first().waitFor({ state: 'visible' });
    captured.push(await snap(page, '01_login_page.png'));

    // 2a. SignUp Modal (HQ depts loaded)
    await page.locator('button').filter({ hasText: '회원가입하기' }).first().click();
    const signupModal = page.locator('body > .modal-overlay .modal-content');
    await signupModal.waitFor({ state: 'visible' });
    await page.waitForTimeout(600);
    captured.push(await snap(page, '02a_signup_hq_modal.png'));
    await signupModal.locator('button').filter({ hasText: '닫기' }).first().click();
    await page.waitForTimeout(250);

    // 3a. Find ID / Password Modal
    await page.locator('button').filter({ hasText: '아이디 찾기' }).first().click();
    await page.locator('.modal-overlay').first().waitFor({ state: 'visible', timeout: 5000 });
    await page.waitForTimeout(350);
    captured.push(await snap(page, '03a_find_password_modal.png'));
    await page.locator('.modal-overlay button').filter({ hasText: '닫기' }).first().click();
    await page.locator('.modal-overlay').waitFor({ state: 'hidden', timeout: 5000 }).catch(() => {});
    await page.waitForTimeout(250);

    // 3b. Password Reset Modal
    await page.locator('button').filter({ hasText: '비밀번호 재설정' }).first().click();
    await page.locator('.password-reset-modal').waitFor({ state: 'visible', timeout: 5000 });
    await page.waitForTimeout(350);
    captured.push(await snap(page, '03b_password_reset_modal.png'));
    await page.locator('.password-reset-modal button[aria-label="닫기"]').first().click();
    await page.locator('.password-reset-modal').waitFor({ state: 'hidden', timeout: 5000 }).catch(() => {});
    await page.waitForTimeout(250);

    // Login as Admin to seed data first
    await page.locator('input[placeholder*="아이디"], input[name="username"], input[type="text"]').first().fill(QA_USER);
    await page.locator('input[type="password"]').first().fill(QA_PASS);
    const [loginRes] = await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/auth/login'), { timeout: 15000 }).catch(() => null),
      page.locator('button[type="submit"]').first().click(),
    ]);
    console.log('[capture-1q] Login HTTP status:', loginRes ? loginRes.status() : 'NO_RESPONSE');
    await page.locator('.sidebar').waitFor({ state: 'visible', timeout: 20000 });
    await page.waitForTimeout(800);

    const seedMeta = await seed1QData(page);
    console.log('[capture-1q] Seeded metadata:', seedMeta);

    // 7. System Dashboard
    await page.reload({ waitUntil: 'networkidle' });
    await page.locator('.sidebar').waitFor({ state: 'visible', timeout: 15000 });
    await page.waitForTimeout(1000);
    captured.push(await snap(page, '07_dashboard_page.png'));

    // Also capture 2b SignUp Manufacturer Code Verified in clean incognito context
    const anonCtx = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const anonPage = await anonCtx.newPage();
    await anonPage.goto(FRONTEND_URL, { waitUntil: 'networkidle' });
    await anonPage.locator('button').filter({ hasText: '회원가입하기' }).first().click();
    const anonModal = anonPage.locator('body > .modal-overlay .modal-content');
    await anonModal.waitFor({ state: 'visible' });
    await anonModal.locator('button').filter({ hasText: '협력 제조사' }).first().click();
    await anonModal.locator('input[placeholder*="식별코드"]').first().fill('MFR-KOLMAR');
    await anonModal.locator('button').filter({ hasText: /^확인$/ }).first().click();
    await anonPage.waitForTimeout(700);
    captured.push(await snap(anonPage, '02b_signup_mfr_modal.png'));
    await anonCtx.close();

    // 4. User Management
    await openSidebarMenu(page, '사용자 승인 관리');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '04_user_management_page.png'));

    // 5a. Role Management + 5b Permission Matrix Modal
    await openSidebarMenu(page, '권한 관리');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '05a_role_management_page.png'));
    const roleEditBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /권한 설정|수정/ }).first();
    if (await roleEditBtn.isVisible().catch(() => false)) {
      await roleEditBtn.click();
    } else {
      await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규 권한 등록' }).first().click();
    }
    await page.waitForTimeout(600);
    captured.push(await snap(page, '05b_role_permission_modal.png'));
    const roleCloseBtn = page.locator('button').filter({ hasText: /닫기|취소/ }).last();
    if (await roleCloseBtn.isVisible().catch(() => false)) await roleCloseBtn.click();
    await page.waitForTimeout(300);

    // 6a. Access Log + 6b Audit Log
    await openSidebarMenu(page, '사용자 접근 로그');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '06a_access_log_page.png'));

    await openSidebarMenu(page, '시스템 변경 이력');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '06b_audit_log_page.png'));

    // 8a. Product List + 8b New Product + 8c Product Detail + 8d Packaging Spec Tab
    await openSidebarMenu(page, '제품코드 마스터');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '08a_product_list_page.png'));

    // 8b New Product Drawer/Popup
    await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규 제품 등록' }).first().click();
    await page.waitForTimeout(700);
    captured.push(await snap(page, '08b_product_create_drawer.png'));
    const closeProdNew = page.locator('.drawer-footer button').filter({ hasText: '닫기' }).last();
    if (await closeProdNew.isVisible().catch(() => false)) await closeProdNew.click();
    await clearUnsavedModalIfAny(page);
    await page.waitForTimeout(400);

    // 8c Open existing Product Detail Drawer
    const firstProdRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
    await firstProdRow.dblclick().catch(async () => {
      await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /상세|수정/ }).first().click();
    });
    await page.waitForTimeout(800);
    captured.push(await snap(page, '08c_product_detail_drawer.png'));

    // 8d Packaging Spec Tab inside ProductDrawer
    const packTabBtn = page.locator('button.drawer-tab-btn').filter({ hasText: '포장재 정보 및 사양서' }).first();
    if (await packTabBtn.isVisible().catch(() => false)) {
      await packTabBtn.click();
      await page.waitForTimeout(900);
      captured.push(await snap(page, '08d_product_packaging_spec_tab.png'));
    }
    const closeProdDetail = page.locator('.drawer-footer button').filter({ hasText: '닫기' }).last();
    if (await closeProdDetail.isVisible().catch(() => false)) await closeProdDetail.click();
    await clearUnsavedModalIfAny(page);
    await page.waitForTimeout(400);

    // 9a. Manufacturers + 9b Manufacturer Drawer
    await openSidebarMenu(page, '제조사 정보 관리');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '09a_manufacturer_management_page.png'));
    const mfrRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
    await mfrRow.dblclick().catch(async () => {
      await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규 제조사 등록' }).first().click();
    });
    await page.waitForTimeout(700);
    captured.push(await snap(page, '09b_manufacturer_detail_drawer.png'));
    const closeMfr = page.locator('.drawer-footer button').filter({ hasText: '닫기' }).last();
    if (await closeMfr.isVisible().catch(() => false)) await closeMfr.click();
    await clearUnsavedModalIfAny(page);
    await page.waitForTimeout(300);

    // 10a. Sales Channel + 10b Sales Channel Drawer
    await openSidebarMenu(page, '유통 채널 관리');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '10a_sales_channel_page.png'));
    const chEditBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '수정' }).first();
    if (await chEditBtn.isVisible().catch(() => false)) {
      await chEditBtn.click();
    } else {
      await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규 채널 등록' }).first().click();
    }
    await page.waitForTimeout(700);
    captured.push(await snap(page, '10b_sales_channel_drawer.png'));
    const closeCh = page.locator('button').filter({ hasText: '닫기' }).last();
    if (await closeCh.isVisible().catch(() => false)) await closeCh.click();
    await clearUnsavedModalIfAny(page);
    await page.waitForTimeout(300);

    // 11a-d. BOM Categories, BOM Master, Product BOM Inquiry, Brand Management
    await openSidebarMenu(page, 'BOM 유형 설정/관리');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '11a_bom_categories_page.png'));

    await openSidebarMenu(page, '구성품 BOM 마스터 관리');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '11b_bom_master_page.png'));

    await openSidebarMenu(page, ['제품코드별 포장재 조회', '포장재 조회', '제품별 포장재']);
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '11c_product_bom_inquiry_page.png'));

    await openSidebarMenu(page, ['브랜드 마스터 관리', '브랜드 관리']);
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '11d_brand_management_page.png'));

    // 12a. Claim Management + 12b Claim Drawer + 15a CommonFilePreviewModal + 12c Claim Mail Preview Modal
    await openSidebarMenu(page, '클레임 조회 및 입력');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '12a_claim_management_page.png'));

    const claimRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
    await claimRow.dblclick().catch(async () => {
      await page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '신규 클레임 접수' }).first().click();
    });
    await page.waitForTimeout(800);
    captured.push(await snap(page, '12b_claim_detail_drawer.png'));

    // 15a CommonFilePreviewModal from seeded Claim attachment thumbnail
    const previewImg = page.locator('img[alt="대체 보고서"]').first();
    if (await previewImg.isVisible().catch(() => false)) {
      await previewImg.scrollIntoViewIfNeeded();
      await previewImg.click();
      await page.waitForTimeout(700);
      captured.push(await snap(page, '15a_common_file_preview_modal.png'));
      const closePreview = page.locator('button').filter({ hasText: /닫기|✕/ }).last();
      if (await closePreview.isVisible().catch(() => false)) await closePreview.click();
      await page.waitForTimeout(300);
    }

    // 12c Claim Mail Preview Modal
    const claimMailBtn = page.locator('button').filter({ hasText: '메일 발송하기' }).first();
    if (await claimMailBtn.isVisible().catch(() => false) && (await claimMailBtn.isEnabled().catch(() => false))) {
      await claimMailBtn.scrollIntoViewIfNeeded();
      await claimMailBtn.click();
      await page.waitForTimeout(800);
      captured.push(await snap(page, '12c_claim_mail_preview_modal.png'));
      const closeClaimMail = page.locator('button').filter({ hasText: /닫기|취소/ }).last();
      if (await closeClaimMail.isVisible().catch(() => false)) await closeClaimMail.click();
      await page.waitForTimeout(300);
    }
    const closeClaimDrawer = page.locator('.drawer-footer button').filter({ hasText: '닫기' }).last();
    if (await closeClaimDrawer.isVisible().catch(() => false)) await closeClaimDrawer.click();
    await clearUnsavedModalIfAny(page);
    await page.waitForTimeout(300);

    // 13. Claim Dashboard
    await openSidebarMenu(page, '클레임 대시보드');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '13_claim_dashboard_page.png'));

    // 14a. Announcement Management + 14b Drawer + 14c Mail Preview Modal
    await openSidebarMenu(page, '전체공지');
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '14a_announcement_management_page.png'));

    const annEditBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: '수정' }).first();
    if (await annEditBtn.isVisible().catch(() => false)) {
      await annEditBtn.click();
      await page.waitForTimeout(700);
      captured.push(await snap(page, '14b_announcement_drawer.png'));
      const closeAnnDrawer = page.locator('button').filter({ hasText: /닫기|취소/ }).last();
      if (await closeAnnDrawer.isVisible().catch(() => false)) await closeAnnDrawer.click();
      await clearUnsavedModalIfAny(page);
      await page.waitForTimeout(300);
    }

    const annMailBtn = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container button').filter({ hasText: '메일' }).first();
    if ((await annMailBtn.count()) > 0) {
      await annMailBtn.scrollIntoViewIfNeeded().catch(() => {});
      await annMailBtn.click({ force: true });
      await page.waitForTimeout(800);
      captured.push(await snap(page, '14c_announcement_mail_preview_modal.png'));
      const closeAnnMail = page.locator('button').filter({ hasText: /닫기|취소/ }).last();
      if (await closeAnnMail.isVisible().catch(() => false)) await closeAnnMail.click();
      await page.waitForTimeout(300);
    }

    // 15b. API Docs & OpenAPI Center
    await openSidebarMenu(page, ['API 명세', 'API 문서']);
    await waitForGridOrIdle(page);
    captured.push(await snap(page, '15b_api_docs_page.png'));

    console.log(`\n[capture-1q] COMPLETED: ${captured.length} screenshots saved to ${screenshotsDir}`);
  } finally {
    await context.close();
    await browser.close();
  }
  return captured;
}

async function main() {
  ensureArtifactsReady();
  cleanupPorts();

  console.log('[capture-1q] Starting isolated CI backend (:8080) and Vite preview (:4173)...');
  const backendProc = spawn(
    'java',
    ['-jar', jarPath, '--spring.profiles.active=ci', '--com.example.ims.util.SystemStartupRunner.enabled=true'],
    { cwd: repoRoot, stdio: 'ignore', detached: false }
  );
  const viteBin = path.join(frontendDir, 'node_modules', 'vite', 'bin', 'vite.js');
  const frontendProc = spawn(
    process.execPath,
    [viteBin, 'preview', '--host', '0.0.0.0', '--port', '4173', '--strictPort'],
    { cwd: frontendDir, stdio: 'ignore', detached: false }
  );

  try {
    await waitForServers();
    console.log('[capture-1q] Servers ready. Running headless Playwright captures...');
    await runCaptures();
  } finally {
    console.log('[capture-1q] Cleaning up local CI servers...');
    killProcessTree(frontendProc);
    killProcessTree(backendProc);
    cleanupPorts();
  }
}

main().catch((err) => {
  console.error('[capture-1q] FAILED:', err);
  cleanupPorts();
  process.exit(1);
});
