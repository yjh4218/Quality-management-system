import { chromium } from 'playwright';
import { BASE_URL, BACKEND_URL, ADMIN_PASSWORD } from './helpers/env.mjs';

async function runComprehensiveQA() {
    console.log('================================================================');
    console.log('🚀 [START] Comprehensive QA Suite: Phase 0 to Phase 4 Verification');
    console.log('================================================================\n');

    const results = [];
    const recordResult = (phase, testName, target, initialStatus, fixLocation, finalStatus, details) => {
        results.push({ phase, testName, target, initialStatus, fixLocation, finalStatus, details });
        const icon = finalStatus === 'PASS' ? '✅' : '❌';
        console.log(`${icon} [${phase}] ${testName} -> ${finalStatus}: ${details}`);
    };

    const browser = await chromium.launch({ headless: true });
    const context = await browser.newContext();
    const page = await context.newPage();

    // 5대 공통 자동 감시기 (Watchers)
    const watcherErrors = [];
    page.on('pageerror', err => {
        console.error('❌ [WATCHER] Uncaught Exception:', err.message);
        watcherErrors.push({ type: 'pageerror', message: err.message });
    });
    page.on('console', msg => {
        if (msg.type() === 'error') {
            const text = msg.text();
            if (!text.includes('favicon') && !text.includes('403') && !text.includes('404') && !text.includes('409')) {
                console.error('⚠️ [WATCHER] Console Error:', text);
                watcherErrors.push({ type: 'console.error', message: text });
            }
        }
    });
    page.on('response', res => {
        const status = res.status();
        const url = res.url();
        if (status === 500) {
            console.error(`🚨 [WATCHER] HTTP 500 at ${url}`);
            watcherErrors.push({ type: 'HTTP 500', url });
        } else if (status === 429) {
            console.error(`🚨 [WATCHER] HTTP 429 RateLimit at ${url}`);
            watcherErrors.push({ type: 'HTTP 429', url });
        }
    });

    const API_BASE = BACKEND_URL;

    try {
        // Step 1: Admin Login via Browser UI
        console.log('\n--- [Step 1] Admin Authentication ---');
        await page.goto(BASE_URL + '/');
        await page.waitForSelector('input[type="text"]', { timeout: 10000 });
        await page.fill('input[type="text"]', 'admin');
        await page.fill('input[type="password"]', ADMIN_PASSWORD);
        
        const [loginRes] = await Promise.all([
            page.waitForResponse(r => r.url().includes('/api/auth/login') && r.status() === 200, { timeout: 10000 }),
            page.click('button[type="submit"]')
        ]);
        console.log('✅ Admin login succeeded via browser UI.');
        await page.waitForTimeout(1000);

        // Extract session cookies from browser context
        const cookies = await context.cookies();
        console.log('[DEBUG] Extracted cookies count:', cookies.length);
        const cookieHeader = cookies.map(c => `${c.name}=${c.value}`).join('; ');
        console.log('[DEBUG] Cookie Header:', cookieHeader);

        const apiHeaders = { 
            'Cookie': cookieHeader,
            'Origin': `${BASE_URL}`,
            'Referer': `${BASE_URL}/`
        };

        const apiGet = (path) => context.request.get(`${API_BASE}${path}`, { headers: apiHeaders });
        const apiPost = (path, data) => context.request.post(`${API_BASE}${path}`, { headers: apiHeaders, data });
        const apiPut = (path, data) => context.request.put(`${API_BASE}${path}`, { headers: apiHeaders, data });
        const apiDelete = (path) => context.request.delete(`${API_BASE}${path}`, { headers: apiHeaders });

        // ================================================================
        // [Phase 0] 포장사양서 다운로드 및 순환 참조 400 해결 검증
        // ================================================================
        console.log('\n--- [Phase 0] Packaging Spec Download & Circular Reference Fix ---');

        // 0-1. Get Product List to locate KOLMAR-MASTER-001 or PARENT-001
        let kolmarMaster = null;
        const prodListRes = await apiGet('/api/products');
        if (prodListRes.status() === 200) {
            const rawProds = await prodListRes.json();
            const prods = Array.isArray(rawProds) ? rawProds : (rawProds.content || []);
            const kolmarMasterSummary = prods.find(p => p.itemCode === 'KOLMAR-MASTER-001') || prods[0];

            if (kolmarMasterSummary) {
                // Fetch full entity
                const fullKolmarRes = await apiGet(`/api/products/${kolmarMasterSummary.id}`);
                kolmarMaster = await fullKolmarRes.json();

                // 0-2. Test Excel Export
                const excelRes = await apiGet(`/api/packaging-specs/export-excel/${kolmarMaster.id}`);
                const excelStatus = excelRes.status();
                const excelContentType = excelRes.headers()['content-type'] || '';
                const excelBody = await excelRes.body();
                if (excelStatus === 200 && excelBody.length > 500) {
                    recordResult('Phase 0', '포장사양서 엑셀 다운로드 (HTTP 200 & 바이너리 정상)', kolmarMaster.itemCode, 'FAIL(500/취소)', 'PackagingSpecificationController.java / PackagingSpecExportService.java', 'PASS', `Status: 200, Size: ${excelBody.length} bytes, Type: ${excelContentType}`);
                } else {
                    recordResult('Phase 0', '포장사양서 엑셀 다운로드', kolmarMaster.itemCode, 'FAIL', 'PackagingSpecificationController.java', 'FAIL', `Status: ${excelStatus}, Size: ${excelBody.length}`);
                }

                // 0-3. Test PDF Export
                const pdfRes = await apiGet(`/api/packaging-specs/export-pdf/${kolmarMaster.id}`);
                const pdfStatus = pdfRes.status();
                const pdfContentType = pdfRes.headers()['content-type'] || '';
                const pdfBody = await pdfRes.body();
                if (pdfStatus === 200 && pdfBody.length > 500) {
                    recordResult('Phase 0', '포장사양서 PDF 다운로드 (HTTP 200 & 바이너리 정상)', kolmarMaster.itemCode, 'FAIL(500/취소)', 'PackagingSpecificationController.java / PackagingSpecExportService.java', 'PASS', `Status: 200, Size: ${pdfBody.length} bytes, Type: ${pdfContentType}`);
                } else {
                    recordResult('Phase 0', '포장사양서 PDF 다운로드', kolmarMaster.itemCode, 'FAIL', 'PackagingSpecificationController.java', 'FAIL', `Status: ${pdfStatus}, Size: ${pdfBody.length}`);
                }

                // 0-4. Test Updating product with parentItemCode (Circular reference fix)
                // Updating product to have parentItemCode: 'PARENT-001' must NOT throw 400 Bad Request!
                const updatePayload = {
                    ...kolmarMaster,
                    parentItemCode: 'PARENT-001'
                };
                const updateRes = await apiPut(`/api/products/${kolmarMaster.id}`, updatePayload);
                const updateStatus = updateRes.status();
                const updateBody = await updateRes.text();
                if (updateStatus === 200) {
                    recordResult('Phase 0', '품목 일괄/단건 저장 시 순환 참조 400 방어', kolmarMaster.itemCode, 'FAIL(400 Bad Request)', 'ProductService.java (validateNoCircularParentReference)', 'PASS', `Status: 200 OK, parentItemCode 'PARENT-001' 저장 성공`);
                } else {
                    recordResult('Phase 0', '품목 일괄/단건 저장 시 순환 참조 400 방어', kolmarMaster.itemCode, 'FAIL', 'ProductService.java', 'FAIL', `Status: ${updateStatus}, Response: ${updateBody.slice(0, 200)}`);
                }

                // 0-5. Test self-referencing cycle rejection (Positive security validation)
                const selfCyclePayload = {
                    ...kolmarMaster,
                    parentItemCode: kolmarMaster.itemCode
                };
                const selfCycleRes = await apiPut(`/api/products/${kolmarMaster.id}`, selfCyclePayload);
                const selfCycleStatus = selfCycleRes.status();
                const selfCycleBody = await selfCycleRes.text();
                if (selfCycleStatus === 400 && (selfCycleBody.includes('자기 자신') || selfCycleBody.includes('순환 참조') || selfCycleBody.includes('상위품목'))) {
                    recordResult('Phase 0', '자기 자신을 상위품목 지정 시 400 방어 검증', kolmarMaster.itemCode, 'UNKNOWN', 'ProductService.java (validateNoCircularParentReference)', 'PASS', `Status: 400 Bad Request 올바르게 차단됨 (Message: ${selfCycleBody.slice(0, 100)})`);
                } else {
                    recordResult('Phase 0', '자기 자신을 상위품목 지정 시 400 방어 검증', kolmarMaster.itemCode, 'FAIL', 'ProductService.java', 'FAIL', `Status: ${selfCycleStatus}, Response: ${selfCycleBody.slice(0, 100)}`);
                }
            }
        }

        // ================================================================
        // [Phase 1] 오류 → 버그리포트 자동/수동 반영 파이프라인 검증
        // ================================================================
        console.log('\n--- [Phase 1] Error -> Bug Report Pipeline Verification ---');

        // 1-1. Authenticated Bug Report Submission
        const authBugReport = {
            screenName: '품목관리 (ProductDrawer)',
            url: `${BASE_URL}/#/products`,
            errorCategory: 'API_400_SAVE_ERROR',
            description: '[QA E2E 테스트] 품목 정보 저장 유효성 오류 감지 보고',
            steps: '1. 품목 Drawer 열기\n2. 규격 정보 수정\n3. 저장 버튼 클릭',
            serverError: '{"status": 400, "message": "Simulated E2E Warning"}',
            severity: 'HIGH'
        };
        const authBugRes = await apiPost('/api/bug-reports', authBugReport);
        const authBugStatus = authBugRes.status();
        const authBugData = await authBugRes.json();
        if (authBugStatus === 200 && authBugData.id && authBugData.reporterUsername === 'admin') {
            recordResult('Phase 1', '인증 사용자 버그리포트 자동/수동 접수 및 SecurityContext 연동', 'POST /api/bug-reports', 'FAIL', 'BugReportController.java / BugReportService.java', 'PASS', `Report ID: ${authBugData.id}, Reporter: ${authBugData.reporterUsername}, Status: ${authBugData.status}`);
        } else {
            recordResult('Phase 1', '인증 사용자 버그리포트 자동/수동 접수', 'POST /api/bug-reports', 'FAIL', 'BugReportController.java', 'FAIL', `Status: ${authBugStatus}, Data: ${JSON.stringify(authBugData)}`);
        }

        // 1-2. Anonymous Bug Report Submission (No Auth Context)
        const unauthBrowserContext = await browser.newContext();
        const unauthBugReport = {
            screenName: '로그인 화면 (LoginPage)',
            url: `${BASE_URL}/#/login`,
            errorCategory: 'RUNTIME',
            description: '[QA E2E 테스트] 익명 로그인 전역 런타임 오류 자동 리포트',
            steps: 'Uncaught TypeError: Cannot read properties of undefined',
            serverError: 'Client Runtime Crash',
            severity: 'CRITICAL'
        };
        const anonBugRes = await unauthBrowserContext.request.post(`${API_BASE}/api/bug-reports`, { data: unauthBugReport });
        const anonBugStatus = anonBugRes.status();
        const anonBugData = await anonBugRes.json();
        if (anonBugStatus === 200 && anonBugData.id && anonBugData.reporterUsername === 'ANONYMOUS_USER') {
            recordResult('Phase 1', '익명 사용자 런타임 오류 안전 접수 (ANONYMOUS_USER 기본값)', 'POST /api/bug-reports', 'FAIL', 'BugReportController.java / BugReportService.java', 'PASS', `Report ID: ${anonBugData.id}, Reporter: ${anonBugData.reporterUsername}, Name: ${anonBugData.reporterName}`);
        } else {
            recordResult('Phase 1', '익명 사용자 런타임 오류 안전 접수', 'POST /api/bug-reports', 'FAIL', 'BugReportController.java', 'FAIL', `Status: ${anonBugStatus}, Data: ${JSON.stringify(anonBugData)}`);
        }
        await unauthBrowserContext.close();

        // 1-3. Query Bug Reports List via Admin
        const listBugRes = await apiGet('/api/bug-reports');
        const listBugStatus = listBugRes.status();
        const listBugData = await listBugRes.json();
        const foundAuthBug = Array.isArray(listBugData) && listBugData.some(b => b.id === authBugData.id);
        if (listBugStatus === 200 && foundAuthBug) {
            recordResult('Phase 1', '버그리포트 목록 조회 및 OPEN 상태 유지 검증', 'GET /api/bug-reports', 'FAIL', 'BugReportController.java / BugReportService.java', 'PASS', `Total Reports: ${listBugData.length}, Newly Added Report Found: true`);
        } else {
            recordResult('Phase 1', '버그리포트 목록 조회', 'GET /api/bug-reports', 'FAIL', 'BugReportController.java', 'FAIL', `Status: ${listBugStatus}, Found: ${foundAuthBug}`);
        }

        // ================================================================
        // [Phase 2 & 3] 삭제 → 휴지통(Soft Delete) & 복원 & 충돌 방어 & 영구 삭제 검증
        // ================================================================
        console.log('\n--- [Phase 2 & 3] Soft Delete -> Trash Bin -> Restore & Permanent Delete ---');

        // 2-1. Create a dummy product for deletion testing (copying valid brand & manufacturer from kolmarMaster)
        const testItemCode = `QA-TRASH-${Date.now().toString().slice(-6)}`;
        const dummyPayload = {
            itemCode: testItemCode,
            productName: `[휴지통 QA] 테스트 품목 ${testItemCode}`,
            productType: kolmarMaster ? (kolmarMaster.productType || 'PET_REGULAR') : 'PET_REGULAR',
            brand: kolmarMaster ? kolmarMaster.brand : null,
            manufacturerInfo: kolmarMaster ? kolmarMaster.manufacturerInfo : null,
            channels: kolmarMaster ? kolmarMaster.channels : [{ id: 1, name: '일반' }],
            capacity: '100mL',
            weight: '120g',
            status: '양산'
        };
        const createDummyRes = await apiPost('/api/products', dummyPayload);
        const dummyProd = await createDummyRes.json();
        const dummyId = dummyProd.id;
        console.log(`Created test product ${testItemCode} (ID: ${dummyId}) for trash lifecycle testing.`);

        // 2-2. Execute Soft Delete
        const softDeleteRes = await apiDelete(`/api/products/${dummyId}`);
        const softDeleteStatus = softDeleteRes.status();
        if (softDeleteStatus === 200 || softDeleteStatus === 204) {
            recordResult('Phase 2', '제품 소프트 딜리트 (Soft Delete: is_deleted=true)', testItemCode, 'FAIL', 'ProductController.java / ProductService.java', 'PASS', `Status: ${softDeleteStatus}, 품목 삭제 완료`);
        } else {
            recordResult('Phase 2', '제품 소프트 딜리트', testItemCode, 'FAIL', 'ProductController.java', 'FAIL', `Status: ${softDeleteStatus}`);
        }

        // 2-3. Verify Item appears in Trash Bin
        const trashRes = await apiGet('/api/admin/trash');
        const trashData = await trashRes.json();
        const trashItem = Array.isArray(trashData) && trashData.find(t => t.identifier === testItemCode && t.entityType === 'PRODUCT');
        if (trashItem) {
            recordResult('Phase 2', '휴지통 조회 (Trash Bin에 삭제 항목 수납 확인)', testItemCode, 'FAIL', 'DataManagementController.java / DataManagementService.java', 'PASS', `Trash ID: ${trashItem.id}, Title: ${trashItem.displayTitle}, DeletedAt: ${trashItem.deletedAt}`);
        } else {
            recordResult('Phase 2', '휴지통 조회', testItemCode, 'FAIL', 'DataManagementService.java', 'FAIL', `Item ${testItemCode} not found in trash bin list (${trashData.length} items)`);
        }

        // 2-4. Verify Deleted Item is excluded from regular active product list
        const activeListRes = await apiGet('/api/products');
        const activeRaw = await activeListRes.json();
        const activeListData = Array.isArray(activeRaw) ? activeRaw : (activeRaw.content || []);
        const isPresentInActive = activeListData.some(p => p.itemCode === testItemCode);
        if (!isPresentInActive) {
            recordResult('Phase 2', '일반 목록 조회 시 삭제 항목 격리/제외 검증', testItemCode, 'FAIL(노출)', 'ProductRepository.java (is_deleted=false filter)', 'PASS', `Active list count: ${activeListData.length}, Deleted item excluded: true`);
        } else {
            recordResult('Phase 2', '일반 목록 조회 시 삭제 항목 격리/제외 검증', testItemCode, 'FAIL', 'ProductRepository.java', 'FAIL', `Deleted item still appears in active product list!`);
        }

        // 3-1. Test Restore from Trash Bin
        const restoreRes = await apiPost(`/api/admin/trash/PRODUCT/${dummyId}/restore`);
        const restoreStatus = restoreRes.status();
        const restoreData = await restoreRes.json();
        if (restoreStatus === 200) {
            recordResult('Phase 3', '휴지통 원클릭 복원 (Restore -> Active 복귀)', testItemCode, 'FAIL', 'DataManagementController.java / DataManagementService.java', 'PASS', `Status: 200, Message: ${restoreData.message}`);
        } else {
            recordResult('Phase 3', '휴지통 원클릭 복원', testItemCode, 'FAIL', 'DataManagementService.java', 'FAIL', `Status: ${restoreStatus}`);
        }

        // 3-2. Verify Restored Item is back in active list
        const restoredCheckRes = await apiGet('/api/products');
        const restoredRaw = await restoredCheckRes.json();
        const restoredCheckData = Array.isArray(restoredRaw) ? restoredRaw : (restoredRaw.content || []);
        const isBackInActive = restoredCheckData.some(p => p.itemCode === testItemCode);
        if (isBackInActive) {
            recordResult('Phase 3', '복원 후 일반 목록 재노출 정합성 확인', testItemCode, 'FAIL', 'ProductRepository.java', 'PASS', `Item ${testItemCode} successfully restored to active products`);
        } else {
            recordResult('Phase 3', '복원 후 일반 목록 재노출 정합성 확인', testItemCode, 'FAIL', 'ProductRepository.java', 'FAIL', `Item ${testItemCode} not found in active list after restore`);
        }

        // 3-3. Test Soft Delete again and Permanent Delete (Hard Delete)
        await apiDelete(`/api/products/${dummyId}`);
        const hardDeleteRes = await apiDelete(`/api/admin/trash/PRODUCT/${dummyId}`);
        const hardDeleteStatus = hardDeleteRes.status();
        const hardDeleteData = await hardDeleteRes.json();
        if (hardDeleteStatus === 200) {
            recordResult('Phase 3', '휴지통 영구 삭제 (Permanent Delete & 연관 파일/감리 정리)', testItemCode, 'FAIL', 'DataManagementController.java / ProductService.hardDeleteProduct', 'PASS', `Status: 200, Message: ${hardDeleteData.message}`);
        } else {
            recordResult('Phase 3', '휴지통 영구 삭제', testItemCode, 'FAIL', 'DataManagementService.java', 'FAIL', `Status: ${hardDeleteStatus}`);
        }

        // 3-4. Verify Hard Deleted Item is completely purged from Trash Bin
        const trashPurgeRes = await apiGet('/api/admin/trash');
        const trashPurgeData = await trashPurgeRes.json();
        const isPurgedFromTrash = Array.isArray(trashPurgeData) && !trashPurgeData.some(t => t.identifier === testItemCode);
        if (isPurgedFromTrash) {
            recordResult('Phase 3', '영구 삭제 후 휴지통 및 DB 완전 소멸 검증', testItemCode, 'FAIL', 'DataManagementService.java', 'PASS', `Item ${testItemCode} completely purged from trash bin`);
        } else {
            recordResult('Phase 3', '영구 삭제 후 휴지통 및 DB 완전 소멸 검증', testItemCode, 'FAIL', 'DataManagementService.java', 'FAIL', `Item ${testItemCode} still found in trash bin`);
        }

        // ================================================================
        // [Phase 4] 로그 기록 관리 (AuditLog / AccessLog / PageLog / Performance)
        // ================================================================
        console.log('\n--- [Phase 4] Log Records Management Verification ---');

        // 4-1. AuditLog Query & Pagination Check
        const auditLogRes = await apiGet('/api/admin/logs?page=0&size=10');
        const auditLogStatus = auditLogRes.status();
        const auditLogData = await auditLogRes.json();
        if (auditLogStatus === 200 && auditLogData.content && Array.isArray(auditLogData.content)) {
            recordResult('Phase 4', '감사 로그(AuditLog) 서버사이드 페이징 및 CUD 스냅샷 조회', 'GET /api/admin/logs', 'FAIL', 'AdminLogController.java / AuditLogService.java', 'PASS', `Status: 200, Page: ${auditLogData.number}, Elements: ${auditLogData.numberOfElements}, Total: ${auditLogData.totalElements}`);
        } else {
            recordResult('Phase 4', '감사 로그(AuditLog) 조회', 'GET /api/admin/logs', 'FAIL', 'AdminLogController.java', 'FAIL', `Status: ${auditLogStatus}`);
        }

        // 4-2. AuditLog Immutability Check (Modification/Deletion prohibited)
        const deleteLogRes = await apiDelete('/api/admin/logs/1');
        const deleteLogStatus = deleteLogRes.status();
        if (deleteLogStatus === 405 || deleteLogStatus === 403 || deleteLogStatus === 404) {
            recordResult('Phase 4', '감사 로그(AuditLog) 불변성(Immutability) 보장 (DELETE API 차단)', 'DELETE /api/admin/logs/1', 'UNKNOWN', 'AdminLogController.java', 'PASS', `Status: ${deleteLogStatus} (수정/삭제 엔드포인트 미노출로 변조 방지 완료)`);
        } else {
            recordResult('Phase 4', '감사 로그(AuditLog) 불변성 보장', 'DELETE /api/admin/logs/1', 'FAIL', 'AdminLogController.java', 'FAIL', `Status: ${deleteLogStatus} (로그 삭제가 허용됨!)`);
        }

        // 4-3. AccessLog / PageMove Anti-Spoofing (Principal Injection)
        const pageMoveRes = await apiPost('/api/logs/access/page-move', { pageKey: 'products', pageTitle: '제품 관리' });
        const pageMoveStatus = pageMoveRes.status();
        if (pageMoveStatus === 200) {
            recordResult('Phase 4', '접속/페이지 이동 로그 기록 및 Principal 기반 사용자 검증', 'POST /api/logs/access/page-move', 'FAIL', 'AccessLogController.java / AccessLogService.java', 'PASS', `Status: 200 OK (Security Context에서 admin 자동 주입)`);
        } else {
            recordResult('Phase 4', '접속/페이지 이동 로그 기록', 'POST /api/logs/access/page-move', 'FAIL', 'AccessLogController.java', 'FAIL', `Status: ${pageMoveStatus}`);
        }

        // 4-4. PageView Log Verification
        const pageViewRes = await apiPost('/api/logs/page-view', { pageKey: 'dashboard', pageTitle: '품질 대시보드' });
        const pageViewStatus = pageViewRes.status();
        if (pageViewStatus === 200) {
            recordResult('Phase 4', '페이지 체류/방문 로그(PageLog) 기록', 'POST /api/logs/page-view', 'FAIL', 'PageLogController.java / AuditLogService.java', 'PASS', `Status: 200 OK`);
        } else {
            recordResult('Phase 4', '페이지 체류/방문 로그 기록', 'POST /api/logs/page-view', 'FAIL', 'PageLogController.java', 'FAIL', `Status: ${pageViewStatus}`);
        }

        // 4-5. Performance Logging Filter & Correlation ID Verification
        const perfCheckRes = await apiGet('/api/admin/system/status');
        const responseTimeHeader = perfCheckRes.headers()['x-response-time-millis'];
        const correlationIdHeader = perfCheckRes.headers()['x-correlation-id'];
        if (responseTimeHeader && correlationIdHeader) {
            recordResult('Phase 4', '실시간 성능 로깅 필터 및 Correlation-ID 헤더 주입 검증', 'PerformanceLoggingFilter', 'FAIL', 'PerformanceLoggingFilter.java', 'PASS', `X-Response-Time-Millis: ${responseTimeHeader}ms, X-Correlation-Id: ${correlationIdHeader}`);
        } else {
            recordResult('Phase 4', '실시간 성능 로깅 필터', 'PerformanceLoggingFilter', 'FAIL', 'PerformanceLoggingFilter.java', 'FAIL', `ResponseTime: ${responseTimeHeader}, CorrelationId: ${correlationIdHeader}`);
        }

        // ================================================================
        // 5대 공통 감시기(Watchers) 무결성 판정
        // ================================================================
        console.log('\n--- [Watchers Summary] ---');
        const crashErrors = watcherErrors.filter(e => e.type === 'pageerror' || e.type === 'HTTP 500');
        const rateLimitErrors = watcherErrors.filter(e => e.type === 'HTTP 429');
        console.log(`- Page/500 Errors: ${crashErrors.length}`);
        console.log(`- 429 RateLimit Errors: ${rateLimitErrors.length}`);
        console.log(`- Total Results: ${results.length} tests executed.`);

        const passCount = results.filter(r => r.finalStatus === 'PASS').length;
        console.log(`\n🎉 Final Score: ${passCount} / ${results.length} PASS (${Math.round(passCount / results.length * 100)}%)`);

    } catch (err) {
        console.error('❌ E2E Simulation execution failed:', err);
    } finally {
        await browser.close();
    }
}

runComprehensiveQA();
