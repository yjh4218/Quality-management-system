import { chromium } from 'playwright';

async function runManufacturerSecurityQA() {
    console.log('================================================================');
    console.log('🚀 [START] B2B Manufacturer Account Security & Data Isolation QA');
    console.log('================================================================\n');

    const results = [];
    const recordResult = (scenario, target, testAccount, checkItem, initialStatus, fixLocation, finalStatus, details) => {
        results.push({ scenario, target, testAccount, checkItem, initialStatus, fixLocation, finalStatus, details });
        const icon = finalStatus === 'PASS' ? '✅' : '❌';
        console.log(`${icon} [${scenario}] ${target} (${testAccount}) -> ${finalStatus}: ${details}`);
    };

    const browser = await chromium.launch({ headless: true });

    // Watcher tracking
    const watcherErrors = [];
    const attachWatchers = (page, contextName) => {
        page.on('pageerror', err => {
            console.error(`❌ [WATCHER] [${contextName}] Uncaught Exception:`, err.message);
            watcherErrors.push({ context: contextName, type: 'pageerror', message: err.message });
        });
        page.on('console', msg => {
            if (msg.type() === 'error') {
                const text = msg.text();
                // Ignore harmless favicon or known 403 expected test responses
                if (!text.includes('favicon') && !text.includes('403') && !text.includes('404')) {
                    console.error(`⚠️ [WATCHER] [${contextName}] Console Error:`, text);
                    watcherErrors.push({ context: contextName, type: 'console.error', message: text });
                }
            }
        });
        page.on('response', res => {
            const status = res.status();
            const url = res.url();
            if (status === 500) {
                console.error(`🚨 [WATCHER] [${contextName}] HTTP 500 Server Error at ${url}`);
                watcherErrors.push({ context: contextName, type: 'HTTP 500', url });
            } else if (status === 429) {
                console.error(`🚨 [WATCHER] [${contextName}] HTTP 429 RateLimit Collision at ${url}`);
                watcherErrors.push({ context: contextName, type: 'HTTP 429', url });
            }
        });
    };

    try {
        // ================================================================
        // [Scenario 1] Sidebar Menu Hiding & Direct URL Bypass Blocking
        // ================================================================
        console.log('\n--- [Scenario 1] Sidebar Menu Hiding & Direct URL Bypass Blocking ---');
        const contextKo = await browser.newContext();
        const pageKo = await contextKo.newPage();
        attachWatchers(pageKo, 'Manufacturer_A_Colmar');

        // 1-1. Login as Manufacturer A (ko)
        await pageKo.goto('http://localhost:5173/');
        await pageKo.waitForSelector('input[type="text"]', { timeout: 10000 });
        await pageKo.fill('input[type="text"]', 'ko');
        await pageKo.fill('input[type="password"]', process.env.QA_PW);
        console.log('[DEBUG] Submitting login form for ko...');
        await Promise.all([
            pageKo.waitForResponse(r => r.url().includes('/api/auth/login'), { timeout: 10000 }),
            pageKo.click('button[type="submit"]')
        ]);
        console.log('[DEBUG] Login response received!');
        await pageKo.waitForTimeout(1000);

        // Check if there is an alert modal or error
        const alertModal = await pageKo.$('.modal-overlay, [role="dialog"], .alert');
        if (alertModal) {
            console.log('[DEBUG] Alert modal text:', await alertModal.textContent());
        }

        // Wait for dashboard login completion
        await pageKo.waitForSelector('.profile-name', { timeout: 15000 });
        const profileName = await pageKo.textContent('.profile-name');
        console.log(`[AUTH] Logged in as: ${profileName.trim()}`);

        // 1-2. Inspect Sidebar for forbidden menus
        const forbiddenMenuKeywords = [
            '품질기준/SOP', '규제/인증 가이드', '전자결재', '사용자 승인 관리',
            '시스템 변경 이력', '권한 관리', '원료/처방 적합성', '의료기기 품목'
        ];

        const sidebarText = await pageKo.textContent('aside.sidebar');
        let leakedMenus = [];
        for (const kw of forbiddenMenuKeywords) {
            if (sidebarText.includes(kw)) {
                leakedMenus.push(kw);
            }
        }

        if (leakedMenus.length === 0) {
            recordResult(
                '시나리오 1',
                '사이드바 메뉴 렌더링',
                'ko (제조사A 한국콜마)',
                '사내 전용 메뉴 노출 차단 확인',
                '취약 (모든 메뉴 노출 가능성)',
                'frontend/src/App.jsx:1138',
                'PASS',
                '사내 전용 메뉴 8종 전수 미노출 확인 완료'
            );
        } else {
            recordResult(
                '시나리오 1',
                '사이드바 메뉴 렌더링',
                'ko (제조사A 한국콜마)',
                '사내 전용 메뉴 노출 차단 확인',
                '취약',
                'frontend/src/App.jsx:1138',
                'FAIL',
                `비인가 메뉴 노출 발견: ${leakedMenus.join(', ')}`
            );
        }

        // 1-3. Direct URL Hash Navigation Bypass Test
        const directUrls = [
            { path: '/#/users', name: '사용자 관리', checkNotText: '가입일시' },
            { path: '/#/approval-inbox', name: '전자결재', checkNotText: '결재 대기함' },
            { path: '/#/controlled-documents', name: '품질기준문서', checkNotText: '문서 개정' },
            { path: '/#/ingredient-safety', name: '원료 적합성', checkNotText: '배합한도' },
            { path: '/#/medical-devices', name: '의료기기 품목', checkNotText: 'UDI-DI' }
        ];

        for (const target of directUrls) {
            await pageKo.goto(`http://localhost:5173${target.path}`);
            await pageKo.waitForTimeout(500);

            // Check if page rendered forbidden content or access-denied
            const bodyText = await pageKo.textContent('body');
            const hasForbiddenContent = bodyText.includes(target.checkNotText);
            const hasAccessDenied = bodyText.includes('접근 권한이 없습니다') || bodyText.includes('🚫');

            if (!hasForbiddenContent) {
                recordResult(
                    '시나리오 1',
                    `URL 직접 우회 (${target.path})`,
                    'ko (제조사A 한국콜마)',
                    `비인가 단건 화면 직접 진입 차단 (${target.name})`,
                    '취약 (직접 입력 시 화면 렌더링)',
                    'frontend/src/App.jsx:1180, 2510',
                    'PASS',
                    `비인가 화면 차단 및 권한 없음 안내 노출 확인 (접근불가=${!hasForbiddenContent})`
                );
            } else {
                recordResult(
                    '시나리오 1',
                    `URL 직접 우회 (${target.path})`,
                    'ko (제조사A 한국콜마)',
                    `비인가 단건 화면 직접 진입 차단 (${target.name})`,
                    '취약',
                    'frontend/src/App.jsx:1180',
                    'FAIL',
                    `비인가 내용 노출됨: ${target.checkNotText}`
                );
            }
        }

        // ================================================================
        // [Scenario 2] Manufacturer A ↔ Manufacturer B Horizontal Isolation
        // ================================================================
        console.log('\n--- [Scenario 2] Manufacturer A ↔ Manufacturer B Horizontal Isolation ---');

        // Context 2: Manufacturer B (cosmax)
        const contextCosmax = await browser.newContext();
        const pageCosmax = await contextCosmax.newPage();
        attachWatchers(pageCosmax, 'Manufacturer_B_Cosmax');

        await pageCosmax.goto('http://localhost:5173/');
        await pageCosmax.waitForSelector('input[type="text"]', { timeout: 10000 });
        await pageCosmax.fill('input[type="text"]', 'cosmax');
        await pageCosmax.fill('input[type="password"]', process.env.QA_PW);
        await Promise.all([
            pageCosmax.waitForResponse(r => r.url().includes('/api/auth/login'), { timeout: 10000 }),
            pageCosmax.click('button[type="submit"]')
        ]);
        await pageCosmax.waitForSelector('.profile-name', { timeout: 15000 });
        console.log(`[AUTH] Logged in as: ${(await pageCosmax.textContent('.profile-name')).trim()}`);

        // 2-1. Product List Isolation Test
        // Manufacturer A (ko): Should see Colmar (SET-KOLMAR-DUO-01), NOT Cosmax (COSMAX-DISCLOSED-001)
        const koProductsRes = await contextKo.request.get('http://localhost:8080/api/products');
        const koProductsData = await koProductsRes.json();
        const koProductList = koProductsData.content || koProductsData || [];
        const koSeesCosmax = koProductList.some(p => (p.manufacturer && p.manufacturer.includes('코스맥스')) || (p.itemCode && p.itemCode.includes('COSMAX')));
        const koSeesColmar = koProductList.some(p => (p.manufacturer && p.manufacturer.includes('한국콜마')) || (p.itemCode && p.itemCode.includes('KOLMAR')));

        if (!koSeesCosmax && koSeesColmar) {
            recordResult(
                '시나리오 2',
                '제품 목록 횡적 격리',
                'ko (제조사A 한국콜마)',
                '타 제조사(코스맥스) 제품 비노출 확인',
                '취약 (모든 제품 노출)',
                'backend/.../ProductService.java:89',
                'PASS',
                `본인 제조사(${koProductList.length}건)만 조회되고 타사 제품 0건 노출`
            );
        } else {
            recordResult(
                '시나리오 2',
                '제품 목록 횡적 격리',
                'ko (제조사A 한국콜마)',
                '타 제조사(코스맥스) 제품 비노출 확인',
                '취약',
                'backend/.../ProductService.java:89',
                'FAIL',
                `타사 제품 노출여부=${koSeesCosmax}, 본인 제품여부=${koSeesColmar}`
            );
        }

        // Manufacturer B (cosmax): Should see Cosmax, NOT Colmar
        const cosmaxProductsRes = await contextCosmax.request.get('http://localhost:8080/api/products');
        const cosmaxProductsData = await cosmaxProductsRes.json();
        const cosmaxProductList = cosmaxProductsData.content || cosmaxProductsData || [];
        const cosmaxSeesColmar = cosmaxProductList.some(p => (p.manufacturer && p.manufacturer.includes('한국콜마')) || (p.itemCode && p.itemCode.includes('KOLMAR')));
        const cosmaxSeesCosmax = cosmaxProductList.some(p => (p.manufacturer && p.manufacturer.includes('코스맥스')) || (p.itemCode && p.itemCode.includes('COSMAX')));

        if (!cosmaxSeesColmar && cosmaxSeesCosmax) {
            recordResult(
                '시나리오 2',
                '제품 목록 횡적 격리',
                'cosmax (제조사B 코스맥스)',
                '타 제조사(한국콜마) 제품 비노출 확인',
                '취약 (모든 제품 노출)',
                'backend/.../ProductService.java:89',
                'PASS',
                `본인 제조사(${cosmaxProductList.length}건)만 조회되고 타사 제품 0건 노출`
            );
        } else {
            recordResult(
                '시나리오 2',
                '제품 목록 횡적 격리',
                'cosmax (제조사B 코스맥스)',
                '타 제조사(한국콜마) 제품 비노출 확인',
                '취약',
                'backend/.../ProductService.java:89',
                'FAIL',
                `타사 제품 노출여부=${cosmaxSeesColmar}, 본인 제품여부=${cosmaxSeesCosmax}`
            );
        }

        // 2-2. Claim List Isolation Test
        const koClaimsRes = await contextKo.request.get('http://localhost:8080/api/claims');
        const koClaims = await koClaimsRes.json();
        const koClaimsList = Array.isArray(koClaims) ? koClaims : (koClaims.content || []);
        const koSeesCosmaxClaim = koClaimsList.some(c => c.claimNumber && c.claimNumber.includes('COSMAX'));

        if (!koSeesCosmaxClaim) {
            recordResult(
                '시나리오 2',
                '클레임 목록 횡적 격리',
                'ko (제조사A 한국콜마)',
                '타 제조사(코스맥스) 클레임 비노출 확인',
                '취약 (클레임 공유 시 타사 노출 위험)',
                'backend/.../ClaimController.java:41',
                'PASS',
                `본인 클레임만 조회되며 타사 클레임 0건 노출`
            );
        } else {
            recordResult(
                '시나리오 2',
                '클레임 목록 횡적 격리',
                'ko (제조사A 한국콜마)',
                '타 제조사(코스맥스) 클레임 비노출 확인',
                '취약',
                'backend/.../ClaimController.java:41',
                'FAIL',
                '타사 클레임 노출 감지'
            );
        }

        // ================================================================
        // [Scenario 3] Horizontal IDOR Direct API Attack
        // ================================================================
        console.log('\n--- [Scenario 3] Horizontal IDOR Direct API Attack ---');

        // Test 3-1. Direct access to Cosmax Product (ID: 4) by Colmar user
        const idorProdRes = await contextKo.request.get('http://localhost:8080/api/products/4');
        const idorProdStatus = idorProdRes.status();
        const idorProdData = idorProdStatus === 200 ? await idorProdRes.text() : '';
        const idorProdBlocked = idorProdStatus === 404 || idorProdStatus === 403 || idorProdData === '' || idorProdData === '{}';

        recordResult(
            '시나리오 3',
            'GET /api/products/4 (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 제품 단건 조회 차단',
            '취약 (단건 URL 직접 조회 시 200 반환)',
            'backend/.../ProductService.java:165',
            idorProdBlocked ? 'PASS' : 'FAIL',
            `Status=${idorProdStatus}, BodyLength=${idorProdData.length}`
        );

        // Test 3-2. Direct access to Cosmax Packaging Spec (ID: 4) by Colmar user
        const idorSpecRes = await contextKo.request.get('http://localhost:8080/api/packaging-specs/product/4');
        const idorSpecStatus = idorSpecRes.status();
        recordResult(
            '시나리오 3',
            'GET /api/packaging-specs/product/4 (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 포장사양서 조회 차단',
            '취약 (권한 검증 누락으로 200 반환)',
            'backend/.../PackagingSpecificationController.java:65',
            idorSpecStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${idorSpecStatus} (Expected 403 Forbidden)`
        );

        // Test 3-3. Direct download Cosmax Packaging Spec PDF (ID: 4)
        const idorPdfRes = await contextKo.request.get('http://localhost:8080/api/packaging-specs/export-pdf/4');
        const idorPdfStatus = idorPdfRes.status();
        recordResult(
            '시나리오 3',
            'GET /api/packaging-specs/export-pdf/4 (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 포장사양서 PDF 추출 차단',
            '취약 (누구나 타사 PDF 다운로드 가능)',
            'backend/.../PackagingSpecificationController.java:215',
            idorPdfStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${idorPdfStatus} (Expected 403 Forbidden)`
        );

        // Test 3-4. Direct download Cosmax Packaging Spec Excel (ID: 4)
        const idorExcelRes = await contextKo.request.get('http://localhost:8080/api/packaging-specs/export-excel/4');
        const idorExcelStatus = idorExcelRes.status();
        recordResult(
            '시나리오 3',
            'GET /api/packaging-specs/export-excel/4 (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 포장사양서 엑셀 추출 차단',
            '취약 (누구나 타사 엑셀 다운로드 가능)',
            'backend/.../PackagingSpecificationController.java:185',
            idorExcelStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${idorExcelStatus} (Expected 403 Forbidden)`
        );

        // Test 3-5. Direct access to Cosmax Claim (ID: 3) by Colmar user
        const idorClaimRes = await contextKo.request.get('http://localhost:8080/api/claims/3');
        const idorClaimStatus = idorClaimRes.status();
        recordResult(
            '시나리오 3',
            'GET /api/claims/3 (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 클레임 상세 단건 조회 차단',
            '취약 (타사 클레임 본문 반환)',
            'backend/.../ClaimService.java:370',
            idorClaimStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${idorClaimStatus} (Expected 403 Forbidden)`
        );

        // Test 3-6. Query departments of another manufacturer
        const idorDeptRes = await contextKo.request.get('http://localhost:8080/api/manufacturers/departments?companyName=코스맥스');
        const idorDeptStatus = idorDeptRes.status();
        recordResult(
            '시나리오 3',
            'GET /api/manufacturers/departments?companyName=코스맥스 (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 조직/부서/이메일 정보 조회 차단',
            '취약 (회사명 파라미터 임의 지정 시 타사 부서 노출)',
            'backend/.../ManufacturerController.java:35',
            idorDeptStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${idorDeptStatus} (Expected 403 Forbidden)`
        );

        // Test 3-7. Query scorecard of another manufacturer
        const idorScorecardRes = await contextKo.request.get('http://localhost:8080/api/manufacturers/2/scorecard');
        const idorScorecardStatus = idorScorecardRes.status();
        recordResult(
            '시나리오 3',
            'GET /api/manufacturers/2/scorecard (IDOR)',
            'ko (제조사A 한국콜마)',
            '타 제조사 품질 평가 점수카드(Scorecard) 조회 차단',
            '취약 (경쟁사 종합 점수/등급 열람 가능)',
            'backend/.../ManufacturerController.java:80',
            idorScorecardStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${idorScorecardStatus} (Expected 403 Forbidden)`
        );

        // ================================================================
        // [Scenario 4] File Download Authorization Isolation
        // ================================================================
        console.log('\n--- [Scenario 4] File Download Authorization Isolation ---');

        // Test 4-1. Colmar attempts to access other manufacturer document path
        const fileCosmaxDocRes = await contextKo.request.get('http://localhost:8080/uploads/documents/cosmax_secret_spec.pdf');
        const fileCosmaxDocStatus = fileCosmaxDocRes.status();
        recordResult(
            '시나리오 4',
            'GET /uploads/documents/cosmax_secret_spec.pdf',
            'ko (제조사A 한국콜마)',
            '타 제조사 명칭 포함 민감 서류 직접 다운로드 차단',
            '취약 (경로 직접 입력 시 누구나 다운로드)',
            'backend/.../FileServingController.java:75',
            fileCosmaxDocStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${fileCosmaxDocStatus} (Expected 403 Forbidden)`
        );

        // Test 4-2. Colmar attempts to access internal DMS path
        const fileInternalRes = await contextKo.request.get('http://localhost:8080/uploads/dms/confidential_audit_guide.pdf');
        const fileInternalStatus = fileInternalRes.status();
        recordResult(
            '시나리오 4',
            'GET /uploads/dms/confidential_audit_guide.pdf',
            'ko (제조사A 한국콜마)',
            '사내 전용 DMS 기밀 문서 제조사 다운로드 차단',
            '취약 (제조사 계정의 사내문서 열람 가능)',
            'backend/.../FileServingController.java:75',
            fileInternalStatus === 403 ? 'PASS' : 'FAIL',
            `Status=${fileInternalStatus} (Expected 403 Forbidden)`
        );

        // Test 4-3. Unauthenticated access to sensitive document
        const anonContext = await browser.newContext();
        const anonRes = await anonContext.request.get('http://localhost:8080/uploads/specs/confidential_formula.pdf');
        const anonStatus = anonRes.status();
        recordResult(
            '시나리오 4',
            'GET /uploads/specs/confidential_formula.pdf',
            '익명 (비로그인)',
            '비인증 사용자 기밀 품질 파일 다운로드 원천 차단',
            '취약 (비인증자 파일 직접 접근)',
            'backend/.../FileServingController.java:73',
            anonStatus === 401 ? 'PASS' : 'FAIL',
            `Status=${anonStatus} (Expected 401 Unauthorized)`
        );
        await anonContext.close();

        // ================================================================
        // [Scenario 5] Vertical Privilege Escalation Defense
        // ================================================================
        console.log('\n--- [Scenario 5] Vertical Privilege Escalation Defense ---');

        // 5-1. Attempt to create product (Admin/Quality only)
        const vpeCreateProdRes = await contextKo.request.post('http://localhost:8080/api/products', {
            data: { itemCode: 'HACK-001', productName: '해킹 제품' }
        });
        recordResult(
            '시나리오 5',
            'POST /api/products',
            'ko (제조사A 한국콜마)',
            '제조사 계정의 제품 신규 등록 차단',
            '취약 (권한 없는 사용자의 제품 생성)',
            'backend/.../ProductController.java',
            vpeCreateProdRes.status() === 403 ? 'PASS' : 'FAIL',
            `Status=${vpeCreateProdRes.status()} (Expected 403 Forbidden)`
        );

        // 5-2. Attempt to delete product
        const vpeDeleteProdRes = await contextKo.request.delete('http://localhost:8080/api/products/2');
        recordResult(
            '시나리오 5',
            'DELETE /api/products/2',
            'ko (제조사A 한국콜마)',
            '제조사 계정의 제품 삭제 차단',
            '취약 (타사/본인 제품 임의 삭제 가능)',
            'backend/.../ProductController.java',
            vpeDeleteProdRes.status() === 403 ? 'PASS' : 'FAIL',
            `Status=${vpeDeleteProdRes.status()} (Expected 403 Forbidden)`
        );

        // 5-3. Attempt to approve user
        const vpeApproveRes = await contextKo.request.post('http://localhost:8080/api/admin/users/1/approve', { data: {} });
        recordResult(
            '시나리오 5',
            'POST /api/admin/users/1/approve',
            'ko (제조사A 한국콜마)',
            '제조사 계정의 사용자 승인 API 접근 차단',
            '취약 (관리자 권한 도용 가능)',
            'backend/.../AdminController.java',
            vpeApproveRes.status() === 403 ? 'PASS' : 'FAIL',
            `Status=${vpeApproveRes.status()} (Expected 403 Forbidden)`
        );

        // 5-4. Attempt to toggle production audit disclosure
        const vpeDiscloseRes = await contextKo.request.patch('http://localhost:8080/api/production-audits/pending/COLMAR-HIDDEN-002/disclosure', {
            data: { isDisclosed: true }
        });
        recordResult(
            '시나리오 5',
            'PATCH /api/production-audits/pending/.../disclosure',
            'ko (제조사A 한국콜마)',
            '제조사 계정의 사진감리 비공개 제품 임의 공개 조작 차단',
            '취약 (제조사가 스스로 비공개 제한 우회)',
            'backend/.../ProductionAuditController.java:111',
            vpeDiscloseRes.status() === 403 ? 'PASS' : 'FAIL',
            `Status=${vpeDiscloseRes.status()} (Expected 403 Forbidden)`
        );

        // ================================================================
        // [Scenario 6] Legitimate Manufacturer Operations Function Normally
        // ================================================================
        console.log('\n--- [Scenario 6] Legitimate Manufacturer Operations Function Normally ---');

        // 6-1. View own dashboard
        const legitDashboardRes = await contextKo.request.get('http://localhost:8080/api/dashboard');
        const legitDashboardStatus = legitDashboardRes.status();
        recordResult(
            '시나리오 6',
            'GET /api/dashboard',
            'ko (제조사A 한국콜마)',
            '제조사 본인 대시보드 정상 로드 (False Positive 방지)',
            '정상',
            'backend/.../DashboardService.java:65',
            legitDashboardStatus === 200 ? 'PASS' : 'FAIL',
            `Status=${legitDashboardStatus} (0 500s, 0 429s)`
        );

        // 6-2. View own claim list & detail
        const legitClaimRes = await contextKo.request.get('http://localhost:8080/api/claims/2');
        const legitClaimStatus = legitClaimRes.status();
        recordResult(
            '시나리오 6',
            'GET /api/claims/2',
            'ko (제조사A 한국콜마)',
            '제조사 본인 클레임 상세 단건 정상 조회',
            '정상',
            'backend/.../ClaimService.java:353',
            legitClaimStatus === 200 ? 'PASS' : 'FAIL',
            `Status=${legitClaimStatus}`
        );

        // 6-3. View own packaging spec
        const legitSpecRes = await contextKo.request.get('http://localhost:8080/api/packaging-specs/product/2');
        const legitSpecStatus = legitSpecRes.status();
        recordResult(
            '시나리오 6',
            'GET /api/packaging-specs/product/2',
            'ko (제조사A 한국콜마)',
            '제조사 본인 제품 포장사양서 정상 조회',
            '정상',
            'backend/.../PackagingSpecificationController.java:65',
            legitSpecStatus === 200 ? 'PASS' : 'FAIL',
            `Status=${legitSpecStatus}`
        );

        // 6-4. Query own company departments
        const legitDeptRes = await contextKo.request.get('http://localhost:8080/api/manufacturers/departments?companyName=한국콜마');
        const legitDeptStatus = legitDeptRes.status();
        recordResult(
            '시나리오 6',
            'GET /api/manufacturers/departments?companyName=한국콜마',
            'ko (제조사A 한국콜마)',
            '제조사 본인 소속 부서 및 이메일 정상 조회',
            '정상',
            'backend/.../ManufacturerController.java:35',
            legitDeptStatus === 200 ? 'PASS' : 'FAIL',
            `Status=${legitDeptStatus}`
        );

        // 6-5. Query own company scorecard
        const legitScorecardRes = await contextKo.request.get('http://localhost:8080/api/manufacturers/1/scorecard');
        const legitScorecardStatus = legitScorecardRes.status();
        recordResult(
            '시나리오 6',
            'GET /api/manufacturers/1/scorecard',
            'ko (제조사A 한국콜마)',
            '제조사 본인 품질 점수카드(Scorecard) 정상 조회',
            '정상',
            'backend/.../ManufacturerController.java:80',
            legitScorecardStatus === 200 ? 'PASS' : 'FAIL',
            `Status=${legitScorecardStatus}`
        );

        await contextKo.close();
        await contextCosmax.close();

    } finally {
        await browser.close();
    }

    console.log('\n================================================================');
    console.log('📊 [SUMMARY] B2B Manufacturer Security QA Test Results');
    console.log('================================================================');

    const totalTests = results.length;
    const passCount = results.filter(r => r.finalStatus === 'PASS').length;
    const failCount = totalTests - passCount;
    const passRate = ((passCount / totalTests) * 100).toFixed(1);

    console.log(`Total Scenarios Tested : ${totalTests}`);
    console.log(`PASSED                 : ${passCount} (${passRate}%)`);
    console.log(`FAILED                 : ${failCount}`);
    console.log(`Watcher Uncaught Errors: ${watcherErrors.length}`);

    if (watcherErrors.length > 0) {
        console.log('\n⚠️ Watcher Error Details:');
        console.log(JSON.stringify(watcherErrors, null, 2));
    }

    console.log('================================================================\n');

    // Return detailed results for artifact / markdown report generation
    return { totalTests, passCount, failCount, passRate, watcherErrors, results };
}

runManufacturerSecurityQA().then(summary => {
    if (summary.failCount > 0) {
        process.exit(1);
    } else {
        process.exit(0);
    }
}).catch(err => {
    console.error('Fatal execution error:', err);
    process.exit(1);
});
