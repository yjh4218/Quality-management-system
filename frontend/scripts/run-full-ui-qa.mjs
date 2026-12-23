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
const qaReportDir = path.join(repoRoot, 'qa-reports');
const screenshotDir = path.join(qaReportDir, 'full-qa-screenshots');
const outJsonPath = path.join(qaReportDir, 'full_ui_qa_results.json');

const BACKEND_URL = process.env.QA_BACKEND_URL || 'http://localhost:8080';
const FRONTEND_URL = process.env.QA_BASE_URL || 'http://localhost:4173';
const isWindows = process.platform === 'win32';
const QA_USER = process.env.QA_LOCAL_USERNAME || 'admin';
const QA_PASS = process.env.QA_LOCAL_PASSWORD;
if (!QA_PASS) throw new Error('QA_LOCAL_PASSWORD 환경변수를 지정하세요.');

function ensureArtifactsReady() {
  if (!fs.existsSync(jarPath)) {
    console.log('[full-qa] Building backend jar...');
    const mvnCmd = isWindows ? '.\\mvnw.cmd' : './mvnw';
    execSync(`${mvnCmd} package -DskipTests`, { cwd: backendDir, stdio: 'inherit' });
  }
  if (!fs.existsSync(distIndex)) {
    console.log('[full-qa] Building frontend dist...');
    execSync('npm run build', { cwd: frontendDir, stdio: 'inherit' });
  }
  fs.mkdirSync(screenshotDir, { recursive: true });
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
  for (let i = 0; i < 65; i++) {
    try {
      const [b, f] = await Promise.all([
        fetch(`${BACKEND_URL}/actuator/health`).catch((e) => ({ ok: false, err: String(e) })),
        fetch(FRONTEND_URL).catch((e) => ({ ok: false, err: String(e) })),
      ]);
      lastState = `backend=${b?.status || b?.err}, frontend=${f?.status || f?.err}`;
      if (b && b.ok && f && f.ok) {
        await new Promise((r) => setTimeout(r, 3500));
        return;
      }
    } catch (e) {
      lastState = String(e);
    }
    await new Promise((r) => setTimeout(r, 1500));
  }
  throw new Error(`[full-qa] Servers did not become ready (${lastState})`);
}

async function clearModals(page) {
  for (let i = 0; i < 4; i++) {
    const saveConfirm = page.locator('.save-confirm-modal-overlay');
    if (await saveConfirm.isVisible().catch(() => false)) {
      const cBtn = saveConfirm.locator('button').filter({ hasText: /취소|닫기/ }).first();
      if (await cBtn.isVisible().catch(() => false)) {
        await cBtn.click({ timeout: 2000 }).catch(() => {});
        await page.waitForTimeout(200);
        continue;
      }
    }
    const unsaved = page.locator('.unsaved-changes-modal-overlay');
    if (await unsaved.isVisible().catch(() => false)) {
      const btn = unsaved.locator('button').filter({ hasText: /저장하지 않고|버리|확인/ }).first();
      if (await btn.isVisible().catch(() => false)) {
        await btn.click({ timeout: 2000 }).catch(() => {});
        await page.waitForTimeout(250);
        continue;
      }
    }
    break;
  }
}

async function closeOverlays(page) {
  for (let i = 0; i < 4; i++) {
    await clearModals(page);
    const overlay = page.locator('body > .drawer-overlay, body > .modal-overlay, .drawer-overlay:visible, .modal-overlay:visible').last();
    if (!(await overlay.isVisible().catch(() => false))) break;
    const closeBtn = overlay.locator('button[aria-label="닫기"], button').filter({ hasText: /닫기|취소|×|✕/ }).first();
    if (await closeBtn.isVisible().catch(() => false)) {
      await closeBtn.click().catch(() => {});
    } else {
      await page.keyboard.press('Escape').catch(() => {});
    }
    await page.waitForTimeout(250);
    await clearModals(page);
  }
}

function sanitizeSlug(name) {
  return name.replace(/[^a-zA-Z0-9가-힣_-]+/g, '_').replace(/^_+|_+$/g, '').slice(0, 48);
}

async function saveShot(page, name) {
  const file = `${sanitizeSlug(name)}.png`;
  const full = path.join(screenshotDir, file);
  await page.screenshot({ path: full, fullPage: false }).catch(() => {});
  return `qa-reports/full-qa-screenshots/${file}`;
}

async function seedQaFixtures(page) {
  return page.evaluate(async () => {
    const xsrfMatch = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/);
    const xsrf = xsrfMatch ? decodeURIComponent(xsrfMatch[1]) : '';
    const hdr = { 'Content-Type': 'application/json', ...(xsrf ? { 'X-XSRF-TOKEN': xsrf } : {}) };

    // Ensure Brand & Manufacturer
    const brRes = await fetch('/api/brands', { credentials: 'include' });
    const brList = await brRes.json().catch(() => []);
    let brand = Array.isArray(brList) && brList.length > 0 ? brList[0] : null;
    if (!brand) {
      const r = await fetch('/api/brands', {
        method: 'POST', credentials: 'include', headers: hdr,
        body: JSON.stringify({ name: 'QA테스트브랜드', type: '스킨케어' }),
      });
      brand = await r.json().catch(() => ({ id: 1 }));
    }

    const mfrRes = await fetch('/api/manufacturers', { credentials: 'include' });
    const mfrList = await mfrRes.json().catch(() => []);
    let mfr = Array.isArray(mfrList) && mfrList.length > 0 ? mfrList[0] : null;
    if (!mfr) {
      const r = await fetch('/api/manufacturers', {
        method: 'POST', credentials: 'include', headers: hdr,
        body: JSON.stringify({
          name: '한국콜마', category: '화장품', identificationCode: 'MFR-KOLMAR',
          email: 'qa@kolmar.example.com', contactPerson: '김품질', active: true,
        }),
      });
      mfr = await r.json().catch(() => ({ id: 1, name: '한국콜마' }));
    }

    const chRes = await fetch('/api/admin/master-data/sales-channels', { credentials: 'include' });
    const chList = await chRes.json().catch(() => []);
    let ch = Array.isArray(chList) && chList.length > 0 ? chList[0] : null;
    if (!ch) {
      const r = await fetch('/api/admin/master-data/sales-channels', {
        method: 'POST', credentials: 'include', headers: hdr,
        body: JSON.stringify({ name: '올리브영(국내)', description: '국내 H&B', active: true }),
      });
      ch = await r.json().catch(() => ({ id: 1, name: '올리브영(국내)' }));
    }

    // Ensure at least 1 product (plus check existing weight values)
    const pRes = await fetch('/api/products?page=0&size=20', { credentials: 'include' });
    const pJson = await pRes.json().catch(() => ({}));
    const pList = pJson?.content || pJson?.data?.content || [];
    let prod = Array.isArray(pList) && pList.length > 0 ? pList[0] : null;
    if (!prod) {
      const r = await fetch('/api/products', {
        method: 'POST', credentials: 'include', headers: hdr,
        body: JSON.stringify({
          itemCode: 'QA-PRD-001',
          productName: 'QA 검증 수딩 토너 200ml',
          manufacturer: mfr?.name || '한국콜마',
          active: true,
          isMaster: true,
          weight: '250g',
          brand: { id: brand.id },
          manufacturerInfo: { id: mfr.id },
          channels: [{ id: ch.id }],
        }),
      });
      prod = await r.json().catch(() => null);
    }

    // Ensure at least 1 inbound quality record via import-template -> import
    const qRes = await fetch('/api/quality/inbound?page=0&size=20', { credentials: 'include' });
    const qJson = await qRes.json().catch(() => ({}));
    let qList = Array.isArray(qJson) ? qJson : (qJson?.content || qJson?.data?.content || []);
    if (!Array.isArray(qList) || qList.length === 0) {
      const tplRes = await fetch('/api/quality/import-template', { credentials: 'include' });
      if (tplRes.ok) {
        const blob = await tplRes.blob();
        const fd = new FormData();
        fd.append('file', blob, 'InboundImport_Template.xlsx');
        await fetch('/api/quality/import', {
          method: 'POST',
          credentials: 'include',
          headers: xsrf ? { 'X-XSRF-TOKEN': xsrf } : {},
          body: fd,
        }).catch(() => null);
        const q2Res = await fetch('/api/quality/inbound?page=0&size=20', { credentials: 'include' });
        const q2Json = await q2Res.json().catch(() => ({}));
        qList = Array.isArray(q2Json) ? q2Json : (q2Json?.content || q2Json?.data?.content || []);
      }
    }
    const inboundId = Array.isArray(qList) && qList.length > 0 ? qList[0].id : null;

    return {
      brandId: brand?.id,
      mfrId: mfr?.id,
      mfrName: mfr?.name || '한국콜마',
      channelId: ch?.id,
      productCount: pList.length,
      firstProductId: prod?.id || null,
      inboundCount: Array.isArray(qList) ? qList.length : 0,
      firstInboundId: inboundId,
    };
  });
}

async function auditActiveScreenLayout(page, label, viewportTag) {
  return page.evaluate(({ label, viewportTag }) => {
    const active = document.querySelector('.tab-page-wrapper.tab-active') || document.querySelector('.main-content') || document.body;
    const activeRect = active.getBoundingClientRect();
    const vw = window.innerWidth;
    const vh = window.innerHeight;
    const zoom = parseFloat(getComputedStyle(document.documentElement).zoom) || 1;

    const buttons = Array.from(active.querySelectorAll('button')).filter((b) => {
      const st = getComputedStyle(b);
      if (st.display === 'none' || st.visibility === 'hidden' || st.opacity === '0') return false;
      const r = b.getBoundingClientRect();
      return r.width > 0 && r.height > 0;
    });

    const btnInfo = buttons.map((b) => {
      const r = b.getBoundingClientRect();
      const text = (b.innerText || b.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim();
      const cls = String(b.className || '');
      const style = getComputedStyle(b);
      const inSearchContainer = Boolean(
        b.closest('.search-bar, .search-box, .filter-bar, .quality-search-filter, [class*="search"], [class*="filter"]')
      );
      const inToolbar = Boolean(b.closest('.toolbar, .grid-toolbar, [class*="toolbar"]'));
      const verticalWrap = (text.length >= 2 && text.length <= 14 && r.height > 44 && r.width < r.height * 1.4)
        || (b.scrollHeight > b.clientHeight + 4);
      const rightOverflow = r.right * zoom > vw + 2;
      return {
        text,
        left: Math.round(r.left),
        right: Math.round(r.right),
        top: Math.round(r.top),
        bottom: Math.round(r.bottom),
        width: Math.round(r.width),
        height: Math.round(r.height),
        inSearchContainer,
        inToolbar,
        verticalWrap,
        rightOverflow,
        whiteSpace: style.whiteSpace,
        cls: cls.slice(0, 80),
      };
    });

    // Rule 1: 초기화 / 조회(검색) buttons
    const resetBtn = btnInfo.find((b) => /^초기화$/.test(b.text) || b.text.includes('초기화'));
    const searchBtn = btnInfo.find((b) => /^(조회|검색|조회하기)$/.test(b.text) || (b.text.includes('조회') && !b.text.includes('상세') && !b.text.includes('이력')));

    // Rule 2: 신규 등록 / 저장 / 동기화 buttons
    const createBtn = btnInfo.find((b) => /신규|등록|추가|작성/.test(b.text) && !b.text.includes('서식'));
    const saveBtn = btnInfo.find((b) => /^저장$|일괄\s*저장|최종\s*저장/.test(b.text));
    const syncBtn = btnInfo.find((b) => /동기화|불러오기|WMS/.test(b.text));

    // Rule 3: 열고정 / 색상 범례 / 서식 설정 / 다운로드
    const auxBtns = btnInfo.filter((b) => /열\s*고정|고정\s*해제|범례|서식|다운로드|Excel|PDF|내보내기/.test(b.text));

    const violations = [];
    const relMidX = activeRect.left + activeRect.width * 0.45;
    const headerBottomThreshold = activeRect.top + 170;

    if (searchBtn) {
      if (resetBtn) {
        if (resetBtn.left >= searchBtn.left && Math.abs(resetBtn.top - searchBtn.top) < 30) {
          violations.push(`Rule1: 초기화(${resetBtn.left})가 조회(${searchBtn.left})보다 오른쪽에 있음`);
        }
        if (Math.abs(resetBtn.top - searchBtn.top) > 36) {
          violations.push(`Rule1: 초기화(top:${resetBtn.top})와 조회(top:${searchBtn.top}) 행 불일치`);
        }
      }
      if (searchBtn.top < activeRect.top + 95 && !searchBtn.inSearchContainer) {
        violations.push(`Rule1: 조회 버튼(${searchBtn.text}, top:${searchBtn.top})이 검색 필터 박스가 아닌 상단 헤더/툴바에 위치`);
      }
      if (searchBtn.right < relMidX) {
        violations.push(`Rule1: 조회 버튼(${searchBtn.text}, right:${searchBtn.right})이 우측 정렬이 아님`);
      }
    }

    for (const [role, b] of [['신규/등록', createBtn], ['저장', saveBtn], ['동기화', syncBtn]]) {
      if (!b) continue;
      if (b.top > headerBottomThreshold + 120) {
        violations.push(`Rule2: ${role}(${b.text}, top:${b.top})가 상단 헤더 영역 아래에 위치`);
      }
      if (b.right < activeRect.left + activeRect.width * 0.5) {
        violations.push(`Rule2: ${role}(${b.text}, right:${b.right})가 헤더 좌측에 치우침`);
      }
    }

    for (const b of auxBtns) {
      if (b.left > activeRect.left + activeRect.width * 0.72 && createBtn && Math.abs(b.top - createBtn.top) < 20) {
        violations.push(`Rule3: 보조 버튼(${b.text})이 우측 핵심 액션 영역과 혼재`);
      }
    }

    for (const b of btnInfo) {
      if (b.verticalWrap) {
        violations.push(`Rule4: 버튼 텍스트 세로 줄바꿈/잘림(${b.text}, ${b.width}x${b.height})`);
      }
      if (b.rightOverflow) {
        violations.push(`Rule4: 버튼 우측 뷰포트 넘침(${b.text}, right:${b.right}, vw:${vw})`);
      }
    }

    // Bottom pagination & grid bad text checks
    const pagingEl = active.querySelector('.ag-paging-panel, .pagination-container, [class*="paging"]');
    let pagingClipped = false;
    let pagingBottom = null;
    if (pagingEl) {
      const pr = pagingEl.getBoundingClientRect();
      if (pr.height > 0) {
        pagingBottom = Math.round(pr.bottom * zoom);
        if (pr.bottom * zoom > vh + 4) {
          pagingClipped = true;
          violations.push(`Rule4: 하단 페이지네이션 뷰포트 하단 잘림(bottom:${pagingBottom} > vh:${vh})`);
        }
      }
    }
    const pwResetBtn = btnInfo.find((b) => b.text.includes('비번 초기화'));
    const maxBtnRight = btnInfo.length ? Math.max(...btnInfo.map((b) => Math.round(b.right * zoom))) : 0;

    const cells = Array.from(active.querySelectorAll('.ag-cell, td'));
    const badCellSamples = [];
    for (const cell of cells) {
      const t = (cell.innerText || '').trim();
      if (!t) continue;
      if (/^(NaN|undefined|null|Invalid Date|\[object Object\])$/.test(t) || /\bNaN\b/.test(t)) {
        const colId = cell.getAttribute('col-id') || '';
        badCellSamples.push({ colId, text: t });
      }
    }

    const horizOverflow = document.documentElement.scrollWidth > window.innerWidth + 2;

    // Check raw/un-styled text loading indicators stuck
    const bodyText = (active.innerText || '').trim();
    const hScrollContainer = active.scrollWidth > active.clientWidth + 2;

    return {
      label,
      viewportTag,
      buttonCount: btnInfo.length,
      resetPos: resetBtn ? `${resetBtn.text} (${resetBtn.left},${resetBtn.top})` : '-',
      searchPos: searchBtn ? `${searchBtn.text} (${searchBtn.left},${searchBtn.top})` : '-',
      createPos: createBtn ? `${createBtn.text} (${createBtn.left},${createBtn.top})` : '-',
      savePos: saveBtn ? `${saveBtn.text} (${saveBtn.left},${saveBtn.top})` : '-',
      syncPos: syncBtn ? `${syncBtn.text} (${syncBtn.left},${syncBtn.top})` : '-',
      auxBtns: auxBtns.map((b) => `${b.text}(${b.left},${b.top})`),
      violations,
      pagingClipped,
      pagingBottom,
      pwResetRight: pwResetBtn ? Math.round(pwResetBtn.right * zoom) : null,
      maxBtnRight,
      horizOverflow,
      hScrollContainer,
      badCellSamples: badCellSamples.slice(0, 15),
      isEmptyText: bodyText.length < 15,
    };
  }, { label, viewportTag });
}

async function run() {
  ensureArtifactsReady();
  cleanupPorts();

  const backendProc = spawn(
    'java',
    ['-jar', jarPath, '--spring.profiles.active=ci', '--server.port=8080', '--com.example.ims.util.SystemStartupRunner.enabled=true'],
    { cwd: repoRoot, stdio: 'ignore', detached: false, windowsHide: true }
  );
  const viteBin = path.join(frontendDir, 'node_modules', 'vite', 'bin', 'vite.js');
  const frontendProc = spawn(
    process.execPath,
    [viteBin, 'preview', '--host', '0.0.0.0', '--port', '4173', '--strictPort'],
    { cwd: frontendDir, stdio: 'ignore', detached: false, windowsHide: true }
  );

  const report = {
    startedAt: new Date().toISOString(),
    screens: [],
    buttonViolations: [],
    dataSaveTests: [],
    mdiTabTest: null,
    consoleErrors: [],
    pageErrors: [],
    httpErrors: [],
    requestFailed: [],
    badCellsGlobal: [],
    narrow1024Overflow: [],
  };

  let browser;
  try {
    await waitForServers();
    console.log('[full-qa] Servers ready. Starting Playwright...');

    browser = await chromium.launch({ headless: true });
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const page = await context.newPage();

    let currentScreenLabel = 'Login';
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        const locUrl = msg.location?.()?.url || '';
        const isExpectedPreLoginAuth401 = currentScreenLabel === 'Login' && locUrl.includes('/api/auth/me');
        if (!isExpectedPreLoginAuth401) {
          report.consoleErrors.push({ screen: currentScreenLabel, text: msg.text() });
        }
      }
    });
    page.on('pageerror', (err) => {
      report.pageErrors.push({ screen: currentScreenLabel, text: String(err) });
    });
    page.on('response', (res) => {
      const isExpectedPreLoginAuth401 = currentScreenLabel === 'Login' && res.status() === 401 && res.url().includes('/api/auth/me');
      if (res.status() >= 400 && !res.url().includes('favicon') && !isExpectedPreLoginAuth401) {
        report.httpErrors.push({ screen: currentScreenLabel, status: res.status(), method: res.request().method(), url: res.url() });
      }
    });
    page.on('requestfailed', (req) => {
      report.requestFailed.push({ screen: currentScreenLabel, method: req.method(), url: req.url(), reason: req.failure()?.errorText || 'failed' });
    });

    // Login
    await page.goto(FRONTEND_URL, { waitUntil: 'networkidle' });
    await page.locator('input[placeholder*="아이디"], input[name="username"], input[type="text"]').first().fill(QA_USER);
    await page.locator('input[type="password"]').first().fill(QA_PASS);
    const [loginRes] = await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/auth/login'), { timeout: 15000 }).catch(() => null),
      page.locator('button[type="submit"]').first().click(),
    ]);
    console.log('[full-qa] Login HTTP status:', loginRes ? loginRes.status() : 'NO_RESPONSE');
    await page.locator('.sidebar').waitFor({ state: 'visible', timeout: 20000 });
    await page.waitForTimeout(800);

    const fixtures = await seedQaFixtures(page);
    console.log('[full-qa] Fixtures:', fixtures);
    await page.reload({ waitUntil: 'networkidle' });
    await page.locator('.sidebar').waitFor({ state: 'visible', timeout: 15000 });
    await page.waitForTimeout(800);

    // =========================================================================
    // [점검 1 & 3] 전 화면 버튼 위치 감사 (1440x900) + 콘솔/HTTP/NaN 감사
    // =========================================================================
    const openMenuByText = async (txt) => {
      await closeOverlays(page);
      const vis = page.locator('.sidebar .sidebar-item:visible').filter({ hasText: txt }).first();
      if ((await vis.count()) > 0 && (await vis.isVisible().catch(() => false))) {
        await vis.scrollIntoViewIfNeeded();
        await vis.click();
        await page.waitForTimeout(650);
        await clearModals(page);
        return true;
      }
      const headers = page.locator('button.sidebar-group-header');
      const hCount = await headers.count();
      for (let i = 0; i < hCount; i++) {
        const gh = headers.nth(i);
        if ((await gh.locator('.arrow.open').count()) === 0) {
          await gh.click();
          await page.waitForTimeout(140);
        }
        const cand = page.locator('.sidebar .sidebar-item:visible').filter({ hasText: txt }).first();
        if ((await cand.count()) > 0 && (await cand.isVisible().catch(() => false))) {
          await cand.scrollIntoViewIfNeeded();
          await cand.click();
          await page.waitForTimeout(650);
          await clearModals(page);
          return true;
        }
      }
      // Fallback: CommandPaletteModal (Ctrl+K)
      await page.keyboard.press('Control+k');
      await page.waitForTimeout(300);
      const cpInput = page.locator('input[placeholder*="메뉴"], input[placeholder*="검색"], input[placeholder*="화면명"]').last();
      if (await cpInput.isVisible().catch(() => false)) {
        await cpInput.fill(txt);
        await page.waitForTimeout(250);
        await page.keyboard.press('Enter');
        await page.waitForTimeout(650);
        await clearModals(page);
        return true;
      }
      return false;
    };

    const discoveredSet = new Set();
    const menuLabels = [];
    const groupHeaders = page.locator('button.sidebar-group-header');
    const gCount = await groupHeaders.count();
    for (let i = 0; i < gCount; i++) {
      const gh = groupHeaders.nth(i);
      if ((await gh.locator('.arrow.open').count()) === 0) {
        await gh.click();
        await page.waitForTimeout(140);
      }
      const visItems = page.locator('.sidebar .sidebar-item:visible');
      const vc = await visItems.count();
      for (let j = 0; j < vc; j++) {
        const txt = (await visItems.nth(j).innerText()).replace(/\s+/g, ' ').trim();
        if (txt && !discoveredSet.has(txt)) {
          discoveredSet.add(txt);
          menuLabels.push({ label: txt, via: 'sidebar' });
        }
      }
    }
    // Also ensure core registry screens not in default CI sidebar tree are covered
    const extraCoreMenus = [
      '입고 품질 관리', '성적서 요청 이력', '시장출하 적부판정 기록',
      '제품코드 마스터', '제품코드별 포장재 조회', '유통 채널 관리', '제조사 정보 관리',
      '클레임 조회 및 입력', '신제품 생산감리', '결재 대기함', '전체공지',
      '변경관리', '공급업체', '권한 관리', '사용자 승인 관리',
    ];
    for (const em of extraCoreMenus) {
      if (!menuLabels.some((m) => m.label.includes(em))) {
        menuLabels.push({ label: em, via: 'palette_or_sidebar' });
      }
    }
    console.log(`[full-qa] Discovered ${menuLabels.length} total audit screens.`);

    for (const item of menuLabels) {
      currentScreenLabel = item.label;
      await page.setViewportSize({ width: 1440, height: 900 });
      const opened = await openMenuByText(item.label);
      if (!opened) {
        console.warn(`[full-qa] Menu not opened: ${item.label}`);
        continue;
      }
      await page
        .locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row, .tab-page-wrapper.tab-active table tbody tr')
        .first()
        .waitFor({ state: 'visible', timeout: 2500 })
        .catch(() => null);
      await page.waitForTimeout(220);

      const res1440 = await auditActiveScreenLayout(page, item.label, '1440x900');

      // Also check 1280x800
      await page.setViewportSize({ width: 1280, height: 800 });
      await page.waitForTimeout(160);
      const res1280 = await auditActiveScreenLayout(page, item.label, '1280x800');

      // Also check 1024x768 horizontal overflow
      await page.setViewportSize({ width: 1024, height: 768 });
      await page.waitForTimeout(140);
      const overflow1024 = await page.evaluate(() => ({
        scrollWidth: document.documentElement.scrollWidth,
        innerWidth: window.innerWidth,
        overflow: document.documentElement.scrollWidth > window.innerWidth + 2,
      }));
      if (overflow1024.overflow) {
        report.narrow1024Overflow.push({ screen: item.label, ...overflow1024 });
      }

      await page.setViewportSize({ width: 1440, height: 900 });

      const combinedViolations = Array.from(new Set([...res1440.violations, ...res1280.violations]));
      let shotPath = '';
      if (combinedViolations.length > 0 || res1440.badCellSamples.length > 0) {
        shotPath = await saveShot(page, `audit_${item.label}`);
      }
      if (res1440.badCellSamples.length > 0) {
        report.badCellsGlobal.push({ screen: item.label, samples: res1440.badCellSamples, shotPath });
      }

      report.screens.push({
        label: item.label,
        res1440,
        res1280,
        overflow1024,
        combinedViolations,
        shotPath,
      });

      if (combinedViolations.length > 0) {
        report.buttonViolations.push({
          screen: item.label,
          resetPos: res1440.resetPos,
          searchPos: res1440.searchPos,
          createPos: res1440.createPos,
          savePos: res1440.savePos,
          violations: combinedViolations,
          shotPath,
        });
      }

      // Close active tab after 5 tabs to keep DOM clean
      const closeBtns = page.locator('.mdi-tab-bar .mdi-tab-close, .tab-bar .tab-close');
      if ((await closeBtns.count()) > 5) {
        await closeBtns.first().click().catch(() => {});
      }
    }

    // =========================================================================
    // [점검 2] 핵심 업무 화면 실제 데이터 입력·수정·저장 E2E 실측
    // =========================================================================
    await page.setViewportSize({ width: 1440, height: 900 });

    // --- Test 2.1: QualityManagementPage (입고 품질 관리) ---
    currentScreenLabel = '입고 품질 관리(저장검증)';
    await openMenuByText('입고 품질 관리');
    await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 8000 }).catch(() => {});
    await page.waitForTimeout(500);

    const testQualityDropdown = async (colId, colLabel, targetVal) => {
      const cell = page.locator(`.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row`).first().locator(`[col-id="${colId}"]`);
      const beforeText = (await cell.innerText().catch(() => '')).trim();
      await cell.scrollIntoViewIfNeeded();
      await cell.click();
      await page.waitForTimeout(350);

      const portal = page.locator('.portal-select-dropdown');
      const portalVisible = await portal.isVisible().catch(() => false);
      let optionClicked = false;
      let afterSelectText = '';
      let isYellowDirty = false;
      let dropdownRect = null;
      let cellRect = null;

      if (portalVisible) {
        cellRect = await cell.boundingBox();
        dropdownRect = await portal.boundingBox();
        const opt = portal.locator('.portal-select-option').filter({ hasText: targetVal }).first();
        if (await opt.isVisible().catch(() => false)) {
          await opt.click();
          optionClicked = true;
          await page.waitForTimeout(400);
        }
      }
      afterSelectText = (await cell.innerText().catch(() => '')).trim();
      const rowEl = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
      const rowInfo = await rowEl.evaluate((el) => ({
        cls: el.className,
        bg: getComputedStyle(el).backgroundColor,
      })).catch(() => ({ cls: '', bg: '' }));
      isYellowDirty = rowInfo.cls.includes('quality-row-dirty') || rowInfo.bg.includes('254, 249, 195');

      return {
        colId,
        colLabel,
        targetVal,
        beforeText,
        portalVisible,
        optionClicked,
        afterSelectText,
        immediateUpdated: afterSelectText.includes(targetVal),
        isYellowDirty,
        rowClass: rowInfo.cls,
        rowBg: rowInfo.bg,
        cellRect,
        dropdownRect,
      };
    };

    const qStepResult = await testQualityDropdown('inboundInspectionStatus', '입고검사 단계', '검사 중');
    const qResResult = await testQualityDropdown('inboundInspectionResult', '입고 검사 결과', '적합');
    const qCtrlResult = await testQualityDropdown('controlSampleStatus', '관리품 확인', '검사 중');
    const qFinalResult = await testQualityDropdown('finalInspectionResult', '완제품 검사 결과', '적합');

    const qDirtyShot = await saveShot(page, 'test_quality_after_dropdown');

    // Click 저장 button
    const saveBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /저장/ }).first();
    let batchSaveStatus = null;
    if (await saveBtn.isVisible().catch(() => false)) {
      const bp = page.waitForResponse((r) => r.url().includes('/api/quality/inbound/batch'), { timeout: 10000 }).catch(() => null);
      await saveBtn.click();
      await page.waitForTimeout(250);
      const confirmBtn = page.locator('.save-confirm-modal-overlay button, .modal-overlay button').filter({ hasText: /확인|저장|예|진행/ }).last();
      if (await confirmBtn.isVisible().catch(() => false)) {
        await confirmBtn.click().catch(() => {});
      }
      const saveRes = await bp;
      batchSaveStatus = saveRes ? saveRes.status() : 'NO_API_CALL';
    } else {
      batchSaveStatus = 'SAVE_BTN_NOT_FOUND';
    }
    await page.waitForTimeout(700);

    // Reload (F5) and reopen 입고 품질 관리 to verify DB persistence
    await page.reload({ waitUntil: 'networkidle' });
    await page.locator('.sidebar').waitFor({ state: 'visible', timeout: 15000 });
    await page.waitForTimeout(500);
    // Re-open sidebar groups
    for (let i = 0; i < (await page.locator('button.sidebar-group-header').count()); i++) {
      const gh = page.locator('button.sidebar-group-header').nth(i);
      if ((await gh.locator('.arrow.open').count()) === 0) await gh.click();
    }
    await openMenuByText('입고 품질 관리');
    await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 8000 }).catch(() => {});
    await page.waitForTimeout(500);

    const persistedStep = (await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().locator('[col-id="inboundInspectionStatus"]').innerText().catch(() => '')).trim();
    const persistedResult = (await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().locator('[col-id="inboundInspectionResult"]').innerText().catch(() => '')).trim();
    const qAfterF5Shot = await saveShot(page, 'test_quality_after_f5');

    // COA File Upload + Save test
    let coaUploadStatus = null;
    const fileInput = page.locator('.tab-page-wrapper.tab-active input[type="file"]').first();
    if ((await fileInput.count()) > 0) {
      const dummyPng = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAAFUlEQVR42mNk+M9Qz0AEYBxVSF+FAAhKDveksOjmAAAAAElFTkSuQmCC', 'base64');
      const [upRes] = await Promise.all([
        page.waitForResponse((r) => r.url().includes('/api/quality/inbound/upload-coa'), { timeout: 10000 }).catch(() => null),
        fileInput.setInputFiles({ name: 'qa-coa-sample.png', mimeType: 'image/png', buffer: dummyPng }),
      ]);
      coaUploadStatus = upRes ? upRes.status() : 'NO_UPLOAD_API';
      await page.waitForTimeout(500);
      if (await saveBtn.isVisible().catch(() => false)) {
        await Promise.all([
          page.waitForResponse((r) => r.url().includes('/api/quality/inbound/batch'), { timeout: 8000 }).catch(() => null),
          saveBtn.click(),
        ]);
      }
    } else {
      coaUploadStatus = 'NO_FILE_INPUT_IN_CELL';
    }

    report.dataSaveTests.push({
      module: '입고 품질 관리 (QualityManagementPage)',
      dropdowns: [qStepResult, qResResult, qCtrlResult, qFinalResult],
      batchSaveStatus,
      persistedAfterF5: { inboundInspectionStatus: persistedStep, inboundInspectionResult: persistedResult },
      coaUploadStatus,
      shots: [qDirtyShot, qAfterF5Shot],
    });

    // --- Test 2.2: ProductListPage (제품코드 마스터: NaN 점검 + 신규 등록 저장 + 포장사양서 저장/다운로드) ---
    currentScreenLabel = '제품코드 마스터(저장검증)';
    await openMenuByText('제품코드 마스터');
    await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first().waitFor({ state: 'visible', timeout: 8000 }).catch(() => {});
    await page.waitForTimeout(600);

    const productBadCells = await page.evaluate(() => {
      const cells = Array.from(document.querySelectorAll('.tab-page-wrapper.tab-active .ag-cell'));
      return cells
        .map((c) => ({ colId: c.getAttribute('col-id'), text: (c.innerText || '').trim() }))
        .filter((x) => /NaN|undefined|Invalid Date|\[object Object\]/.test(x.text));
    });
    const prodGridShot = await saveShot(page, 'test_products_grid');

    // Create new product via drawer
    let prodSaveStatus = null;
    try {
      const newProdBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /신규\s*제품|신규\s*등록/ }).first();
      if (await newProdBtn.isVisible().catch(() => false)) {
        await newProdBtn.click();
        await page.waitForTimeout(500);
        const drawer = page.locator('.drawer-overlay .drawer, .drawer-overlay').last();
        const itemCodeInput = drawer.locator('input[name="itemCode"], input[placeholder*="품목코드"]').first();
        const prodNameInput = drawer.locator('input[name="productName"], input[placeholder*="제품명"]').first();
        const testCode = `QA-${Date.now().toString().slice(-5)}`;
        if (await itemCodeInput.isVisible().catch(() => false)) await itemCodeInput.fill(testCode);
        if (await prodNameInput.isVisible().catch(() => false)) await prodNameInput.fill('QA 신규 등록 검증 제품');
        const selects = drawer.locator('select');
        const sCount = await selects.count();
        for (let i = 0; i < sCount; i++) {
          const opts = await selects.nth(i).locator('option').count();
          if (opts > 1) await selects.nth(i).selectOption({ index: 1 }).catch(() => {});
        }
        const pSaveBtn = drawer.locator('button').filter({ hasText: /저장/ }).first();
        if (await pSaveBtn.isVisible().catch(() => false)) {
          const [pr] = await Promise.all([
            page.waitForResponse((r) => r.url().includes('/api/products') && ['POST', 'PUT'].includes(r.request().method()), { timeout: 10000 }).catch(() => null),
            pSaveBtn.click(),
          ]);
          prodSaveStatus = pr ? pr.status() : 'NO_API_OR_VALIDATION';
        }
        await page.waitForTimeout(400);
        await closeOverlays(page);
      }
    } catch (e) {
      prodSaveStatus = `ERR:${e.message}`;
      await closeOverlays(page);
    }

    // Open first product detail & check packaging spec save + excel download (409 check)
    let specSaveStatus = null;
    let specDownloadStatus = null;
    try {
      await closeOverlays(page);
      const firstProdRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
      if (await firstProdRow.isVisible().catch(() => false)) {
        await firstProdRow.dblclick();
        await page.waitForTimeout(600);
        const drawer = page.locator('.drawer-overlay .drawer, .drawer-overlay').last();
        const pkgTab = drawer.locator('button').filter({ hasText: /포장재 정보|포장사양서/ }).first();
        if (await pkgTab.isVisible().catch(() => false)) {
          await pkgTab.click();
          await page.waitForTimeout(600);
          const dlBtn = drawer.locator('button').filter({ hasText: /Excel|엑셀|다운로드/ }).first();
          if (await dlBtn.isVisible().catch(() => false)) {
            const [dlRes] = await Promise.all([
              page.waitForResponse((r) => r.url().includes('/export'), { timeout: 10000 }).catch(() => null),
              dlBtn.click(),
            ]);
            specDownloadStatus = dlRes ? dlRes.status() : 'NO_DOWNLOAD_API';
          }
          const spSaveBtn = drawer.locator('button').filter({ hasText: /저장/ }).first();
          if (await spSaveBtn.isVisible().catch(() => false)) {
            const [sr] = await Promise.all([
              page.waitForResponse((r) => r.url().includes('/api/packaging-specs') || r.url().includes('/api/products'), { timeout: 10000 }).catch(() => null),
              spSaveBtn.click(),
            ]);
            specSaveStatus = sr ? sr.status() : 'NO_SAVE_API';
          }
        }
        await closeOverlays(page);
      }
    } catch (e) {
      specSaveStatus = specSaveStatus || `ERR:${e.message}`;
      await closeOverlays(page);
    }

    report.dataSaveTests.push({
      module: '제품코드 마스터 (ProductListPage)',
      productBadCells,
      prodSaveStatus,
      specSaveStatus,
      specDownloadStatus,
      shots: [prodGridShot],
    });

    // --- Test 2.3: MDI Tab Switching Persistence ---
    currentScreenLabel = 'MDI 탭 전환 유지 검증';
    await openMenuByText('입고 품질 관리');
    await page.waitForTimeout(600);
    const beforeTabCount = await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').count();

    await openMenuByText('제품코드 마스터');
    await page.waitForTimeout(600);
    const prodTabCount = await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').count();

    // Click existing tab header for 입고 품질 관리
    const qTabBtn = page.locator('.mdi-tab, .tab-item, [role="tab"]').filter({ hasText: '입고 품질 관리' }).first();
    let tabBtnFound = await qTabBtn.isVisible().catch(() => false);
    if (tabBtnFound) {
      await qTabBtn.click();
      await page.waitForTimeout(600);
    }
    const afterReturnCount = await page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').count();
    const noRowsVisible = await page.locator('.tab-page-wrapper.tab-active .ag-overlay-no-rows-center').isVisible().catch(() => false);
    const mdiShot = await saveShot(page, 'test_mdi_tab_return_quality');

    report.mdiTabTest = {
      beforeTabCount,
      prodTabCount,
      tabBtnFound,
      afterReturnCount,
      noRowsVisible,
      preserved: tabBtnFound && afterReturnCount === beforeTabCount && !noRowsVisible,
      shot: mdiShot,
    };

    // --- Test 2.4: Claim, ProductionAudit, Manufacturer, SalesChannel, Role Save ---
    currentScreenLabel = '클레임 조회 및 입력(저장검증)';
    await openMenuByText('클레임 조회 및 입력');
    await page.waitForTimeout(600);
    let claimSaveStatus = null;
    const newClaimBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /신규|클레임 접수/ }).first();
    if (await newClaimBtn.isVisible().catch(() => false)) {
      await newClaimBtn.click();
      await page.waitForTimeout(500);
      const cd = page.locator('.drawer-overlay .drawer, .drawer-overlay').last();
      const cItem = cd.locator('input[name="itemCode"], input[placeholder*="품목코드"]').first();
      const cProd = cd.locator('input[name="productName"], input[placeholder*="제품명"]').first();
      const cMfr = cd.locator('input[name="manufacturer"], input[placeholder*="제조사"]').first();
      if (await cItem.isVisible().catch(() => false)) await cItem.fill('QA-PRD-001');
      if (await cProd.isVisible().catch(() => false)) await cProd.fill('QA 클레임 테스트 제품');
      if (await cMfr.isVisible().catch(() => false)) await cMfr.fill(fixtures.mfrName || '한국콜마');
      const cSave = cd.locator('button').filter({ hasText: /저장/ }).first();
      if (await cSave.isVisible().catch(() => false)) {
        const [cr] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/api/claims') && ['POST', 'PUT'].includes(r.request().method()), { timeout: 10000 }).catch(() => null),
          cSave.click(),
        ]);
        claimSaveStatus = cr ? cr.status() : 'NO_API_OR_VALIDATION';
      }
      await closeOverlays(page);
    }
    report.dataSaveTests.push({ module: '클레임 조회 및 입력 (ClaimManagementPage)', claimSaveStatus });

    currentScreenLabel = '신제품 생산감리(저장검증)';
    await openMenuByText('신제품 생산감리');
    await page.waitForTimeout(700);
    let auditSaveStatus = null;
    const newAuditBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /신규|감리 등록/ }).first();
    if (await newAuditBtn.isVisible().catch(() => false)) {
      await newAuditBtn.click();
      await page.waitForTimeout(500);
      const ad = page.locator('.drawer-overlay .drawer, .drawer-overlay').last();
      const aCode = ad.locator('input[name="itemCode"], input[placeholder*="품목코드"]').first();
      const aName = ad.locator('input[name="productName"], input[placeholder*="제품명"]').first();
      if (await aCode.isVisible().catch(() => false)) await aCode.fill('QA-PRD-001');
      if (await aName.isVisible().catch(() => false)) await aName.fill('QA 감리 테스트 제품');
      const aSave = ad.locator('button').filter({ hasText: /저장/ }).first();
      if (await aSave.isVisible().catch(() => false)) {
        const [ar] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/api/production-audits') && ['POST', 'PUT'].includes(r.request().method()), { timeout: 10000 }).catch(() => null),
          aSave.click(),
        ]);
        auditSaveStatus = ar ? ar.status() : 'NO_API_OR_VALIDATION';
      }
      await closeOverlays(page);
    }
    report.dataSaveTests.push({ module: '신제품 생산감리 (ProductionAuditPage)', auditSaveStatus });

    currentScreenLabel = '제조사 정보 관리(저장검증)';
    await openMenuByText('제조사 정보 관리');
    await page.waitForTimeout(600);
    let mfrSaveStatus = null;
    const firstMfrRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
    if (await firstMfrRow.isVisible().catch(() => false)) {
      await firstMfrRow.dblclick();
      await page.waitForTimeout(500);
      const md = page.locator('.drawer-overlay .drawer, .drawer-overlay').last();
      const mSave = md.locator('button').filter({ hasText: /저장/ }).first();
      if (await mSave.isVisible().catch(() => false)) {
        const [mr] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/api/manufacturers') && ['POST', 'PUT'].includes(r.request().method()), { timeout: 10000 }).catch(() => null),
          mSave.click(),
        ]);
        mfrSaveStatus = mr ? mr.status() : 'NO_API';
      }
      await closeOverlays(page);
    }
    report.dataSaveTests.push({ module: '제조사 정보 관리 (ManufacturerManagementPage)', mfrSaveStatus });

    currentScreenLabel = '유통 채널 관리(저장검증)';
    await openMenuByText('유통 채널 관리');
    await page.waitForTimeout(600);
    let channelSaveStatus = null;
    const firstChRow = page.locator('.tab-page-wrapper.tab-active .ag-center-cols-container .ag-row').first();
    if (await firstChRow.isVisible().catch(() => false)) {
      await firstChRow.dblclick();
      await page.waitForTimeout(500);
      const chd = page.locator('.drawer-overlay .drawer, .drawer-overlay').last();
      const chSave = chd.locator('button').filter({ hasText: /저장/ }).first();
      if (await chSave.isVisible().catch(() => false)) {
        const [chr] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/sales-channels') && ['POST', 'PUT'].includes(r.request().method()), { timeout: 10000 }).catch(() => null),
          chSave.click(),
        ]);
        channelSaveStatus = chr ? chr.status() : 'NO_API';
      }
      await closeOverlays(page);
    }
    report.dataSaveTests.push({ module: '유통 채널 관리 (SalesChannelManagement)', channelSaveStatus });

    currentScreenLabel = '권한 관리(저장검증)';
    await openMenuByText('권한 관리');
    await page.waitForTimeout(500);
    let roleSaveStatus = null;
    const roleEditBtn = page.locator('.tab-page-wrapper.tab-active button').filter({ hasText: /권한 설정|수정/ }).first();
    if (await roleEditBtn.isVisible().catch(() => false)) {
      await roleEditBtn.click();
      await page.waitForTimeout(500);
      const rSave = page.locator('body > .modal-overlay button, .modal-content button').filter({ hasText: /^저장$/ }).first();
      if (await rSave.isVisible().catch(() => false)) {
        const [rr] = await Promise.all([
          page.waitForResponse((r) => r.url().includes('/api/admin/roles'), { timeout: 10000 }).catch(() => null),
          rSave.click(),
        ]);
        roleSaveStatus = rr ? rr.status() : 'NO_API';
      }
      await page.waitForTimeout(300);
    }
    report.dataSaveTests.push({ module: '권한 관리 (RoleManagementPage)', roleSaveStatus });

    // --- Test 2.5: Explicit query checks (Approval / Announcements / ChangeControl / Supplier) ---
    const queryChecks = await page.evaluate(async () => {
      const urls = [
        '/api/approvals/pending?page=0&size=20',
        '/api/announcements',
        '/api/quality/change-controls/requests?page=0&size=20&startDate=2026-09-17&endDate=2026-12-17',
        '/api/quality/suppliers/qualifications?page=0&size=20',
      ];
      const out = [];
      for (const u of urls) {
        const r = await fetch(u, { credentials: 'include' }).catch((e) => ({ status: 0, err: String(e) }));
        out.push({ url: u, status: r.status });
      }
      return out;
    });
    report.queryChecks = queryChecks;

    await context.close();
  } finally {
    report.finishedAt = new Date().toISOString();
    fs.writeFileSync(outJsonPath, JSON.stringify(report, null, 2), 'utf-8');
    if (browser) await browser.close().catch(() => {});
    killProcessTree(frontendProc);
    killProcessTree(backendProc);
    cleanupPorts();
  }

  console.log(`[full-qa] DONE. Screens=${report.screens.length}, ButtonViolations=${report.buttonViolations.length}, HttpErrors=${report.httpErrors.length}, ConsoleErrors=${report.consoleErrors.length}`);
  console.log(`[full-qa] Report JSON: ${outJsonPath}`);
}

run().catch((err) => {
  console.error('[full-qa] FATAL:', err);
  process.exit(1);
});
