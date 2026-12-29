/**
 * @fileoverview QMS 전역 Axios HTTP 클라이언트 및 도메인 API 모듈
 * @description 동일 출처 프록시(`getBaseURL`) 우선 정책, CSRF(`X-XSRF-TOKEN`) 자동 주입,
 * CUD 성공 시 도메인별 SWR 캐시 자동 무효화(`swrCache.invalidateByPrefix`), 전역 로딩/프로그레스 바 제어 및 도메인 API 함수군을 제공합니다.
 * @api 프록시 경로 `/api/*`, `/uploads/*` (로컬 개발 시 `http://localhost:8080` 또는 `VITE_API_BASE_URL`)
 * @related ../lib/cfProxy.js, ./App.jsx, ./utils/swrCache.js
 */
import React from 'react';
import axios from 'axios';
import { toast } from 'react-toastify';
import { compressImageToWebP } from './utils/imageCompressor';
import { swrCache } from './utils/swrCache';
import { rememberUploadedName, setNameFetcher } from './utils/fileNames';
import { RECIPIENT_HEADER, confirmRecipients, isRecipientWarning } from './utils/recipientConfirm';

export { swrCache };

/**
 * CUD(생성/수정/삭제) 요청 성공 시 SWR 캐시를 무효화할 도메인 prefix를 URL에서 추출합니다.
 *
 * @param {string} url 요청 URL 또는 절대 경로
 * @returns {string} 무효화 대상 도메인 prefix (예: `/api/products`, `/api/claims`)
 */
export const extractDomainPrefix = (url) => {
    if (!url) return '';
    let clean = url.split('?')[0];
    if (clean.startsWith('http://') || clean.startsWith('https://')) {
        try {
            clean = new URL(clean).pathname;
        } catch (e) {
            // ignore
        }
    }
    const parts = clean.split('/').filter(Boolean);
    if (parts.length >= 2) {
        if (clean.startsWith('/api/admin/master-data/')) {
            return `/api/admin/master-data/${parts[3] || ''}`;
        }
        if (clean.startsWith('/api/admin/roles')) return '/api/admin/roles';
        if (clean.startsWith('/api/quality/inbound')) return '/api/quality/inbound';
        if (clean.startsWith('/api/packaging-specs')) return '/api/packaging-specs';
        if (clean.startsWith('/api/production-audits')) return '/api/production-audits';
        if (clean.startsWith('/api/system-settings')) return '/api/system-settings';
        if (clean.startsWith('/api/manufacturers')) return '/api/manufacturers';
        if (clean.startsWith('/api/brands')) return '/api/brands';
        if (clean.startsWith('/api/claims')) return '/api/claims';
        if (clean.startsWith('/api/products')) return '/api/products';
        if (clean.startsWith('/api/audit-templates')) return '/api/audit-templates';
        if (clean.startsWith('/api/manufacturer-audits')) return '/api/manufacturer-audits';
        if (clean.startsWith('/api/announcements')) return '/api/announcements';
        if (clean.startsWith('/api/mail-templates')) return '/api/mail-templates';
        if (clean.startsWith('/api/mail-histories')) return '/api/mail-histories';
        if (clean.startsWith('/api/guides')) return '/api/guides';
        if (clean.startsWith('/api/departments')) return '/api/departments';
        if (clean.startsWith('/api/admin/departments')) return '/api/admin/departments';
        if (clean.startsWith('/api/sales-channels')) return '/api/sales-channels';
        if (clean.startsWith('/api/bom-categories')) return '/api/bom-categories';
        if (clean.startsWith('/api/manufacturer-categories')) return '/api/manufacturer-categories';
        if (clean.startsWith('/api/channel-note-categories')) return '/api/channel-note-categories';
        if (clean.startsWith('/api/menu-builder')) return '/api/menu-builder';
        if (clean.startsWith('/api/admin/menus')) return '/api/admin/menus';
        if (clean.startsWith('/api/approvals')) return '/api/approvals';
        if (clean.startsWith('/api/training')) return '/api/training';
        if (clean.startsWith('/api/quality/risks')) return '/api/quality/risks';
        if (clean.startsWith('/api/traceability')) return '/api/traceability';
        return `/${parts[0]}/${parts[1]}`;
    }
    return clean;
};

/**
 * 실행 환경에 따른 API 기본 Base URL을 반환합니다.
 * - 로컬 개발(`localhost` / `127.0.0.1`): `VITE_API_BASE_URL` 또는 `http://localhost:8080`
 * - 운영 배포(Cloudflare Pages): 명시적 비활성화가 없는 한 동일 출처 프록시(`''`) 최우선 사용
 *
 * @returns {string} Axios `baseURL`로 사용할 기준 URL (동일 출처 프록시 사용 시 빈 문자열 `''`)
 */
export const getBaseURL = () => {
    const isLocalhost = typeof window !== 'undefined' &&
        (window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1');

    // 1. 로컬 개발 환경: .env VITE_API_BASE_URL 또는 기본 8080 포트 사용
    if (isLocalhost) {
        return import.meta.env.VITE_API_BASE_URL || "http://localhost:8080";
    }

    // 2. 운영(Cloudflare Pages 등): 명시적 비활성화가 없는 한 동일 출처 보안 프록시('') 최우선 사용
    if (import.meta.env.VITE_DISABLE_SAME_ORIGIN_PROXY !== 'true' &&
        import.meta.env.VITE_USE_SAME_ORIGIN_PROXY !== 'false') {
        return '';
    }

    // 3. 프록시 명시적 비활성화 시에만 외부 백엔드 직통 폴백
    return import.meta.env.VITE_API_BASE_URL || "https://yjh332123-qms.hf.space";
};

/**
 * 파일/이미지 경로를 백엔드 BaseURL 포함 전체 URL로 변환합니다.
 * 배포 환경(HTTPS)에서의 HTTP/localhost URL 자동 보정, `/uploads/` 프리픽스 보정, 한글·특수문자 URI 인코딩을 수행합니다.
 *
 * @param {string} path 원본 파일 경로 또는 URL
 * @returns {string} 정규화된 접근 가능 URL (입력이 비어 있으면 `''`)
 */
export const getFileUrl = (path) => {
    if (!path) return '';
    const trimmedPath = String(path).trim();
    if (!trimmedPath) return '';
    const baseURL = getBaseURL();

    let resolvedPath = trimmedPath;

    // 1. 이미 완전한 URL인 경우 (http:// 또는 https://)
    if (trimmedPath.startsWith('http://') || trimmedPath.startsWith('https://')) {
        try {
            const url = new URL(trimmedPath);
            // 현재 페이지가 https인데 http 링크이거나, 로컬호스트 주소가 배포 DB에 들어간 경우 현재 baseURL 경로로 보정
            if ((window.location.protocol === 'https:' && url.protocol === 'http:') ||
                (window.location.hostname !== 'localhost' && window.location.hostname !== '127.0.0.1' && (url.hostname === 'localhost' || url.hostname === '127.0.0.1'))) {
                resolvedPath = url.pathname;
            } else {
                return trimmedPath;
            }
        } catch (e) {
            resolvedPath = trimmedPath;
        }
    }

    // 2. 상대 경로인 경우 /uploads/ 자동 보정
    let cleanPath = resolvedPath.startsWith('/') ? resolvedPath : `/${resolvedPath}`;
    if (!cleanPath.startsWith('/uploads/') && !cleanPath.startsWith('/api/')) {
        cleanPath = `/uploads${cleanPath}`;
    }

    // 3. 한글/특수문자 인코딩 보정 (이미 % 인코딩되어 있지 않은 경우에만 encodeURI 적용)
    let encodedPath = cleanPath;
    try {
        if (!/%[0-9A-Fa-f]{2}/.test(cleanPath)) {
            encodedPath = encodeURI(cleanPath);
        }
    } catch (e) {
        encodedPath = cleanPath;
    }

    return `${baseURL}${encodedPath}`;
};

// [고도화 3] 전역 로딩 상태 (글로벌 스피너) 제어 함수
let activeRequests = 0;
let loadingTimeout = null;
const setGlobalLoading = (isLoading) => {
    if (isLoading) {
        activeRequests++;
        clearTimeout(loadingTimeout);
        window.dispatchEvent(new CustomEvent('qms-api-loading', { detail: true }));
    } else {
        activeRequests = Math.max(0, activeRequests - 1);
        // [FIX] 로딩 종료 시 debounce 적용 - 동시 다발 API 호출 시 모달 중복/깜빡임 방지
        clearTimeout(loadingTimeout);
        loadingTimeout = setTimeout(() => {
            window.dispatchEvent(new CustomEvent('qms-api-loading', { detail: activeRequests > 0 }));
        }, 100);
    }
};

// 전역 상단 3px 프로그레스 바 제어 (모든 일반 API 조회/변경 시 자동 표시, 무음/폴링 제외)
let activeProgressRequests = 0;
let progressTimeout = null;
const SILENT_PROGRESS_PATTERNS = [
    '/api/notifications/stream',
    '/unread-count',
    '/unread-counts',
    '/open-count',
    '/api/bug-reports',
    '/auth/me'
];
const shouldSkipGlobalProgress = (config) => {
    if (!config) return true;
    if (config.silent === true || config.skipLoading === true || config.silentAuthCheck === true) {
        return true;
    }
    const url = String(config.url || '').toLowerCase();
    return SILENT_PROGRESS_PATTERNS.some((pattern) => url.includes(pattern));
};
const setGlobalProgress = (isLoading) => {
    if (typeof window === 'undefined') return;
    if (isLoading) {
        activeProgressRequests++;
        clearTimeout(progressTimeout);
        window.dispatchEvent(new CustomEvent('qms-api-progress', { detail: true }));
    } else {
        activeProgressRequests = Math.max(0, activeProgressRequests - 1);
        clearTimeout(progressTimeout);
        progressTimeout = setTimeout(() => {
            window.dispatchEvent(new CustomEvent('qms-api-progress', { detail: activeProgressRequests > 0 }));
        }, 120);
    }
};

/**
 * Axios Blob 응답 데이터를 브라우저 파일 다운로드로 트리거합니다.
 * 서버 에러 JSON이 Blob으로 내려온 경우를 감지하여 토스트 에러로 안내하며, `Content-Disposition` 헤더에서 파일명을 추출합니다.
 *
 * @param {Object} response Axios 응답 객체 (`responseType: 'blob'`)
 * @param {string} defaultFileName 헤더에 파일명이 없을 때 사용할 기본 파일명
 * @param {string|null} [customMimeType=null] 강제 지정할 MIME 타입
 * @returns {Promise<void>}
 */
export const downloadBlob = async (response, defaultFileName, customMimeType = null) => {
    if (!response || !response.data) {
        toast.error("다운로드할 데이터가 없습니다.");
        return;
    }

    const data = response.data;

    // 1. 서버 에러 응답(JSON 등)이 Blob으로 변환되어 내려온 경우 방어
    if (data instanceof Blob && (data.type?.includes('json') || data.size < 500)) {
        try {
            const text = await data.text();
            if (text.trim().startsWith('{') || text.trim().startsWith('[')) {
                const json = JSON.parse(text);
                const msg = json.message || json.error || "파일 다운로드 중 서버 오류가 발생했습니다.";
                toast.error(msg);
                return;
            }
        } catch (e) {
            // 파싱 실패 시 일반 바이너리로 진행
        }
    }

    // 2. MIME 타입 보정 (MIME 타입이 비어있으면 브라우저가 확장자를 무시하거나 이상한 파일로 저장할 수 있음)
    let determinedType = customMimeType;
    if (!determinedType) {
        if (data instanceof Blob && data.type && data.type !== 'application/octet-stream') {
            determinedType = data.type;
        } else if (defaultFileName && defaultFileName.toLowerCase().endsWith('.xlsx')) {
            determinedType = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';
        } else if (defaultFileName && defaultFileName.toLowerCase().endsWith('.pdf')) {
            determinedType = 'application/pdf';
        } else {
            determinedType = 'application/octet-stream';
        }
    }

    const blob = data instanceof Blob
        ? new Blob([data], { type: determinedType })
        : new Blob([data], { type: determinedType });

    // 3. Content-Disposition 헤더에서 서버가 지정한 파일명 파싱 (RFC 5987 UTF-8 지원)
    let fileName = defaultFileName || 'download.xlsx';
    const headers = response.headers || {};
    const contentDisposition = headers['content-disposition'] || headers['Content-Disposition'];
    if (contentDisposition) {
        // RFC 5987 (filename*=UTF-8''...) 우선 파싱
        const utf8Match = contentDisposition.match(/filename\*=UTF-8''([^;]+)/i);
        if (utf8Match && utf8Match[1]) {
            try {
                fileName = decodeURIComponent(utf8Match[1].trim());
            } catch (e) {
                fileName = utf8Match[1].trim();
            }
        } else {
            // 표준 filename="..." 파싱 (따옴표 및 세미콜론 제거)
            const standardMatch = contentDisposition.match(/filename=["']?([^"';]+)["']?/i);
            if (standardMatch && standardMatch[1]) {
                try {
                    fileName = decodeURIComponent(standardMatch[1].trim());
                } catch (e) {
                    fileName = standardMatch[1].trim();
                }
            }
        }
    } else {
        // Content-Disposition 헤더가 없고 defaultFileName에 오늘 날짜가 없으면 날짜 태그 추가
        const today = new Date().toISOString().split('T')[0];
        if (fileName && !fileName.includes(today)) {
            const dotIndex = fileName.lastIndexOf('.');
            if (dotIndex > -1) {
                fileName = fileName.substring(0, dotIndex) + "_" + today + fileName.substring(dotIndex);
            } else {
                fileName = fileName + "_" + today;
            }
        }
    }

    // 4. Windows 및 OS 파일 시스템 금지 문자 정제 (\ / : * ? " < > | 및 줄바꿈)
    fileName = fileName.replace(/[\/\\:*?"<>|\r\n]/g, '_').trim();

    // 확장자 누락 방지
    if (!fileName.includes('.')) {
        if (determinedType.includes('sheet') || (defaultFileName && defaultFileName.toLowerCase().endsWith('.xlsx'))) {
            fileName += '.xlsx';
        } else if (determinedType.includes('pdf') || (defaultFileName && defaultFileName.toLowerCase().endsWith('.pdf'))) {
            fileName += '.pdf';
        }
    }

    // 5. 다운로드 실행
    if (window.navigator && window.navigator.msSaveOrOpenBlob) {
        window.navigator.msSaveOrOpenBlob(blob, fileName);
        return;
    }

    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.setAttribute('download', fileName);
    document.body.appendChild(link);
    try {
        link.click();
    } catch (clickErr) {
        console.warn("[downloadBlob] Programmatic link click failed, attempting fallback:", clickErr);
        try {
            const clickEvent = new MouseEvent('click', { view: window, bubbles: true, cancelable: true });
            link.dispatchEvent(clickEvent);
        } catch (e) {
            window.open(url, '_blank');
        }
    }

    // 6. 브라우저 다운로드 큐 진입 및 파일 쓰기 안정화 대기 후 DOM 정리 및 ObjectURL 메모리 해제
    setTimeout(() => {
        try {
            if (link.parentNode) {
                link.parentNode.removeChild(link);
            }
            window.URL.revokeObjectURL(url);
        } catch (e) {
            // cleanup ignore
        }
    }, 3000);
};

const getCookie = (name) => {
    if (typeof document === 'undefined') return null;
    const match = document.cookie.match(new RegExp('(^| )' + name + '=([^;]+)'));
    return match ? decodeURIComponent(match[2]) : null;
};

export const getFormattedReporterInfo = (customUser = null) => {
    try {
        let user = customUser;
        if (!user) {
            const userStr = localStorage.getItem('user_info') || localStorage.getItem('user');
            if (userStr) {
                user = JSON.parse(userStr);
            }
        }
        if (!user) {
            return { name: 'ANONYMOUS_USER', username: 'anonymous' };
        }
        const company = user.companyName || user.manufacturerName || user.manufacturer || (user.roles?.some(r => r.authority === 'ROLE_MANUFACTURER') ? '제조사' : 'HQ(본사)');
        const dept = user.department || user.team || (user.roles?.some(r => r.authority === 'ROLE_ADMIN') ? '시스템관리자' : '품질관리팀');
        const name = user.name || user.username || '사용자';
        return {
            name: `${company} / ${dept} / ${name}`,
            username: user.username || 'unknown'
        };
    } catch (e) {
        return { name: customUser?.name || 'ANONYMOUS_USER', username: customUser?.username || 'unknown' };
    }
};

const api = axios.create({
    baseURL: getBaseURL(),
    withCredentials: true,
    xsrfCookieName: 'XSRF-TOKEN',
    xsrfHeaderName: 'X-XSRF-TOKEN'
});
api.downloadBlob = downloadBlob;
api.getBaseURL = getBaseURL;

// [버그 리포트 / 비인증 로깅 전용 독립 AXIOS 인스턴스] CORS preflight 및 CSRF 인터셉터의 영향을 받지 않는 무인증 JSON 클라이언트
const bugReportAxios = axios.create({
    baseURL: getBaseURL(),
    withCredentials: false,
    headers: {
        'Content-Type': 'application/json'
    }
});

// [고도화 3] Request 인프라: 로딩 시작, CSRF 토큰 헤더 주입
api.interceptors.request.use(
    (config) => {
        // [성능 측정] E2E 레이턴시 분해 측정을 위한 시작 시각 기록
        config.metadata = { startTime: performance.now() };

        const upperMethod = config.method ? config.method.toUpperCase() : 'GET';
        const isBlockingGet = upperMethod === 'GET' && (config.showGlobalLoading === true || config.responseType === 'blob');
        if (!config.skipLoading && (upperMethod !== 'GET' || isBlockingGet)) {
            config._triggeredGlobalLoading = true;
            setGlobalLoading(true); // 명시적 블로킹 작업에만 전역 스피너 시작
        }
        if (!shouldSkipGlobalProgress(config)) {
            config._triggeredGlobalProgress = true;
            setGlobalProgress(true);
        }

        // [CSRF SECURITY] XSRF-TOKEN 쿠키를 읽어 X-XSRF-TOKEN 헤더에 주입
        const xsrfToken = getCookie('XSRF-TOKEN');
        if (xsrfToken) {
            config.headers['X-XSRF-TOKEN'] = xsrfToken;
        }

        const isFormData = config.data instanceof FormData;
        if (isFormData && config.headers) {
            if (typeof config.headers.delete === 'function') {
                config.headers.delete('Content-Type');
            } else {
                delete config.headers['Content-Type'];
            }
        }
        return config;
    },
    (error) => {
        setGlobalLoading(false);
        return Promise.reject(error);
    }
);

// [성능 모니터링 헬퍼] 레이턴시 분해 로깅 함수
const logPerformanceMetrics = (config, response, isError = false) => {
    if (!config?.metadata?.startTime) return;
    try {
        const totalDurationMs = Math.round(performance.now() - config.metadata.startTime);
        const headers = response?.headers || {};
        const serverDurationHeader = headers['x-response-time-millis'] || headers['X-Response-Time-Millis'];
        const serverDurationMs = serverDurationHeader ? parseInt(serverDurationHeader, 10) : null;
        const networkDurationMs = serverDurationMs !== null ? Math.max(0, totalDurationMs - serverDurationMs) : null;

        const method = (config.method || 'GET').toUpperCase();
        const url = config.url || '';
        const breakdown = serverDurationMs !== null
            ? ` (서버: ${serverDurationMs}ms / 네트워크: ${networkDurationMs}ms)`
            : '';

        const isSilentAuth = config.silentAuthCheck === true || (config.url && config.url.includes('/auth/me'));
        if (isError) {
            if (isSilentAuth && response?.status === 401) {
                // 비로그인 초기 접속 시 세션 미존재(401)는 정상적인 게스트 상태이므로 에러 로그를 억제합니다.
                return;
            }
            console.warn(`❌ [PERF-ERR] ${method} ${url} | 총 ${totalDurationMs}ms (status: ${response?.status || 'ERR'})`);
        } else if (totalDurationMs >= 1000) {
            console.warn(`⏳ [PERF-SLOW] ${method} ${url} | 총 ${totalDurationMs}ms${breakdown}`);
        } else {
            console.debug(`⚡ [PERF] ${method} ${url} | 총 ${totalDurationMs}ms${breakdown}`);
        }
    } catch (e) {
        // 로깅 실패가 비즈니스 로직에 영향을 주지 않도록 보호
    }
};

const apiErrorCooldownMap = new Map();
const API_ERROR_COOLDOWN_MS = 15000;

// [고도화 4] Response 인프라: 로딩 종료 및 전역 에러 알림(Toast) 자동화
setNameFetcher((urls) => api.post('/api/attachments/names', { urls }, /** @type {any} */ ({ skipLoading: true })).then((res) => res.data));

api.interceptors.response.use(
    (response) => {
        if (response.config?.data instanceof FormData) {
            rememberUploadedName(response.config.data, response.data);
        }
        if (response.config?._triggeredGlobalLoading) {
            setGlobalLoading(false); // 스피너 종료
        }
        if (response.config?._triggeredGlobalProgress) {
            setGlobalProgress(false);
        }

        // [성능 모니터링] 정상 응답 레이턴시 분해 로깅
        logPerformanceMetrics(response.config, response, false);

        // [SWR CUD 자동 캐시 무효화] POST, PUT, DELETE, PATCH 성공 시 연관 도메인 캐시 자동 파기
        const method = (response.config?.method || 'GET').toUpperCase();
                if (['POST', 'PUT', 'DELETE', 'PATCH'].includes(method) && response.config?.url) {
            const domainPrefix = extractDomainPrefix(response.config.url);
            if (domainPrefix && !domainPrefix.includes('/auth') && !domainPrefix.includes('/bug-reports') && !domainPrefix.includes('/logs')) {
                swrCache.invalidateByPrefix(domainPrefix);
            }
        }

        // [아키텍처] ApiResponse 표준 규격 대응
        // 서버에서 { success: true, data: { ... } } 형태로 응답이 오면 내부 data만 추출하여 반환합니다.
        // 이를 통해 프론트엔드 코드 전반에서 response.data를 기존처럼 투명하게 사용할 수 있습니다.
        if (response.data && typeof response.data === 'object' && Object.prototype.hasOwnProperty.call(response.data, 'success')) {
            if (response.data.success === true) {
                return { ...response, data: response.data.data };
            } else {
                // 서버에서 명시적으로 success: false를 보낸 경우 (비즈니스 로직 에러)
                const errorMsg = response.data.message || "요청 처리 중 오류가 발생했습니다.";
                if (!response.config.skipLoading) {
                    toast.error(errorMsg);
                }
                return Promise.reject({ response: { data: response.data } });
            }
        }

        // 서버와의 정상 통신이 성공했으므로, 혹시 오프라인 상태에서 쌓였던 버그리포트가 있다면 비동기로 flush합니다.
        flushPendingBugReports();

        return response;
    },
    (error) => {
        if (error.config?._triggeredGlobalLoading) {
            setGlobalLoading(false);
        }
        if (error.config?._triggeredGlobalProgress) {
            setGlobalProgress(false);
        }

        // [성능 모니터링] 에러 응답 레이턴시 로깅
        if (error.config) {
            logPerformanceMetrics(error.config, error.response, true);
        }

        // 등록 담당자가 아닌 수신자: 경고창에서 사유를 받아 같은 요청을 다시 보낸다.
        if (isRecipientWarning(error) && error.config && !error.config.recipientConfirmed) {
            return confirmRecipients(error.response.data.emails).then((confirmation) => {
                if (!confirmation) {
                    error.response.data.message = '발송을 취소했습니다.';
                    return Promise.reject(error);
                }
                error.config.recipientConfirmed = true;
                error.config.headers[RECIPIENT_HEADER] = confirmation;
                return api(error.config);
            });
        }

        const isLoginRequest = error.config && error.config.url && (error.config.url.endsWith('/auth/login') || error.config.url.includes('/auth/login'));
        const isBugReportRequest = error.config && error.config.url && (error.config.url.endsWith('/api/bug-reports') || error.config.url.includes('/api/bug-reports'));
        const isSilentAuthCheck = error.config && error.config.silentAuthCheck === true;
        const isAuthMe401 = error.response?.status === 401 && ((error.config?.url && error.config.url.includes('/auth/me')) || isSilentAuthCheck);

        if (error.response && error.response.status === 401 && !isLoginRequest && !isSilentAuthCheck) {
            window.dispatchEvent(new Event('auth-unauthorized'));
        }
        // 권한이 바뀌었을 수 있으므로 메뉴를 다시 읽게 한다
        if (error.response && error.response.status === 403 && !isSilentAuthCheck) {
            window.dispatchEvent(new Event('auth-forbidden'));
        }

        if (!isBugReportRequest && !isAuthMe401) {
            const skipToast = !!(error.config && error.config.skipToast);
            const skipBugReport = !!(error.config && error.config.skipBugReport);

            let errorMsg = "서버와 통신 중 문제가 발생했습니다.";
            if (error.code === 'ECONNABORTED' || error.message?.includes('timeout')) {
                errorMsg = "요청 처리 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요.";
            } else if (error.response?.data?.message) {
                errorMsg = error.response.data.message;
            } else if (typeof error.response?.data === 'string' && error.response.data.trim()) {
                errorMsg = error.response.data;
            } else if (error.message) {
                errorMsg = error.message;
            }

            const isNetworkError = !error.response;
            const statusCode = error.response?.status || 'NET';
            const reqUrl = error.config?.url || 'N/A';
            const errorSig = `${errorMsg}:${reqUrl}:${statusCode}`;
            const nowTs = Date.now();
            const lastSent = apiErrorCooldownMap.get(errorSig) || 0;
            const isCoolingDown = (nowTs - lastSent) < API_ERROR_COOLDOWN_MS;
            if (!isCoolingDown) {
                apiErrorCooldownMap.set(errorSig, nowTs);
            }

            const sanitizePayloadData = (data) => {
                if (!data) return 'N/A';
                let text = typeof data === 'string' ? data : '';
                if (!text) {
                    try { text = JSON.stringify(data); } catch (e) { return 'FormData/Binary'; }
                }
                return text.replace(/(["']?(?:password|passwd|secret|token|cookie|set-cookie|accessToken|refreshToken|credential|authorization|authCode)["']?\s*[:=]\s*["']?)([^"'&\s,}]+)(["']?)/gi, '$1***MASKED***$3')
                    .substring(0, 2000);
            };

            if (!skipBugReport && !isCoolingDown) {
                const isClientError = error.response && error.response.status >= 400 && error.response.status < 500;
                // 4xx(로그인 401, 권한 403, 검증 400 등)는 정상적인 사용자/권한 오류이므로 CRITICAL 버그리포트 자동 접수에서 제외
                if (isClientError) {
                    const reqMethod = (error.config?.method || 'GET').toUpperCase();
                    if (error.response.status === 400 && reqMethod === 'GET') {
                        console.error('[QMS][CONTRACT-400] GET 요청 파라미터/바인딩 오류:', {
                            url: reqUrl,
                            params: error.config?.params,
                            message: errorMsg,
                            data: error.response?.data
                        });
                    }
                    if (!skipToast && !isLoginRequest && error.response.status !== 401) {
                        toast.error(errorMsg, { autoClose: 4000 });
                    }
                    return Promise.reject(error);
                }
                // 네트워크 에러는 서버에 전송이 원천 불가능하므로, 바로 큐로만 적재하고 불필요한 전송 시도는 건너뜁니다.
                if (isNetworkError) {
                    console.warn("[QMS] Network Error detected. Skipping API auto-report and queueing offline.");
                    const reporterInfo = getFormattedReporterInfo();
                    const bugReportPayload = {
                        description: `[시스템 자동 감지 - 오프라인] 네트워크 장애 감지: ${errorMsg}`,
                        steps: [
                            error.stack || '네트워크 장애가 발생했습니다.',
                            `[요청 정보] URL: ${error.config?.url || 'N/A'}`
                        ].join('\n'),
                        screenName: window.__QMS_ACTIVE_PAGE__ || window.location.pathname,
                        url: window.location.href,
                        severity: 'CRITICAL',
                        serverError: 'Network Error / CORS Issue',
                        reporterName: reporterInfo.name,
                        reporterUsername: reporterInfo.username
                    };
                    try {
                        const queue = JSON.parse(localStorage.getItem('qms_pending_bug_reports') || '[]');
                        if (queue.length >= 50) queue.shift();
                        queue.push({ ...bugReportPayload, queuedAt: new Date().toISOString() });
                        localStorage.setItem('qms_pending_bug_reports', JSON.stringify(queue));
                    } catch (lsErr) {
                        console.error("Failed to write to localStorage:", lsErr);
                    }
                    if (!skipToast) {
                        toast.error(
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                    <span style={{ fontSize: '20px' }}>⚠️</span>
                                    <span style={{ fontWeight: 600 }}>통신 장애 감지</span>
                                </div>
                                <div style={{ fontSize: '13px', color: '#666' }}>
                                    서버와의 통신이 원활하지 않습니다. 요청이 로컬 큐에 안전하게 저장되었습니다.
                                </div>
                            </div>,
                            { autoClose: 4000 }
                        );
                    }
                } else {
                    // 서버 에러(500+)의 경우에만 실제 API 전송 시도
                    (async () => {
                        let serverErrorData = error.response?.data;
                        if (serverErrorData instanceof Blob) {
                            try {
                                const blobText = await serverErrorData.text();
                                serverErrorData = JSON.parse(blobText);
                            } catch (parseError) {
                                serverErrorData = "Blob data (not JSON)";
                            }
                        }

                        const correlationId = (serverErrorData && typeof serverErrorData === 'object' && serverErrorData.correlationId)
                            ? serverErrorData.correlationId
                            : (error.response?.headers?.['x-correlation-id'] || error.response?.headers?.['X-Correlation-Id'] || null);

                        const safeStringify = (obj) => {
                            try {
                                const seen = new WeakSet();
                                const str = JSON.stringify(obj, (k, v) => {
                                    if (typeof v === 'object' && v !== null) {
                                        if (seen.has(v)) return '[Circular]';
                                        seen.add(v);
                                    }
                                    if (typeof k === 'string' && /password|token|secret|passwd|credential|auth/i.test(k)) {
                                        return '***MASKED***';
                                    }
                                    return v;
                                }, 2);
                                return str ? (str.length > 3000 ? str.substring(0, 3000) + '...[truncated]' : str) : 'N/A';
                            } catch (e) {
                                return String(obj);
                            }
                        };

                        const bugReportPayload = {
                            description: `${correlationId ? `[CID: ${correlationId}] ` : ''}[시스템 자동 감지] API 에러: ${errorMsg}`,
                            steps: [
                                error.stack || 'API 요청 중 에러 발생',
                                '',
                                `[요청 정보]`,
                                `Correlation-ID: ${correlationId || 'N/A'}`,
                                `Method: ${error.config?.method?.toUpperCase() || 'N/A'}`,
                                `URL: ${error.config?.url || 'N/A'}`,
                                `Status: ${error.response?.status || 'N/A'} ${error.response?.statusText || ''}`,
                                '',
                                `[요청 데이터]`,
                                sanitizePayloadData(error.config?.data)
                            ].join('\n'),
                            screenName: window.__QMS_ACTIVE_PAGE__ || window.location.pathname,
                            url: window.location.href,
                            severity: 'CRITICAL',
                            serverError: safeStringify(serverErrorData),
                            correlationId: correlationId || undefined
                        };

                        try {
                            await bugReportAxios.post('/api/bug-reports', { ...bugReportPayload, errorCategory: 'API_500' });
                            if (!skipToast) {
                                toast.error(
                                    <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                            <span style={{ fontSize: '20px' }}>🚨</span>
                                            <span style={{ fontWeight: 600 }}>{errorMsg}</span>
                                        </div>
                                        <div style={{ fontSize: '13px', color: '#666' }}>
                                            시스템 오류가 감지되어 에러 리포트가 관리자에게 자동 전송되었습니다.{correlationId ? ` (식별자: ${correlationId})` : ''}
                                        </div>
                                    </div>,
                                    { autoClose: 5000 }
                                );
                            }
                        } catch (reportErr) {
                            console.error("Failed to automatically report bug, saving to offline queue:", reportErr);
                            try {
                                const queue = JSON.parse(localStorage.getItem('qms_pending_bug_reports') || '[]');
                                if (queue.length >= 50) queue.shift();
                                queue.push({ ...bugReportPayload, queuedAt: new Date().toISOString() });
                                localStorage.setItem('qms_pending_bug_reports', JSON.stringify(queue));
                            } catch (lsErr) {
                                console.error("Failed to write to localStorage:", lsErr);
                            }
                        }
                    })();
                }
            } else if (!skipToast) {
                toast.error(
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <span style={{ fontSize: '20px' }}>⚠️</span>
                            <span style={{ fontWeight: 600 }}>{errorMsg}</span>
                        </div>
                    </div>,
                    { autoClose: 4000 }
                );
            }
        }
        return Promise.reject(error);
    }
);

// [성능 최적화] SWR(Stale-While-Revalidate) 캐시 + In-Flight Request Deduplication
const inFlightGetRequests = new Map();
const originalGet = api.get.bind(api);

const MASTER_PREFIXES = [
    '/api/manufacturers',
    '/api/brands',
    '/api/sales-channels',
    '/api/admin/master-data',
    '/api/bom-categories',
    '/api/manufacturer-categories',
    '/api/channel-note-categories',
    '/api/admin/roles',
    '/api/system-settings',
    '/api/audit-templates',
    '/api/guides',
    '/api/mail-templates',
    '/api/announcements/categories',
    '/api/mail-categories',
    '/api/approval-doc-types',
    '/api/admin/approval-doc-types',
    '/api/departments',
    '/api/admin/departments',
    '/api/menu-builder',
    '/api/admin/menus'
];

const getTtlForUrl = (url) => {
    for (const prefix of MASTER_PREFIXES) {
        if (url.startsWith(prefix)) return 5 * 60 * 1000; // 기준정보: 5분
    }
    return 30 * 1000; // 동적 업무 데이터: 30초
};

api.get = (url, config = {}) => {
    const isBlob = config.responseType === 'blob';
    const skipCache = config.skipCache ||
        isBlob ||
        (url.startsWith('/api/auth/') && !url.startsWith('/api/auth/me')) ||
        url.includes('/logs') ||
        url.includes('/bug-reports') ||
        url.includes('/stream') ||
        url.includes('/notifications/stream');

    const key = `${url}_${JSON.stringify(config.params || {})}`;

    // 1. SWR 캐시 확인
    if (!skipCache) {
        const cached = swrCache.get(key);
        if (cached) {
            // Stale 데이터인 경우 백그라운드 재검증 (Revalidate)
            if (swrCache.isStale(cached) && !cached.isRevalidating) {
                swrCache.setRevalidating(key, true);
                const ttl = getTtlForUrl(url);
                originalGet(url, { ...config, skipLoading: true, skipToast: true })
                    .then((freshRes) => {
                        swrCache.set(key, freshRes, ttl);
                    })
                    .catch((err) => {
                        console.debug('[SWR] Background revalidation failed:', err);
                    })
                    .finally(() => {
                        swrCache.setRevalidating(key, false);
                    });
            }
            // 캐시 데이터 0ms 즉시 반환
            return Promise.resolve(cached.data);
        }
    }

    // 2. 캐시 미스 시: In-Flight Request Deduplication 적용하여 단일 네트워크 호출
    if (config.skipDedup || isBlob) {
        return originalGet(url, config).then((res) => {
            if (!skipCache) swrCache.set(key, res, getTtlForUrl(url));
            return res;
        });
    }

    if (inFlightGetRequests.has(key)) {
        return inFlightGetRequests.get(key);
    }

    const promise = originalGet(url, config)
        .then((res) => {
            if (!skipCache) swrCache.set(key, res, getTtlForUrl(url));
            return res;
        })
        .finally(() => {
            inFlightGetRequests.delete(key);
        });

    inFlightGetRequests.set(key, promise);
    return promise;
};

// Dashboard
export const getDashboard = () =>
    api.get('/api/dashboard').then(res => res.data);

export const getDashboardStats = () =>
    api.get('/api/dashboard/stats').then(res => res.data);

// Auth
export const logout = () => {
    swrCache.invalidateByPrefix('/api/auth/me');
    return api.post('/api/auth/logout');
};
export const login = (username, password) => {
    const params = new URLSearchParams();
    params.append('username', username);
    params.append('password', password);
    return api.post('/api/auth/login', params, {
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
    });
};
export const getCurrentUser = (config = {}) => api.get('/api/auth/me', config);
export const checkUsername = (username) => api.post('/api/auth/check-username', { username });
export const verifySignupCompany = (payload) => api.post('/api/auth/verify-company', payload);
export const registerUser = (userData) => api.post('/api/auth/register', userData);
export const verifyEmail = (token) => api.get(`/api/auth/verify-email?token=${encodeURIComponent(token)}`);
export const changePassword = (data) => api.post('/api/auth/change-password', data);

// Password Reset Verification (2-Way 인증 및 신규 비밀번호 직접 재설정)
export const checkUserForPasswordReset = (username) => api.post('/api/auth/password-reset/check-user', { username });
export const sendPasswordResetCode = (username, method) => api.post('/api/auth/password-reset/send-code', { username, method });
export const verifyPasswordResetCode = (username, code) => api.post('/api/auth/password-reset/verify-code', { username, code });
export const confirmPasswordReset = (username, resetToken, newPassword) => api.post('/api/auth/password-reset/confirm', { username, resetToken, newPassword });
export const requestPasswordResetLink = (username, name, email) => api.post('/api/auth/password-reset/request-link', { username, name, email });
export const confirmPasswordResetByLink = (token, newPassword) => api.post('/api/auth/password-reset/token-confirm', { token, newPassword });

// System Settings
export const getSystemSettings = (forceRefresh = false) =>
    api.get('/api/system-settings', { skipCache: forceRefresh }).then(res => res.data);
export const saveSystemSettings = (settings) =>
    api.post('/api/system-settings', settings).then(res => res.data);
export const testSendEmail = (targetEmail) =>
    api.post('/api/system-settings/test-email', { targetEmail });

// Admin APIs
export const getUsers = (params = {}) => {
    const queryParams = new URLSearchParams();
    if (params.name) queryParams.append('name', params.name);
    if (params.companyName) queryParams.append('companyName', params.companyName);
    if (params.department) queryParams.append('department', params.department);
    if (params.role) queryParams.append('role', params.role);
    return api.get(`/api/admin/users?${queryParams.toString()}`);
};

// Role Management APIs
export const getRoles = (forceRefresh = false) =>
    api.get('/api/admin/roles', { skipCache: forceRefresh });
export const createRole = (data) => api.post('/api/admin/roles', data);
export const updateRole = (id, data) => api.put(`/api/admin/roles/${id}`, data);
export const deleteRole = (id) => api.delete(`/api/admin/roles/${id}`);
export const getRoleLogs = (id) => api.get(`/api/admin/roles/${id}/logs`);

export const approveUser = (id) => api.post(`/api/admin/users/${id}/approve`);
export const toggleUserStatus = (id) => api.post(`/api/admin/users/${id}/toggle-status`);
export const updateUserRole = (id, role, overrides) => api.put(`/api/admin/users/${id}/role`, { role, overrides }, /** @type {any} */ ({ skipToast: true }));
export const getUserPermissions = (id) => api.get(`/api/admin/users/${id}/permissions`);
export const saveUserPermissions = (id, items, reason) => api.put(`/api/admin/users/${id}/permissions`, { items, reason });
export const updateUserDepartment = (id, department) => api.put(`/api/admin/users/${id}/department`, { department });
export const adminResendVerification = (id) => api.post(`/api/admin/users/${id}/resend-verification`);
export const adminVerifyEmailManual = (id) => api.post(`/api/admin/users/${id}/verify-email-manual`);
export const resendVerificationEmail = (username) => api.post('/api/auth/resend-verification', { username });
export const unlockUser = (id) => api.put(`/api/admin/users/${id}/unlock`, {});
export const resetUserPassword = (id, payloadOrPassword) => {
    const body = typeof payloadOrPassword === 'string'
        ? { mode: 'MANUAL', newPassword: payloadOrPassword, bypassPolicy: true }
        : payloadOrPassword;
    return api.put(`/api/auth/reset-password/${id}`, body);
};

// Quality & WMS
export const getInboundData = (params = {}) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.excludeStatus) queryParams.append('excludeStatus', params.excludeStatus);
    if (params.grnNumber) queryParams.append('grnNumber', params.grnNumber);
    return api.get(`/api/quality/inbound?${queryParams.toString()}`);
};
export const updateInboundData = (id, data) => api.put(`/api/quality/inbound/${id}`, data);
export const batchUpdateInboundData = (updates) => api.put('/api/quality/inbound/batch', updates);
export const completeInboundInspection = (id) => api.post(`/api/quality/inbound/${id}/complete`);
export const getInboundHistory = (id) => api.get(`/api/quality/inbound/${id}/history`, { skipToast: true }).catch(() => ({ data: [] }));
export const deleteInbound = (id) => api.delete(`/api/quality/inbound/${id}`);
export const uploadCoaFile = async (file, productName = '', onUploadProgress = null) => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post(`/api/quality/inbound/upload-coa?productName=${encodeURIComponent(productName)}`, formData, {
        skipLoading: true,
        ...(typeof onUploadProgress === 'function' ? { onUploadProgress } : {})
    });
};
export const submitQualityReport = (report) => api.post('/api/quality/report', report);
export const triggerWmsFetch = () => api.post('/api/quality/fetch-wms');
export const getLotPpmAnalysis = (params = {}) => {
    const query = new URLSearchParams();
    if (params.itemCode) query.append('itemCode', params.itemCode);
    if (params.productName) query.append('productName', params.productName);
    if (params.lotNumber) query.append('lotNumber', params.lotNumber);
    if (params.startDate) query.append('startDate', params.startDate);
    if (params.endDate) query.append('endDate', params.endDate);
    if (params.groupByMaster !== undefined) query.append('groupByMaster', params.groupByMaster);
    return api.get(`/api/quality-analytics/lot-ppm?${query.toString()}`);
};
export const exportInboundExcel = (params) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.grnNumber) queryParams.append('grnNumber', params.grnNumber);
    return api.get(`/api/quality/export?${queryParams.toString()}`, { responseType: 'blob' });
};
export const importInboundExcel = (file) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post('/api/quality/import', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const downloadInboundTemplate = () => api.get('/api/quality/import-template', { responseType: 'blob' });
export const requestCoaEmails = (startDate, endDate, customEmails = {}) => api.post('/api/quality/request-coa', { startDate, endDate, customEmails });
export const getCoaRequestPreview = (startDate, endDate) => api.get(`/api/quality/request-coa/preview?startDate=${startDate}&endDate=${endDate}`);
export const getCoaRequestHistory = (params = {}) => {
    const query = new URLSearchParams();
    const isValid = (v) => v !== undefined && v !== null && String(v).trim() !== '' && String(v).trim().toUpperCase() !== 'ALL' && String(v).trim() !== '전체';
    if (isValid(params.manufacturer)) query.append('manufacturer', String(params.manufacturer).trim());
    if (isValid(params.status)) query.append('status', String(params.status).trim());
    if (isValid(params.startDate)) query.append('startDate', String(params.startDate).trim());
    if (isValid(params.endDate)) query.append('endDate', String(params.endDate).trim());
    const qs = query.toString();
    return api.get(qs ? `/api/quality/coa-requests/history?${qs}` : '/api/quality/coa-requests/history');
};
export const sendCoaReminders = (logIds) => api.post('/api/quality/coa-requests/remind', { logIds });
export const getInboundLabelInfo = (inboundId) => api.get(`/api/quality/inbound/${inboundId}/label-info`);
export const getNonConformingStats = () => api.get('/api/quality/non-conforming-stats', { skipToast: true });
export const getItemInspectionLevel = (itemCode) =>
    api.get(`/api/quality/inbound/inspection-level/${encodeURIComponent(itemCode)}`, { skipToast: true });
export const getInspectionGradeCriteria = () =>
    api.get('/api/quality-reports/inspection-grade-criteria', { skipToast: true });
export const updateInspectionGradeCriteria = (data) =>
    api.put('/api/quality-reports/inspection-grade-criteria', data);

// [성능 최적화] 마스터 데이터 프론트엔드 인메모리 캐시 (TTL 5분)
// [성능 최적화] 마스터 데이터 캐시 호환 래퍼
export const clearMasterDataCache = () => {
    swrCache.invalidateAll();
};

// Manufacturer APIs
export const getManufacturers = (forceRefresh = false) =>
    api.get('/api/manufacturers', { skipCache: forceRefresh });
export const createManufacturer = (m) => api.post('/api/manufacturers', m);
export const updateManufacturer = (id, m) => api.put(`/api/manufacturers/${id}`, m);
export const deleteManufacturer = (id) => api.delete(`/api/manufacturers/${id}`);
export const restoreManufacturer = (id) => api.post(`/api/manufacturers/${id}/restore`);
export const hardDeleteManufacturer = (id) => api.delete(`/api/manufacturers/${id}/hard`);
export const getCompanyDepartmentsAndEmails = (companyName) => api.get('/api/manufacturers/departments', { params: { companyName } });
export const getManufacturerScorecard = (id) => api.get(`/api/manufacturers/${id}/scorecard`);

// Brand APIs
export const getBrands = (forceRefresh = false) =>
    api.get('/api/brands', { skipCache: forceRefresh });
export const createBrand = (brand) => api.post('/api/brands', brand);
export const updateBrand = (id, brand) => api.put(`/api/brands/${id}`, brand);
export const deleteBrand = (id) => api.delete(`/api/brands/${id}`);

// Product APIs
export const getProducts = () => api.get('/api/products');
export const createProduct = (product) => api.post('/api/products', product);
export const updateProduct = (id, product) => api.put(`/api/products/${id}`, product);
export const getProductById = (id) => api.get(`/api/products/${id}`);
export const getSharedManufacturers = (id) => api.get(`/api/products/${id}/shared-manufacturers`);
export const uploadFile = async (file, productName = '') => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post(`/api/products/upload?productName=${encodeURIComponent(productName)}`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const uploadIngredients = (file) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post('/api/products/upload-ingredients', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const getProductHistory = (id) => api.get(`/api/products/${id}/history`, { skipToast: true }).catch(() => ({ data: [] }));
export const deleteProduct = (id) => api.delete(`/api/products/${id}`);
export const restoreProduct = (id) => api.post(`/api/products/${id}/restore`);
export const restoreDeletedClaim = (id) => api.post(`/api/claims/${id}/restore`);
export const getActiveMailTemplates = (category) => api.get(`/api/mail-templates/active${category ? `?category=${category}` : ''}`);
export const getClaimEmailPreview = (id, templateCode) => api.get(`/api/claims/${id}/email-preview?templateCode=${templateCode}`);
export const sendClaimEmail = (id, emailForm, confirmation) => api.post(`/api/claims/${id}/send-email`, emailForm,
    confirmation ? { headers: { [RECIPIENT_HEADER]: confirmation } } : undefined);
/** 저장 전에 수신자를 확인한다. 확인한 값은 응답의 config.headers 에 남는다. */
export const checkClaimRecipients = (id, toEmail) =>
    api.post(`/api/claims/${id}/recipient-check`, { toEmail }, /** @type {any} */ ({ skipToast: true }));
export const classifyRecipients = (manufacturers, emails) =>
    api.post('/api/mail-recipients/classify', { manufacturers, emails },
        /** @type {any} */ ({ skipToast: true, skipLoading: true, skipBugReport: true }));
export const hardDeleteProduct = (id) => api.delete(`/api/products/${id}/hard`);
export const checkDuplicateItemCode = (itemCode) => api.get(`/api/products/check-duplicate/${itemCode}`);
export const loadMasterProduct = (itemCode) => api.get(`/api/products/master/${itemCode}`, { skipToast: true }).catch(() => ({ data: null }));
export const getProductByItemCode = loadMasterProduct;
export const searchProducts = (params) => {
    const queryParams = new URLSearchParams();
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.englishProductName) queryParams.append('englishProductName', params.englishProductName);
    if (params.brand) queryParams.append('brand', params.brand);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.ingredients) queryParams.append('ingredients', params.ingredients);
    if (params.isMaster !== undefined) queryParams.append('isMaster', params.isMaster);
    if (params.channelNames && params.channelNames.length > 0) {
        params.channelNames.forEach(ch => queryParams.append('channelNames', ch));
    }
    if (params.page !== undefined) queryParams.append('page', params.page);
    if (params.size !== undefined) queryParams.append('size', params.size);
    return api.get(`/api/products/search?${queryParams.toString()}`);
};
export const exportProductsExcel = (params) => {
    const queryParams = new URLSearchParams();
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.englishProductName) queryParams.append('englishProductName', params.englishProductName);
    if (params.brand) queryParams.append('brand', params.brand);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.ingredients) queryParams.append('ingredients', params.ingredients);
    return api.get(`/api/products/export?${queryParams.toString()}`, { responseType: 'blob' });
};
export const scanComplianceIngredients = (payload) => api.post('/api/compliance/scan', payload);
export const evaluateIngredientPrecautions = (payload, config = { skipToast: true }) => api.post('/api/compliance/evaluate-precautions', payload, config);
export const downloadIngredientTemplate = () => api.get('/api/products/ingredient-template', { responseType: 'blob' });

// Packaging Spec APIs
export const getPackagingSpecs = (productId) => api.get(`/api/packaging-specs/product/${productId}`);
export const getFullPackagingSpec = (productId) => api.get(`/api/packaging-specs/full/product/${productId}`);
export const saveFullPackagingSpec = (dto) => api.post('/api/packaging-specs/save-full', dto);
export const getProductInfoByItemCode = (itemCode) => api.get(`/api/packaging-specs/product-info/${itemCode}`);
export const createPackagingSpec = (productId) => api.post(`/api/packaging-specs/product/${productId}`);
export const savePackagingSpec = (spec) => api.post('/api/packaging-specs', spec); // This might be used for updates
export const copyMasterPackagingSpec = (productId, masterProductId) =>
    api.post(`/api/packaging-specs/copy-master?productId=${productId}&masterProductId=${masterProductId}`);
export const downloadPackagingSpecExcel = (productId) => api.get(`/api/packaging-specs/export-excel/${productId}`, {
    responseType: 'blob',
    headers: {
        'Accept': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet, application/octet-stream'
    }
});
export const downloadPackagingSpecPdf = (productId) => api.get(`/api/packaging-specs/export-pdf/${productId}`, {
    responseType: 'blob',
    headers: {
        'Accept': 'application/pdf, application/octet-stream'
    }
});
export const getPackagingMethodImages = (specId) => api.get(`/api/packaging-specs/${specId}/method-images`);
export const copyPackagingMethodImagesFromProduct = (targetSpecId, sourceItemCode) =>
    api.post(`/api/packaging-specs/${targetSpecId}/method-images/copy-from-product/${encodeURIComponent(sourceItemCode)}`);
export const aggregateBomByComponents = (components) =>
    api.post('/api/packaging-specs/components/aggregate-bom', components);
export const uploadPackagingSpec3DSnapshot = (specId, mode, imageBase64, viewConfig = null) =>
    api.post(`/api/packaging-specs/${specId}/3d-snapshot`, { mode, imageBase64, viewConfig });
export const uploadPackagingSpecLabelImage = (specId, labelType, file) => {
    const formData = new FormData();
    formData.append('labelType', labelType);
    formData.append('file', file);
    return api.post(`/api/packaging-specs/${specId}/label-image`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const getProductBomSummaries = (params = {}) => {
    const query = new URLSearchParams();
    if (params.productId) query.append('productId', params.productId);
    if (params.itemCode) query.append('itemCode', params.itemCode);
    if (params.keyword) query.append('keyword', params.keyword);
    if (params.bomType) query.append('bomType', params.bomType);
    if (params.latestOnly !== undefined) query.append('latestOnly', params.latestOnly);
    const qs = query.toString();
    return api.get(`/api/packaging-specs/product-bom-summary${qs ? `?${qs}` : ''}`);
};


// Production Audit (Photo Audit) APIs
export const getProductionAudits = (manufacturerName, params = {}) => {
    const query = new URLSearchParams();
    if (manufacturerName) query.append('manufacturerName', manufacturerName);
    if (params?.startDate) query.append('startDate', params.startDate);
    if (params?.endDate) query.append('endDate', params.endDate);
    if (params?.all) query.append('all', 'true');
    const qs = query.toString();
    return api.get(`/api/production-audits${qs ? `?${qs}` : ''}`);
};
export const getProductionAuditById = (id) =>
    api.get(`/api/production-audits/${id}`);
export const getPendingProductionAudits = (manufacturerName) =>
    api.get(`/api/production-audits/pending${manufacturerName ? `?manufacturerName=${encodeURIComponent(manufacturerName)}` : ''}`);
export const getProductionAuditPackagingContext = (itemCode) =>
    api.get(`/api/production-audits/packaging-context/${encodeURIComponent(itemCode)}`, { skipToast: true });
export const createProductionAudit = (data) => api.post(`/api/production-audits`, data);
export const updateProductionAudit = (id, data) => api.put(`/api/production-audits/${id}`, data);
export const deleteProductionAudit = (id) => api.delete(`/api/production-audits/${id}`);
export const toggleProductDisclosure = (itemCode, isDisclosed) =>
    api.patch(`/api/production-audits/pending/${encodeURIComponent(itemCode)}/disclosure`, { isDisclosed });
export const getProductionAuditHistory = (id) => api.get(`/api/production-audits/${id}/history`);
export const getProductionAuditEmailPreview = (id) => api.get(`/api/production-audits/${id}/email-preview`);
export const sendProductionAuditEmail = (id, emailRequest) => api.post(`/api/production-audits/${id}/send-email`, emailRequest);
export const exportAuditsExcel = (params) => {
    const queryParams = new URLSearchParams();
    if (params.manufacturerName) queryParams.append('manufacturerName', params.manufacturerName);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.all) queryParams.append('all', 'true');
    return api.get(`/api/production-audits/export?${queryParams.toString()}`, { responseType: 'blob' });
};

// Master Data APIs (Feature 2, 11)
export const getMasterTemplates = () => api.get('/api/admin/master-data/templates', { skipToast: true }).catch(() => ({ data: [] }));
export const saveMasterTemplate = (template) => api.post('/api/admin/master-data/templates', template);
export const getMasterMaterials = (forceRefresh = false) =>
    api.get('/api/admin/master-data/materials', { skipCache: forceRefresh, skipToast: true }).catch(() => ({ data: [] }));
export const getMasterMaterialsSearch = (params = {}) => {
    const queryParams = new URLSearchParams();
    if (params.bomCode) queryParams.append('bomCode', params.bomCode);
    if (params.componentName) queryParams.append('componentName', params.componentName);
    if (params.type) queryParams.append('type', params.type);
    if (params.detailedType) queryParams.append('detailedType', params.detailedType);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    return api.get(`/api/admin/master-data/materials/search?${queryParams.toString()}`, { skipToast: true }).catch(() => ({ data: [] }));
};
export const saveMasterMaterial = (material) => api.post('/api/admin/master-data/materials', material);
export const checkBomCodeExists = (bomCode) => api.get(`/api/admin/master-data/materials/check-bom-code?bomCode=${bomCode}`);
export const generateBomCode = (type) => api.get(`/api/admin/master-data/materials/generate-code${type ? `?type=${encodeURIComponent(type)}` : ''}`);
export const getMasterStickers = () => api.get('/api/admin/master-data/stickers', { skipToast: true }).catch(() => ({ data: [] }));
export const saveMasterSticker = (sticker) => api.post('/api/admin/master-data/stickers', sticker);

// --- Sales Channels (Distribution Channel Management) ---
export const getSalesChannels = (forceRefresh = false) =>
    api.get('/api/admin/master-data/sales-channels', { skipCache: forceRefresh, skipToast: true }).catch(() => ({ data: [] }));
export const getActiveSalesChannels = (forceRefresh = false) =>
    api.get('/api/admin/master-data/sales-channels/active', { skipCache: forceRefresh, skipToast: true }).catch(() => ({ data: [] }));
export const saveSalesChannel = (channel) => api.post('/api/admin/master-data/sales-channels', channel);
export const toggleSalesChannel = (id) => api.post(`/api/admin/master-data/sales-channels/${id}/toggle`);
export const deleteSalesChannel = (id) => api.delete(`/api/admin/master-data/sales-channels/${id}`);
export const getChannelSpecialNotes = (channelId) => api.get(`/api/sales-channels/${channelId}/special-notes`, { skipToast: true }).catch(() => ({ data: { notes: [] } }));

// Master Data Upload (Common)
export const uploadMasterFile = async (file, prefix = 'MASTER') => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    formData.append('prefix', prefix);
    return api.post('/api/admin/master-data/upload', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};

// BOM Category APIs (New - Relocated to stable MasterDataController)
export const getActiveBomCategories = (forceRefresh = false) =>
    api.get('/api/admin/master-data/bom-categories/active', { skipCache: forceRefresh });
export const getAllBomCategories = () => api.get('/api/admin/master-data/bom-categories/all');
export const saveBomCategory = (category) => api.post('/api/admin/master-data/bom-categories', category);
export const softDeleteBomCategory = (id) => api.delete(`/api/admin/master-data/bom-categories/${id}/soft`);
export const hardDeleteBomCategory = (id) => api.delete(`/api/admin/master-data/bom-categories/${id}/hard`);

// Global Admin & Profile APIs
export const getAdminLogs = (params = {}) => {
    const queryParams = new URLSearchParams();
    if (params.entityType) queryParams.append('entityType', params.entityType);
    if (params.entityId) queryParams.append('entityId', params.entityId);
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.page !== undefined) queryParams.append('page', params.page);
    if (params.size !== undefined) queryParams.append('size', params.size);
    return api.get(`/api/admin/logs?${queryParams.toString()}`);
};
export const rollbackAuditLog = (logId) => api.post(`/api/admin/logs/${logId}/restore`);
export const updateProfile = (profileData) => api.put('/api/auth/profile', profileData);

// Page View Logging (비인증 경량 로깅: withCredentials: false로 Preflight CORS 원천 방지)
export const logPageView = (data) => bugReportAxios.post('/api/logs/access/page-move', data).catch(() => { });

// User Access Logs
export const getAccessLogs = (params = {}) => {
    const query = {};
    if (params?.keyword) query.keyword = params.keyword;
    if (params?.startDate) {
        query.startDate = params.startDate.includes('T') ? params.startDate : `${params.startDate}T00:00:00`;
    }
    if (params?.endDate) {
        query.endDate = params.endDate.includes('T') ? params.endDate : `${params.endDate}T23:59:59`;
    }
    if (Object.keys(query).length > 0) {
        query.page = params?.page ?? 0;
        query.size = params?.size ?? 500;
    }
    return api.get('/api/logs/access', { params: query }).then(res => {
        const d = res.data;
        if (d && Array.isArray(d.content)) return d.content;
        return Array.isArray(d) ? d : [];
    });
};

// Bug Reports
export const submitBugReport = (report = {}) => {
    const reporterInfo = getFormattedReporterInfo();
    const screenName = report?.screenName || report?.pageName || window.__QMS_ACTIVE_PAGE__ || window.location.pathname || '시스템 공통';
    const url = report?.url || report?.pageUrl || (typeof window !== 'undefined' ? (window.location.href || window.location.origin + '/') : '/');
    const description = report?.description || report?.errorMessage || '오류가 발생했습니다.';
    const serverError = report?.serverError || (report?.errorMessage ? `[에러메시지] ${report.errorMessage}` : null);
    const steps = report?.steps || report?.stackTrace || '시스템 전역에서 예외 상황이 감지되었습니다.';

    const detectEnv = () => {
        if (typeof window === 'undefined') return 'PROD';
        const h = window.location.hostname || '';
        return (h === 'localhost' || h === '127.0.0.1' || h.startsWith('192.168.')) ? 'LOCAL' : 'PROD';
    };

    const payload = {
        ...report,
        reportType: report?.reportType || 'BUG',
        environment: report?.environment || detectEnv(),
        screenName: String(screenName).trim() || '시스템 공통',
        url: String(url).slice(0, 1000),
        description: String(description).trim().slice(0, 5000) || '오류 발생',
        serverError: serverError ? String(serverError).slice(0, 2000) : null,
        steps: steps ? String(steps).slice(0, 3000) : null,
        severity: report?.severity || 'HIGH',
        errorCategory: report?.errorCategory || 'API_400_SAVE_ERROR',
        reporterName: (report?.reporterName && report?.reporterName !== 'ANONYMOUS_USER' && !String(report?.reporterName).includes('null') && !String(report?.reporterName).includes('undefined'))
            ? report.reporterName
            : reporterInfo.name,
        reporterUsername: (report?.reporterUsername && report?.reporterUsername !== 'unknown' && report?.reporterUsername !== 'anonymous')
            ? report.reporterUsername
            : reporterInfo.username
    };
    return bugReportAxios.post('/api/bug-reports', payload).then(res => res.data);
};
export const submitFeedback = (formData) => api.post('/api/bug-reports/feedback', formData, {
    headers: { 'Content-Type': undefined },
    skipBugReport: true
}).then(res => res.data);
export const getBugReports = (reportType = '', params = {}) => {
    const query = new URLSearchParams();
    if (reportType && reportType !== 'ALL') query.append('reportType', reportType);
    if (params?.startDate) query.append('startDate', params.startDate);
    if (params?.endDate) query.append('endDate', params.endDate);
    if (params?.all) query.append('all', 'true');
    const qs = query.toString();
    return api.get(`/api/bug-reports${qs ? `?${qs}` : ''}`).then(res => res.data);
};
export const deleteBugReport = (id) => api.delete(`/api/bug-reports/${id}`).then(res => res.data);
export const getOpenBugReportCount = () => api.get('/api/bug-reports/open-count', { skipLoading: true, skipToast: true }).then(res => res.data?.openCount ?? 0).catch(() => 0);
export const updateBugReportStatus = (id, status) => api.patch(`/api/bug-reports/${id}/status`, { status }).then(res => res.data);
export const markBugReportsAsReadBatch = (ids) => api.post('/api/bug-reports/read-batch', { ids }).then(res => res.data);
export const updateBugReportsBatchStatus = (ids, status) => api.post('/api/bug-reports/batch-status', { ids, status }).then(res => res.data);
export const markAllBugReportsAsRead = () => api.post('/api/bug-reports/read-all').then(res => res.data);

// Claim APIs
export const getClaims = (params = {}, config = {}) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.country) queryParams.append('country', params.country);
    if (params.qualityStatus) queryParams.append('qualityStatus', params.qualityStatus);
    if (params.claimNumber) queryParams.append('claimNumber', params.claimNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.sharedWithManufacturer !== undefined && params.sharedWithManufacturer !== '') {
        queryParams.append('sharedWithManufacturer', params.sharedWithManufacturer);
    }
    return api.get(`/api/claims?${queryParams.toString()}`, config);
};
export const getClaimsPaged = (params = {}, page = 0, size = 50, config = {}) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.country) queryParams.append('country', params.country);
    if (params.qualityStatus) queryParams.append('qualityStatus', params.qualityStatus);
    if (params.claimNumber) queryParams.append('claimNumber', params.claimNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.sharedWithManufacturer !== undefined && params.sharedWithManufacturer !== '') {
        queryParams.append('sharedWithManufacturer', params.sharedWithManufacturer);
    }
    if (params.isCriticalClaim !== undefined && params.isCriticalClaim !== '') {
        queryParams.append('isCriticalClaim', params.isCriticalClaim);
    }
    if (params.consumerReplyNeeded) queryParams.append('consumerReplyNeeded', params.consumerReplyNeeded);
    queryParams.append('page', page);
    queryParams.append('size', size);
    return api.get(`/api/claims/paged?${queryParams.toString()}`, config);
};
export const getDebugStatus = () => api.get('/api/claims/stats/status');
export const getClaimDashboard = (params = {}, config = {}) => {
    let url = '/api/claims/dashboard';
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);

    const qStr = queryParams.toString();
    if (qStr) url += '?' + qStr;

    return api.get(url, config);
};

export const getClaimById = (id, fromEmail = false) => api.get(`/api/claims/${id}${fromEmail ? '?fromEmail=true' : ''}`);
export const createClaim = (claim) => api.post('/api/claims', claim);
export const updateClaim = (id, data) => api.put(`/api/claims/${id}`, data);
export const deleteClaim = (id) => api.delete(`/api/claims/${id}`);
export const reRequestCriticalCapa = (id, reason) => api.post(`/api/claims/${id}/re-request`, { reason }).then(res => res.data);
export const uploadClaimResponse = (id, file, productName) => {
    const formData = new FormData();
    formData.append('file', file);
    if (productName) formData.append('productName', productName);
    return api.post(`/api/claims/${id}/upload-response`, formData, { headers: { 'Content-Type': 'multipart/form-data' } });
};
export const uploadClaimPhoto = async (file) => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post(`/api/claims/upload-photo`, formData, { headers: { 'Content-Type': 'multipart/form-data' } });
};
export const exportClaimsExcel = (params) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.country) queryParams.append('country', params.country);
    if (params.qualityStatus) queryParams.append('qualityStatus', params.qualityStatus);
    if (params.claimNumber) queryParams.append('claimNumber', params.claimNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.sharedWithManufacturer !== undefined && params.sharedWithManufacturer !== '') {
        queryParams.append('sharedWithManufacturer', params.sharedWithManufacturer);
    }
    if (params.isCriticalClaim !== undefined && params.isCriticalClaim !== '') {
        queryParams.append('isCriticalClaim', params.isCriticalClaim);
    }
    if (params.consumerReplyNeeded) queryParams.append('consumerReplyNeeded', params.consumerReplyNeeded);
    return api.get(`/api/claims/export?${queryParams.toString()}`, { responseType: 'blob' });
};
export const getClaimDashboardStats = (startDate, endDate, itemCode, productName, manufacturer) => {
    const params = new URLSearchParams();
    if (startDate) params.append('startDate', startDate);
    if (endDate) params.append('endDate', endDate);
    if (itemCode) params.append('itemCode', itemCode);
    if (productName) params.append('productName', productName);
    if (manufacturer) params.append('manufacturer', manufacturer);
    return api.get(`/api/claims/dashboard?${params.toString()}`);
};

export const getClaimHistory = (id) => api.get(`/api/claims/${id}/history`);

// Dashboard Layout APIs
export const getDashboardLayouts = () => api.get('/api/dashboard-layouts').then(res => res.data);
export const createDashboardLayout = (data) => api.post('/api/dashboard-layouts', data).then(res => res.data);
export const updateDashboardLayout = (id, data) => api.put(`/api/dashboard-layouts/${id}`, data).then(res => res.data);
export const deleteDashboardLayout = (id) => api.delete(`/api/dashboard-layouts/${id}`);

// Page Guide Management
export const getPageGuides = () => api.get('/api/guides').then(res => res.data);
export const getPageGuide = (pageKey) => api.get(`/api/guides/${pageKey}`, { skipToast: true }).then(res => res.data);
export const savePageGuide = (data) => api.post('/api/guides', data).then(res => res.data);
export const deletePageGuide = (id) => api.delete(`/api/guides/${id}`);

// [휴지통 관련]
export const getTrashItems = () => api.get('/api/admin/trash');
export const restoreTrashItem = (type, id) => api.post(`/api/admin/trash/${type}/${id}/restore`);
export const hardDeleteTrashItem = (type, id) => api.delete(`/api/admin/trash/${type}/${id}`);

// Manufacturer Audit Management
export const getAuditGradeThresholds = () => api.get('/api/audit-templates/grade-thresholds').then(res => res.data);
export const getAuditTemplates = () => api.get('/api/audit-templates').then(res => res.data);
export const getAuditTemplate = (id) => api.get(`/api/audit-templates/${id}`).then(res => res.data);
export const uploadAuditPhoto = async (file) => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post('/api/manufacturer-audits/upload-photo', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const saveAuditTemplate = (data) => api.post('/api/audit-templates', data).then(res => res.data);
export const deleteAuditTemplate = (id) => api.delete(`/api/audit-templates/${id}`);

export const searchManufacturerAudits = (params) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.manufacturerName) queryParams.append('manufacturerName', params.manufacturerName);
    return api.get(`/api/manufacturer-audits/search?${queryParams.toString()}`).then(res => res.data);
};
export const saveManufacturerAudit = (data) => {
    if (data.id) return api.put(`/api/manufacturer-audits/${data.id}`, data).then(res => res.data);
    return api.post('/api/manufacturer-audits', data).then(res => res.data);
};
export const deleteManufacturerAudit = (id) => api.delete(`/api/manufacturer-audits/${id}`);

// --- Mail Template APIs ---
export const getMailTemplates = (forceRefresh = false) => api.get('/api/mail-templates', { skipCache: forceRefresh });
export const createMailTemplate = (data) => api.post('/api/mail-templates', data);
export const updateMailTemplate = (id, data) => api.put(`/api/mail-templates/${id}`, data);
export const deleteMailTemplate = (id) => api.delete(`/api/mail-templates/${id}`);

// --- Mail Dispatch History & Lead Time Analytics APIs ---
export const getMailHistoriesByDomain = (domain, sourceId, forceRefresh = false) => api.get(`/api/mail-histories/domain/${domain}/${sourceId}`, { skipCache: forceRefresh });
export const getAllMailHistories = (forceRefresh = false, params = {}) => {
    const isObj = typeof forceRefresh === 'object' && forceRefresh !== null;
    const effectiveParams = isObj ? forceRefresh : params;
    const skipCache = isObj ? Boolean(effectiveParams.forceRefresh) : Boolean(forceRefresh);
    const query = {};
    if (effectiveParams?.startDate) query.startDate = effectiveParams.startDate;
    if (effectiveParams?.endDate) query.endDate = effectiveParams.endDate;
    if (effectiveParams?.all) query.all = true;
    return api.get('/api/mail-histories/all', { params: query, skipCache });
};
export const getManufacturerLeadTimeStats = (forceRefresh = false) => api.get('/api/mail-histories/analytics/manufacturer-lead-time', { skipCache: forceRefresh });
export const markMailHistoryReplied = (id, remarks) => api.post(`/api/mail-histories/${id}/mark-replied`, { remarks });
export const sendMailHistoryReminder = (id) => api.post(`/api/mail-histories/${id}/send-reminder`);

// --- Announcement APIs ---
export const getAnnouncements = () => api.get('/api/announcements');
export const getActiveAnnouncements = () => api.get('/api/announcements/active');
export const saveAnnouncement = (data) => {
    if (data.id) return api.put(`/api/announcements/${data.id}`, data);
    return api.post('/api/announcements', data);
};
export const deleteAnnouncement = (id) => api.delete(`/api/announcements/${id}`);

// --- Announcement Category APIs ---
export const getAnnouncementCategories = () => api.get('/api/announcements/categories');
export const saveAnnouncementCategory = (data) => {
    if (data.id) return api.put(`/api/announcements/categories/${data.id}`, data);
    return api.post('/api/announcements/categories', data);
};
export const deleteAnnouncementCategory = (id) => api.delete(`/api/announcements/categories/${id}`);

// --- Announcement Email ---
export const sendAnnouncementEmail = (id, data) => api.post(`/api/announcements/${id}/send-email`, data);
export const getAnnouncementRecipients = (id) => api.get(`/api/announcements/${id}/recipients`).then(res => res.data);
export const previewAnnouncementRecipients = (data) => api.post('/api/announcements/preview-recipients', data).then(res => res.data);
// [성능 및 깜빡임 방지] 수신자 검색 인메모리 캐시 (0ms 즉시 응답 & 전역 스피너 비활성화)
const recipientSearchCache = new Map();

export const searchUserRecipients = async (keyword) => {
    const trimmed = (keyword || '').trim().toLowerCase();
    if (!trimmed) return [];

    const cached = recipientSearchCache.get(trimmed);
    if (cached && (Date.now() - cached.timestamp < 300000)) { // 5분 캐시
        return cached.data;
    }

    try {
        const res = await api.get('/api/announcements/search-recipients', {
            params: { keyword: trimmed },
            skipLoading: true, // 전역 스피너/화면 깜빡임 원천 차단
            skipToast: true
        });
        const data = res.data || [];
        recipientSearchCache.set(trimmed, { data, timestamp: Date.now() });
        return data;
    } catch (err) {
        return [];
    }
};

export const searchAnnouncementRecipients = searchUserRecipients;

let recipientDirectoryCache = { data: null, timestamp: 0, promise: null };

export const fetchRecipientDirectory = async (manufacturerName = '') => {
    const mfrKey = (manufacturerName || '').trim().toLowerCase();
    if (!mfrKey && recipientDirectoryCache.data && (Date.now() - recipientDirectoryCache.timestamp < 120000)) {
        return recipientDirectoryCache.data;
    }
    if (!mfrKey && recipientDirectoryCache.promise) {
        return recipientDirectoryCache.promise;
    }

    const req = api.get('/api/announcements/search-recipients', {
        params: mfrKey ? { manufacturerName: manufacturerName.trim() } : { includeAll: true },
        skipLoading: true,
        skipToast: true
    }).then(res => {
        const list = Array.isArray(res.data) ? res.data : [];
        if (!mfrKey) {
            recipientDirectoryCache = { data: list, timestamp: Date.now(), promise: null };
        }
        return list;
    }).catch(() => {
        if (!mfrKey) recipientDirectoryCache.promise = null;
        return [];
    });

    if (!mfrKey) {
        recipientDirectoryCache.promise = req;
    }
    return req;
};

export const getMailCategories = () => api.get('/api/mail-categories');
export const createMailCategory = (data) => api.post('/api/mail-categories', data);
export const updateMailCategory = (id, data) => api.put(`/api/mail-categories/${id}`, data);
export const deleteMailCategory = (id) => api.delete(`/api/mail-categories/${id}`);

export const exportAuditToExcel = (id) => api.get(`/api/manufacturer-audits/${id}/export/excel`, { responseType: 'blob' }).then(res => res.data);
export const getManufacturerAuditHistory = (id) => api.get(`/api/manufacturer-audits/${id}/history`).then(res => res.data);

// export const exportAuditToPdf = (id) => api.get(`/api/manufacturer-audits/${id}/export/pdf`, { responseType: 'blob' }).then(res => res.data);

// --- Manufacturer Categories ---
export const getManufacturerCategories = () => api.get('/api/manufacturer-categories').then(res => res.data);
export const saveManufacturerCategory = (category) => {
    if (category.id) return api.put(`/api/manufacturer-categories/${category.id}`, category).then(res => res.data);
    return api.post('/api/manufacturer-categories', category).then(res => res.data);
};
export const deleteManufacturerCategory = (id) => api.delete(`/api/manufacturer-categories/${id}`);

// --- System Settings ---
export const getSystemSetting = (key) => api.get(`/api/system-settings/${encodeURIComponent(key)}`);
export const saveSystemSetting = (key, value) => {
    if (typeof key === 'object' && key !== null) {
        return api.post('/api/system-settings', key).then(res => res.data);
    }
    return api.post(`/api/system-settings/${encodeURIComponent(key)}`, { value });
};
export const deleteSystemSetting = (key) => api.delete(`/api/system-settings/${encodeURIComponent(key)}`);

// --- Notification APIs ---
export const getMyNotifications = (params = {}) => {
    const query = {};
    if (params?.startDate) query.startDate = params.startDate;
    if (params?.endDate) query.endDate = params.endDate;
    if (params?.all) query.all = true;
    return api.get('/api/notifications', { params: query, skipLoading: true, skipToast: true }).catch(() => ({ data: [] }));
};
export const getUnreadNotificationCount = () => api.get('/api/notifications/unread-count', { skipLoading: true, skipToast: true }).catch(() => ({ data: 0 }));
export const readNotification = (id) => api.post(`/api/notifications/${id}/read`);
export const readAllNotifications = () => api.post('/api/notifications/read-all');
export const readBatchNotifications = (ids) => api.post('/api/notifications/read-batch', { ids });
export const deleteNotification = (id) => api.delete(`/api/notifications/${id}`);
export const deleteBatchNotifications = (ids) => api.post('/api/notifications/delete-batch', { ids });

// --- Notification Settings APIs ---
export const getNotificationSettings = () => api.get('/api/notifications/settings').then(res => res.data);
export const createNotificationSetting = (setting) => api.post('/api/notifications/settings', setting).then(res => res.data);
export const updateNotificationSetting = (id, payload) => api.put(`/api/notifications/settings/${id}`, payload).then(res => res.data);

export default api;

export const getProductTestReports = (productId) => api.get(`/api/products/${productId}/test-reports`);
export const addProductTestReport = (productId, data) => api.post(`/api/products/${productId}/test-reports`, data);
export const deleteProductTestReport = (reportId) => api.delete(`/api/products/test-reports/${reportId}`);

// [오프라인 큐 전송 기능] 저장된 미전송 버그리포트를 서버가 정상화되었을 때 전송합니다.
let isFlushing = false;
let lastFlushTime = 0;
let consecutiveFailures = 0;
let flushDisabledUntil = 0;

export const flushPendingBugReports = async () => {
    const now = Date.now();

    // 연속 실패 시 일정 시간(예: 3분) 동안 큐 전송 시도 자체를 비활성화하여 리소스 무한 소모 방지
    if (now < flushDisabledUntil) {
        return;
    }

    // 쿨다운을 60초로 늘려 빈번한 API 콜을 억제합니다.
    if (isFlushing || (now - lastFlushTime < 60000)) return;

    try {
        const queue = JSON.parse(localStorage.getItem('qms_pending_bug_reports') || '[]');
        if (queue.length === 0) return;

        // 큐 항목별 24시간 TTL 필터링 (너무 오래된 정보는 자동 유실 처리)
        const ONE_DAY_MS = 24 * 60 * 60 * 1000;
        const validQueue = queue.filter(report => {
            if (!report.queuedAt) return true;
            return (now - new Date(report.queuedAt).getTime()) < ONE_DAY_MS;
        });

        if (validQueue.length === 0) {
            localStorage.removeItem('qms_pending_bug_reports');
            return;
        }

        isFlushing = true;
        lastFlushTime = now;

        console.log(`[QMS] Flushing ${validQueue.length} pending offline bug reports...`);
        const remaining = [];
        let hasErrorThisRun = false;

        for (const report of validQueue) {
            if (hasErrorThisRun) {
                remaining.push(report);
                continue;
            }

            const currentRetry = (report.retryCount || 0) + 1;
            if (currentRetry > 10) {
                console.warn(`[QMS] Bug report exceeded max retries (10 attempts). Dropping report:`, report.description);
                continue; // 10회 초과 시 제거 (remaining에 추가하지 않음)
            }

            try {
                await bugReportAxios.post('/api/bug-reports', report);
                consecutiveFailures = 0;
            } catch (err) {
                console.error(`Failed to flush offline report (attempt ${currentRetry}/10):`, err);
                if (err?.response?.status === 403) {
                    console.warn(`[QMS] 403 Forbidden received. Dropping stale offline bug report.`);
                } else {
                    remaining.push({ ...report, retryCount: currentRetry });
                }
                hasErrorThisRun = true;
                consecutiveFailures++;
            }
        }

        if (remaining.length > 0) {
            // 최대 50건까지 FIFO 유지
            const trimmedQueue = remaining.slice(-50);
            localStorage.setItem('qms_pending_bug_reports', JSON.stringify(trimmedQueue));

            // 5회 이상 연속 실패 시 2분 쿨다운
            if (consecutiveFailures >= 5) {
                console.warn("[QMS] Bug reports keep failing. Disabling queue flush for 2 minutes.");
                flushDisabledUntil = now + (2 * 60 * 1000);
            }
        } else {
            localStorage.removeItem('qms_pending_bug_reports');
            console.log("[QMS] All pending bug reports flushed successfully.");
        }
    } catch (err) {
        console.error("Error during flushing pending bug reports:", err);
    } finally {
        isFlushing = false;
    }
};

// 모듈이 처음 로드될 때 및 주기적으로 flush 시도
setTimeout(() => {
    flushPendingBugReports();
}, 5000);

// 2분 간격으로 백그라운드 재시도
setInterval(() => {
    flushPendingBugReports();
}, 120000);

/**
 * 품목 자동검증 API
 */
export const checkProductSpaceRatio = (productId) => {
    return api.post(`/api/products/${productId}/space-ratio-check`, {}, { skipToast: true }).catch(() => ({ data: null }));
};

/**
 * 독립 계산기 API
 */
export const calculateSpaceRatio = (params) => {
    return api.post(`/api/space-ratio/calculator`, params);
};

/**
 * 이력 로그 조회 API
 */
export const getSpaceRatioLogs = (page = 0, size = 20) => {
    return api.get(`/api/space-ratio/logs?page=${page}&size=${size}`);
};

// ════════════════════════════════════════════════════════════════
// 📋 전자결재 (Approval) & 부서/역할 관리 API
// ════════════════════════════════════════════════════════════════

// 1. 부서 및 부서 역할 관리 API
export const fetchActiveDepartments = (companyName) =>
    api.get('/api/departments', { params: { companyName }, skipToast: true });

export const fetchCompanyUsersForApproval = (keyword, companyName) =>
    api.get('/api/departments/users', { params: { keyword, companyName }, skipToast: true });

export const fetchAdminDepartments = (companyName, activeOnly = false) =>
    api.get('/api/admin/departments', { params: { companyName, activeOnly } });

export const fetchAdminDepartment = (id) =>
    api.get(`/api/admin/departments/${id}`);

export const saveDepartment = (data) =>
    data.id ? api.put(`/api/admin/departments/${data.id}`, data) : api.post('/api/admin/departments', data);

export const deleteDepartment = (id) =>
    api.delete(`/api/admin/departments/${id}`);

export const assignDepartmentRole = (deptId, data) =>
    api.post(`/api/admin/departments/${deptId}/roles`, data);

export const removeDepartmentRole = (deptId, roleCode) =>
    api.delete(`/api/admin/departments/${deptId}/roles/${roleCode}`);

export const fetchDepartmentRoleHistory = (deptId) =>
    api.get(`/api/admin/departments/${deptId}/roles`);

export const initBatchDepartments = (companyName) =>
    api.post('/api/admin/departments/batch-init', null, { params: companyName ? { companyName } : {} });

// 2. 결재 문서유형 & 템플릿 & 알림규칙 관리 API
export const fetchApprovalDocTypes = (activeOnly = false) =>
    api.get(activeOnly ? '/api/approval-doc-types' : '/api/admin/approval-doc-types');

export const saveApprovalDocType = (data) => {
    swrCache.invalidateByPrefix('/api/approval-doc-types');
    swrCache.invalidateByPrefix('/api/admin/approval-doc-types');
    return data.id ? api.put(`/api/admin/approval-doc-types/${data.id}`, data) : api.post('/api/admin/approval-doc-types', data);
};

export const fetchApprovalTemplate = (docTypeCode) =>
    api.get(`/api/approval-templates/${docTypeCode}`);

export const fetchDivisionHead = () =>
    api.get('/api/approvals/division-head');

export const fetchAdminApprovalTemplateByDocTypeId = (docTypeId) =>
    api.get(`/api/admin/approval-templates/${docTypeId}`);

export const fetchApprovalTemplateHistory = (docTypeId) =>
    api.get(`/api/admin/approval-templates/${docTypeId}/history`);

export const saveApprovalTemplate = (data) =>
    api.post('/api/admin/approval-templates', data);

export const fetchNotificationRules = () =>
    api.get('/api/admin/notification-rules');

export const updateNotificationRule = (id, isActive) =>
    api.put(`/api/admin/notification-rules/${id}`, { isActive });

// 3. 결재 상신 및 문서 처리 API
export const submitApproval = (data) =>
    api.post('/api/approvals', data);

export const fetchApprovalInbox = (tab = 'PENDING', page = 0, size = 20, extraParams = {}) => {
    const params = { tab, page, size };
    if (extraParams?.startDate) params.startDate = extraParams.startDate;
    if (extraParams?.endDate) params.endDate = extraParams.endDate;
    return api.get('/api/approvals', { params });
};

export const fetchApprovalDocumentDetail = (id) =>
    api.get(`/api/approvals/${id}`);

export const approveApprovalDocument = (id, comment) =>
    api.post(`/api/approvals/${id}/approve`, { comment });

export const rejectApprovalDocument = (id, comment) =>
    api.post(`/api/approvals/${id}/reject`, { comment });

export const recallApprovalDocument = (id) =>
    api.post(`/api/approvals/${id}/recall`);

export const resubmitApprovalDocument = (id, data) =>
    api.post(`/api/approvals/${id}/resubmit`, data);

export const addAdhocApprover = (id, userId, stepType = 'APPROVAL') =>
    api.post(`/api/approvals/${id}/adhoc-approver`, { userId, stepType });

export const fetchApprovalStatusBySource = (docTypeCode, sourceRecordId) =>
    api.get('/api/approvals/status-by-source', { params: { docTypeCode, sourceRecordId }, skipToast: true });

export const markApprovalDocumentAsRead = (id) =>
    api.post(`/api/approvals/${id}/read`, null, { skipToast: true });

export const markApprovalDocumentsAsReadBatch = (documentIds) =>
    api.post('/api/approvals/read-batch', { documentIds }, { skipToast: true });

export const markAllApprovalDocumentsAsRead = (boxType) =>
    api.post('/api/approvals/read-all', null, { params: { boxType }, skipToast: true });

export const fetchApprovalUnreadCounts = () =>
    api.get('/api/approvals/unread-counts', { skipToast: true, skipBugReport: true });

// [동적 화면 빌더 API]
export const fetchDynamicScreens = (config = {}) =>
    api.get('/api/dynamic/screens', { skipToast: true, silentAuthCheck: true, ...config });

export const createDynamicScreen = (data) =>
    api.post('/api/dynamic/screens', data);

export const updateDynamicScreen = (id, data) =>
    api.put(`/api/dynamic/screens/${id}`, data);

export const fetchDynamicSearchCatalogs = () =>
    api.get('/api/dynamic/screens/catalogs');

export const fetchDynamicMasterDataSources = () =>
    api.get('/api/dynamic/screens/data-sources');

export const fetchDynamicMenusTree = (config = {}) =>
    api.get('/api/dynamic/menus/tree', { skipToast: true, silentAuthCheck: true, ...config });

export const createDynamicMenu = (data) =>
    api.post('/api/dynamic/menus', data);

export const updateDynamicMenu = (id, data) =>
    api.put(`/api/dynamic/menus/${id}`, data);

export const deleteDynamicMenu = (id) =>
    api.delete(`/api/dynamic/menus/${id}`);

export const fetchScreenMenuMappings = () =>
    api.get('/api/dynamic/menus/screens');

export const linkScreenToMenu = (screenId, data) =>
    api.put(`/api/dynamic/menus/screens/${screenId}/link`, data);

export const batchReorderDynamicMenus = (items) =>
    api.put('/api/dynamic/menus/batch-reorder', items);

// [의료기기 품목 마스터 API - Step 06 & ISO 13485]
export const fetchMedicalDevices = (params) =>
    api.get('/api/medical-devices', { params });

export const fetchMedicalDeviceById = (id) =>
    api.get(`/api/medical-devices/${id}`).then(res => res.data);

export const checkMedicalDeviceDuplicate = (itemCode) =>
    api.get(`/api/medical-devices/check-duplicate/${encodeURIComponent(itemCode)}`).then(res => res.data);

export const fetchMedicalDeviceMetrics = () =>
    api.get('/api/medical-devices/metrics').then(res => res.data);

export const createMedicalDevice = (data) =>
    api.post('/api/medical-devices', data).then(res => res.data);

export const updateMedicalDevice = (id, data) =>
    api.put(`/api/medical-devices/${id}`, data).then(res => res.data);

export const deleteMedicalDevice = (id) =>
    api.delete(`/api/medical-devices/${id}`).then(res => res.data);

// [통제문서 및 개정관리(DMS) API - Step 07 & ISO 13485 / ISO 22716]
export const fetchControlledDocuments = (params) =>
    api.get('/api/controlled-documents', { params });

export const fetchControlledDocumentById = (id) =>
    api.get(`/api/controlled-documents/${id}`).then(res => res.data);

export const fetchControlledDocumentRevisionHistory = (docNo) =>
    api.get(`/api/controlled-documents/history/${encodeURIComponent(docNo)}`).then(res => res.data);

export const fetchControlledDocumentMetrics = () =>
    api.get('/api/controlled-documents/metrics').then(res => res.data);

export const createControlledDocument = (data) =>
    api.post('/api/controlled-documents', data).then(res => res.data);

export const updateControlledDocument = (id, data) =>
    api.put(`/api/controlled-documents/${id}`, data).then(res => res.data);

export const createControlledDocumentRevision = (id, data) =>
    api.post(`/api/controlled-documents/${id}/revision`, data).then(res => res.data);

export const updateControlledDocumentStatus = (id, data) =>
    api.patch(`/api/controlled-documents/${id}/status`, data).then(res => res.data);

export const deleteControlledDocument = (id) =>
    api.delete(`/api/controlled-documents/${id}`);

// =============================================================================
// [교육훈련 및 자격관리(Training & Competence) API - Step 08 & ISO 13485 / ISO 22716]
// =============================================================================

// 1. 교육과정 마스터 (Training Courses)
export const fetchTrainingCourses = (params) =>
    api.get('/api/training/courses', { params });

export const fetchTrainingCourseById = (id) =>
    api.get(`/api/training/courses/${id}`).then(res => res.data);

export const createTrainingCourse = (data) =>
    api.post('/api/training/courses', data).then(res => res.data);

export const updateTrainingCourse = (id, data) =>
    api.put(`/api/training/courses/${id}`, data).then(res => res.data);

export const deleteTrainingCourse = (id) =>
    api.delete(`/api/training/courses/${id}`);

// 2. 교육이수 및 평가 기록 (Training Records)
export const fetchTrainingRecords = (params) =>
    api.get('/api/training/records', { params });

export const fetchTrainingRecordById = (id) =>
    api.get(`/api/training/records/${id}`).then(res => res.data);

export const createTrainingRecord = (data) =>
    api.post('/api/training/records', data).then(res => res.data);

export const updateTrainingRecord = (id, data) =>
    api.put(`/api/training/records/${id}`, data).then(res => res.data);

export const deleteTrainingRecord = (id) =>
    api.delete(`/api/training/records/${id}`);

// 3. 직무 자격 적격성 매트릭스 (User Qualifications)
export const fetchUserQualifications = (params) =>
    api.get('/api/training/qualifications', { params });

export const fetchUserQualificationById = (id) =>
    api.get(`/api/training/qualifications/${id}`).then(res => res.data);

export const createUserQualification = (data) =>
    api.post('/api/training/qualifications', data).then(res => res.data);

export const updateUserQualification = (id, data) =>
    api.put(`/api/training/qualifications/${id}`, data).then(res => res.data);

export const deleteUserQualification = (id) =>
    api.delete(`/api/training/qualifications/${id}`);

// 4. 대시보드 KPI 서머리 통계
export const fetchTrainingMetrics = () =>
    api.get('/api/training/metrics').then(res => res.data);

// =========================================================================
// [위험관리 (ISO 14971:2019) API - Step 09]
// =========================================================================

// 1. 위험성 평가 문서 (Risk Assessments)
export const fetchRiskAssessments = (params) =>
    api.get('/api/quality/risks', { params });

export const fetchRiskAssessmentById = (id) =>
    api.get(`/api/quality/risks/${id}`).then(res => res.data);

export const createRiskAssessment = (data) =>
    api.post('/api/quality/risks', data).then(res => res.data);

export const updateRiskAssessment = (id, data) =>
    api.put(`/api/quality/risks/${id}`, data).then(res => res.data);

export const deleteRiskAssessment = (id) =>
    api.delete(`/api/quality/risks/${id}`);

export const approveRiskAssessment = (id, approver) =>
    api.post(`/api/quality/risks/${id}/approve`, null, { params: { approver } }).then(res => res.data);

// 2. 위해요인 및 FMEA 위험 통제 조치 (Hazard Items)
export const fetchRiskHazardItems = (assessmentId) =>
    api.get(`/api/quality/risks/${assessmentId}/hazards`).then(res => res.data);

export const createRiskHazardItem = (assessmentId, data) =>
    api.post(`/api/quality/risks/${assessmentId}/hazards`, data).then(res => res.data);

export const updateRiskHazardItem = (assessmentId, hazardId, data) =>
    api.put(`/api/quality/risks/${assessmentId}/hazards/${hazardId}`, data).then(res => res.data);

export const deleteRiskHazardItem = (assessmentId, hazardId) =>
    api.delete(`/api/quality/risks/${assessmentId}/hazards/${hazardId}`);

// 3. 종합 KPI 지표 및 5x5 FMEA 매트릭스 집계
export const fetchRiskKpiMetrics = () =>
    api.get('/api/quality/risks/kpi').then(res => res.data);

// =========================================================================
// [설계개발 및 DHF (ISO 13485:2016 §7.3 / 21 CFR 820.30) API - Step 10]
// =========================================================================

// 1. 설계개발 프로젝트 마스터 (Design Projects)
export const fetchDesignProjects = (params) =>
    api.get('/api/quality/design-controls/projects', { params });

export const fetchDesignProjectById = (id) =>
    api.get(`/api/quality/design-controls/projects/${id}`).then(res => res.data);

export const createDesignProject = (data) =>
    api.post('/api/quality/design-controls/projects', data).then(res => res.data);

export const updateDesignProject = (id, data) =>
    api.put(`/api/quality/design-controls/projects/${id}`, data).then(res => res.data);

export const deleteDesignProject = (id) =>
    api.delete(`/api/quality/design-controls/projects/${id}`);

export const advanceDesignProjectPhase = (id, nextPhase) =>
    api.post(`/api/quality/design-controls/projects/${id}/phase`, null, { params: { nextPhase } }).then(res => res.data);

export const updateDesignProjectDhfStatus = (id, dhfStatus) =>
    api.post(`/api/quality/design-controls/projects/${id}/dhf-status`, null, { params: { dhfStatus } }).then(res => res.data);

// 2. 설계통제 항목 및 추적성 (Control Items)
export const fetchDesignControlItems = (projectId) =>
    api.get(`/api/quality/design-controls/projects/${projectId}/items`).then(res => res.data);

export const createDesignControlItem = (projectId, data) =>
    api.post(`/api/quality/design-controls/projects/${projectId}/items`, data).then(res => res.data);

export const updateDesignControlItem = (projectId, itemId, data) =>
    api.put(`/api/quality/design-controls/projects/${projectId}/items/${itemId}`, data).then(res => res.data);

export const deleteDesignControlItem = (projectId, itemId) =>
    api.delete(`/api/quality/design-controls/projects/${projectId}/items/${itemId}`);

// 3. 설계 심의 및 단계 게이트 (Reviews)
export const fetchDesignReviewRecords = (projectId) =>
    api.get(`/api/quality/design-controls/projects/${projectId}/reviews`).then(res => res.data);

export const createDesignReviewRecord = (projectId, data) =>
    api.post(`/api/quality/design-controls/projects/${projectId}/reviews`, data).then(res => res.data);

export const updateDesignReviewRecord = (projectId, recordId, data) =>
    api.put(`/api/quality/design-controls/projects/${projectId}/reviews/${recordId}`, data).then(res => res.data);

export const deleteDesignReviewRecord = (projectId, recordId) =>
    api.delete(`/api/quality/design-controls/projects/${projectId}/reviews/${recordId}`);

// 4. 요구사항 추적성 매트릭스 (RTM) & KPI
export const fetchDesignTraceabilityMatrix = (projectId) =>
    api.get(`/api/quality/design-controls/projects/${projectId}/traceability-matrix`).then(res => res.data);

export const fetchDesignKpiMetrics = () =>
    api.get('/api/quality/design-controls/kpi').then(res => res.data);

// =========================================================================
// 🔄 Step 11: 변경관리 (Change Control - ISO 13485 §7.3.9 / ISO 22716 §11)
// =========================================================================

// 1. 변경요청서 (Change Requests)
export const fetchChangeRequests = (params) =>
    api.get('/api/quality/change-controls/requests', { params });

export const fetchChangeRequestById = (id) =>
    api.get(`/api/quality/change-controls/requests/${id}`).then(res => res.data);

export const createChangeRequest = (data) =>
    api.post('/api/quality/change-controls/requests', data).then(res => res.data);

export const updateChangeRequest = (id, data) =>
    api.put(`/api/quality/change-controls/requests/${id}`, data).then(res => res.data);

export const deleteChangeRequest = (id) =>
    api.delete(`/api/quality/change-controls/requests/${id}`);

export const transitionChangeStatus = (id, nextStatus) =>
    api.post(`/api/quality/change-controls/requests/${id}/transition`, null, { params: { nextStatus } }).then(res => res.data);

// 2. CCB 심의 및 효과성 평가
export const reviewCcbChange = (id, data) =>
    api.post(`/api/quality/change-controls/requests/${id}/ccb-review`, data).then(res => res.data);

export const evaluateChangeEffectiveness = (id, data) =>
    api.post(`/api/quality/change-controls/requests/${id}/effectiveness`, data).then(res => res.data);

// 3. 실행 조치과제 (Change Action Items)
export const fetchChangeActionItems = (changeRequestId) =>
    api.get(`/api/quality/change-controls/requests/${changeRequestId}/action-items`).then(res => res.data);

export const createChangeActionItem = (changeRequestId, data) =>
    api.post(`/api/quality/change-controls/requests/${changeRequestId}/action-items`, data).then(res => res.data);

export const updateChangeActionItem = (changeRequestId, itemId, data) =>
    api.put(`/api/quality/change-controls/requests/${changeRequestId}/action-items/${itemId}`, data).then(res => res.data);

export const deleteChangeActionItem = (changeRequestId, itemId) =>
    api.delete(`/api/quality/change-controls/requests/${changeRequestId}/action-items/${itemId}`);

// 4. 6대 KPI 통계
export const fetchChangeControlKpi = () =>
    api.get('/api/quality/change-controls/kpi').then(res => res.data);

// =========================================================================
// [Step 12] 공급업체 및 위탁제조 관리 (Supplier & Contract Manufacturer Management)
// ISO 13485:2016 §4.1.5, §7.4 / ISO 22716:2007 §12 / 21 CFR 820.50
// =========================================================================

// 1. 공급업체 품질 적격성 마스터 (ASL)
export const fetchSupplierQualifications = (params = {}) =>
    api.get('/api/quality/suppliers/qualifications', { params }).then(res => res.data);

export const fetchSupplierQualificationById = (id) =>
    api.get(`/api/quality/suppliers/qualifications/${id}`).then(res => res.data);

export const createSupplierQualification = (data) =>
    api.post('/api/quality/suppliers/qualifications', data).then(res => res.data);

export const updateSupplierQualification = (id, data) =>
    api.put(`/api/quality/suppliers/qualifications/${id}`, data).then(res => res.data);

export const deleteSupplierQualification = (id) =>
    api.delete(`/api/quality/suppliers/qualifications/${id}`);

export const transitionSupplierStatus = (id, status, approvedBy = '') =>
    api.post(`/api/quality/suppliers/qualifications/${id}/status`, null, {
        params: { status, approvedBy }
    }).then(res => res.data);

// 2. 공급업체 정기 종합평가
export const fetchSupplierEvaluations = (params = {}) =>
    api.get('/api/quality/suppliers/evaluations', { params }).then(res => res.data);

export const fetchSupplierEvaluationsByQualification = (qualificationId) =>
    api.get(`/api/quality/suppliers/qualifications/${qualificationId}/evaluations`).then(res => res.data);

export const createSupplierEvaluation = (data) =>
    api.post('/api/quality/suppliers/evaluations', data).then(res => res.data);

export const updateSupplierEvaluation = (id, data) =>
    api.put(`/api/quality/suppliers/evaluations/${id}`, data).then(res => res.data);

export const deleteSupplierEvaluation = (id) =>
    api.delete(`/api/quality/suppliers/evaluations/${id}`);

// 3. 품질협약서 (Quality Assurance Agreement - QAA)
export const fetchQualityAgreements = (params = {}) =>
    api.get('/api/quality/suppliers/agreements', { params }).then(res => res.data);

export const fetchQualityAgreementById = (id) =>
    api.get(`/api/quality/suppliers/agreements/${id}`).then(res => res.data);

export const createQualityAgreement = (data) =>
    api.post('/api/quality/suppliers/agreements', data).then(res => res.data);

export const updateQualityAgreement = (id, data) =>
    api.put(`/api/quality/suppliers/agreements/${id}`, data).then(res => res.data);

export const deleteQualityAgreement = (id) =>
    api.delete(`/api/quality/suppliers/agreements/${id}`);

// 4. 공급업체 6대 핵심 KPI 통계
export const fetchSupplierKpi = () =>
    api.get('/api/quality/suppliers/kpi').then(res => res.data);

// =========================================================================
// [Step 13] 외부연계 및 양방향 추적성 관리 API (Traceability)
// ISO 13485:2016 §7.5.8 / ISO 22716:2007 §8.3 / DEC-02
// =========================================================================

export const fetchTraceabilityKpis = () =>
    api.get('/api/traceability/kpis').then(res => res.data);

export const fetchTraceabilityBatches = (params = {}) =>
    api.get('/api/traceability/batches', { params }).then(res => res.data);

export const fetchTraceabilityBatchById = (id) =>
    api.get(`/api/traceability/batches/${id}`).then(res => res.data);

export const fetchTraceabilityBatchByNumber = (batchNumber) =>
    api.get(`/api/traceability/batches/number/${encodeURIComponent(batchNumber)}`).then(res => res.data);

export const createTraceabilityBatch = (data) =>
    api.post('/api/traceability/batches', data).then(res => res.data);

export const updateTraceabilityBatch = (id, data) =>
    api.put(`/api/traceability/batches/${id}`, data).then(res => res.data);

export const deleteTraceabilityBatch = (id) =>
    api.delete(`/api/traceability/batches/${id}`);

export const fetchTraceabilityLinks = (batchNumber) =>
    api.get('/api/traceability/links', { params: { batchNumber } }).then(res => res.data);

export const createTraceabilityLink = (data) =>
    api.post('/api/traceability/links', data).then(res => res.data);

export const deleteTraceabilityLink = (id) =>
    api.delete(`/api/traceability/links/${id}`);

export const fetchBidirectionalTraceability = (batchNumber, direction = 'BOTH') =>
    api.get('/api/traceability/matrix', { params: { batchNumber, direction } }).then(res => res.data);

export const fetchExternalIntegrationLogs = (params = {}) =>
    api.get('/api/traceability/integrations', { params }).then(res => res.data);

export const createExternalIntegrationLog = (data) =>
    api.post('/api/traceability/integrations', data).then(res => res.data);

export const reconcileIntegrationLog = (id, data) =>
    api.post(`/api/traceability/integrations/${id}/reconcile`, data).then(res => res.data);

export const fetchBarcodeRecords = (params = {}) =>
    api.get('/api/traceability/barcodes', { params }).then(res => res.data);

export const issueBarcodeRecord = (data) =>
    api.post('/api/traceability/barcodes', data).then(res => res.data);

export const incrementBarcodePrint = (id) =>
    api.post(`/api/traceability/barcodes/${id}/print`).then(res => res.data);

// =========================================================================
// [14단계] 부적합품 관리 및 출하승인 (NCR & Release Controls) API
// ISO 13485:2016 §8.3 / ISO 22716:2007 §8.4 / 21 CFR 820.90
// =========================================================================

export const fetchNcrKpis = () =>
    api.get('/api/ncr/kpis').then(res => res.data);

export const fetchNcrs = (params = {}) =>
    api.get('/api/ncr', { params }).then(res => res.data);

export const fetchNcrById = (id) =>
    api.get(`/api/ncr/${id}`).then(res => res.data);

export const fetchNcrByNumber = (ncrNumber) =>
    api.get(`/api/ncr/by-number/${encodeURIComponent(ncrNumber)}`).then(res => res.data);

export const createNcr = (data) =>
    api.post('/api/ncr', data).then(res => res.data);

export const createNcrFromInbound = (inboundId) =>
    api.post(`/api/ncr/from-inbound/${inboundId}`).then(res => res.data);

export const updateNcr = (id, data) =>
    api.put(`/api/ncr/${id}`, data).then(res => res.data);

export const submitNcrInvestigation = (id, data) =>
    api.patch(`/api/ncr/${id}/investigation`, data).then(res => res.data);

export const decideNcrDisposition = (id, data) =>
    api.post(`/api/ncr/${id}/disposition`, data).then(res => res.data);

export const updateNcrQuarantine = (id, data) =>
    api.patch(`/api/ncr/${id}/quarantine`, data).then(res => res.data);

export const closeNcr = (id, data) =>
    api.post(`/api/ncr/${id}/close`, data).then(res => res.data);

export const checkReleaseEligibility = (params = {}) =>
    api.get('/api/ncr/check-release-eligibility', { params }).then(res => res.data);

export const addNcrActionItem = (id, data) =>
    api.post(`/api/ncr/${id}/actions`, data).then(res => res.data);

export const completeNcrActionItem = (actionId) =>
    api.patch(`/api/ncr/actions/${actionId}/complete`).then(res => res.data);

export const verifyNcrActionItem = (actionId, result, notes = '') =>
    api.patch(`/api/ncr/actions/${actionId}/verify`, null, { params: { result, notes } }).then(res => res.data);

export const cancelNcrActionItem = (actionId, reason) =>
    api.post(`/api/ncr/actions/${actionId}/cancel`, { reason }).then(res => res.data);

export const ncrCancellationApi = {
    history: (id) => api.get(`/api/ncr/${id}/cancellation-requests`).then(res => res.data),
    request: (id, reason) => api.post(`/api/ncr/${id}/cancellation-requests`, { reason }).then(res => res.data),
    approve: (id, requestId, comment) => api.post(`/api/ncr/${id}/cancellation-requests/${requestId}/approve`, { comment }).then(res => res.data),
    reject: (id, requestId, comment) => api.post(`/api/ncr/${id}/cancellation-requests/${requestId}/reject`, { comment }).then(res => res.data)
};

// =========================================================================
// [고객 불만 및 시판 후 이상사례 평가 (ISO 13485:2016 §8.2.2 / ISO 22716:2007 §10) API - Step 15]
// Defect Resolution: D-9 해소 (LOT 미상 접수 허용 및 안전성 평가 연계)
// =========================================================================

export const fetchComplaintSafetyKpis = () =>
    api.get('/api/complaints/safety/kpis').then(res => res.data);

export const fetchComplaintSafetyEvaluations = (params = {}) =>
    api.get('/api/complaints/safety', { params }).then(res => res.data);

export const fetchComplaintSafetyEvaluationById = (id) =>
    api.get(`/api/complaints/safety/${id}`).then(res => res.data);

export const createComplaintSafetyEvaluation = (data) =>
    api.post('/api/complaints/safety', data).then(res => res.data);

export const createComplaintSafetyFromClaim = (claimId) =>
    api.post(`/api/complaints/safety/from-claim/${claimId}`).then(res => res.data);

export const evaluateComplaintCausality = (id, data) =>
    api.put(`/api/complaints/safety/${id}/causality`, data).then(res => res.data);

export const submitComplaintRegulatoryReport = (id, data) =>
    api.put(`/api/complaints/safety/${id}/regulatory-report`, data).then(res => res.data);

export const recordComplaintInvestigation = (id, data) =>
    api.put(`/api/complaints/safety/${id}/investigation`, data).then(res => res.data);

export const closeComplaintSafetyEvaluation = (id, data) =>
    api.put(`/api/complaints/safety/${id}/close`, data).then(res => res.data);

export const addComplaintActionItem = (id, data) =>
    api.post(`/api/complaints/safety/${id}/actions`, data).then(res => res.data);

export const updateComplaintActionItem = (itemId, data) =>
    api.put(`/api/complaints/safety/actions/${itemId}`, data).then(res => res.data);

export const verifyComplaintActionItem = (itemId, verifiedBy, result) =>
    api.put(`/api/complaints/safety/actions/${itemId}/verify`, null, { params: { verifiedBy, result } }).then(res => res.data);

export const deleteComplaintActionItem = (itemId) =>
    api.delete(`/api/complaints/safety/actions/${itemId}`);

// =========================================================================
// 16. 시정 및 예방조치 (CAPA - Corrective & Preventive Action) API
// =========================================================================

export const fetchCapaKpis = () =>
    api.get('/api/capa/kpis').then(res => res.data);

export const fetchCapas = (params = {}) =>
    api.get('/api/capa', { params }).then(res => res.data);

export const fetchCapaById = (id) =>
    api.get(`/api/capa/${id}`).then(res => res.data);

export const createCapa = (data) =>
    api.post('/api/capa', data).then(res => res.data);

export const recordCapaRootCause = (id, data) =>
    api.put(`/api/capa/${id}/root-cause`, data).then(res => res.data);

export const addCapaActionItem = (id, data) =>
    api.post(`/api/capa/${id}/actions`, data).then(res => res.data);

export const updateCapaActionItem = (itemId, data) =>
    api.put(`/api/capa/actions/${itemId}`, data).then(res => res.data);

export const verifyCapaActionItem = (itemId, verifiedBy, notes) =>
    api.put(`/api/capa/actions/${itemId}/verify`, null, { params: { verifiedBy, notes } }).then(res => res.data);

export const cancelCapaActionItem = (itemId, reason) =>
    api.post(`/api/capa/actions/${itemId}/cancel`, { reason }).then(res => res.data);

export const evaluateCapaEffectiveness = (id, data) =>
    api.put(`/api/capa/${id}/effectiveness`, data).then(res => res.data);

export const closeCapa = (id, data) =>
    api.put(`/api/capa/${id}/close`, data).then(res => res.data);

export const capaCancellationApi = {
    history: (id) => api.get(`/api/capa/${id}/cancellation-requests`).then(res => res.data),
    request: (id, reason) => api.post(`/api/capa/${id}/cancellation-requests`, { reason }).then(res => res.data),
    approve: (id, requestId, comment) => api.post(`/api/capa/${id}/cancellation-requests/${requestId}/approve`, { comment }).then(res => res.data),
    reject: (id, requestId, comment) => api.post(`/api/capa/${id}/cancellation-requests/${requestId}/reject`, { comment }).then(res => res.data)
};

// =========================================================================
// 17. 규제보고 (Vigilance & MDR) 및 제품 회수 (Product Recall) API
// =========================================================================

export const fetchVigilanceRecallKpis = () =>
    api.get('/api/vigilance-recall/kpi').then(res => res.data);

export const fetchVigilanceReports = (params = {}) =>
    api.get('/api/vigilance', { params }).then(res => res.data);

export const fetchVigilanceReportById = (id) =>
    api.get(`/api/vigilance/${id}`).then(res => res.data);

export const createVigilanceReport = (data) =>
    api.post('/api/vigilance', data).then(res => res.data);

export const updateVigilanceReport = (id, data) =>
    api.put(`/api/vigilance/${id}`, data).then(res => res.data);

export const submitVigilanceReport = (id, authoritySubmissionNumber, submissionDate) =>
    api.post(`/api/vigilance/${id}/submit`, { authoritySubmissionNumber, submissionDate }).then(res => res.data);

export const transitionVigilanceStatus = (id, status) =>
    api.post(`/api/vigilance/${id}/status`, { status }).then(res => res.data);

export const deleteVigilanceReport = (id) =>
    api.delete(`/api/vigilance/${id}`);

export const fetchProductRecalls = (params = {}) =>
    api.get('/api/recalls', { params }).then(res => res.data);

export const fetchProductRecallById = (id) =>
    api.get(`/api/recalls/${id}`).then(res => res.data);

export const createProductRecall = (data) =>
    api.post('/api/recalls', data).then(res => res.data);

export const updateProductRecall = (id, data) =>
    api.put(`/api/recalls/${id}`, data).then(res => res.data);

export const updateRecallReconciliation = (id, data) =>
    api.put(`/api/recalls/${id}/reconciliation`, data).then(res => res.data);

export const transitionProductRecallStatus = (id, status, closureSummary) =>
    api.post(`/api/recalls/${id}/status`, { status, closureSummary }).then(res => res.data);

export const deleteProductRecall = (id) =>
    api.delete(`/api/recalls/${id}`);

// =========================================================================
// 18. 시설·설비, 교정 및 유지보수, 환경모니터링 API (ISO 13485 §6.3, §6.4, §7.6 / 21 CFR 820.70, 820.72)
// =========================================================================

export const fetchFacilityKpi = () =>
    api.get('/api/facilities/kpi').then(res => res.data);

export const fetchEquipments = () =>
    api.get('/api/facilities/equipments').then(res => res.data);

export const fetchEquipmentById = (id) =>
    api.get(`/api/facilities/equipments/${id}`).then(res => res.data);

export const createEquipment = (data) =>
    api.post('/api/facilities/equipments', data).then(res => res.data);

export const updateEquipment = (id, data) =>
    api.put(`/api/facilities/equipments/${id}`, data).then(res => res.data);

export const deleteEquipment = (id) =>
    api.delete(`/api/facilities/equipments/${id}`).then(res => res.data);

export const fetchCalibrationRecords = () =>
    api.get('/api/facilities/calibrations').then(res => res.data);

export const fetchCalibrationRecordById = (id) =>
    api.get(`/api/facilities/calibrations/${id}`).then(res => res.data);

export const fetchCalibrationRecordsByEquipment = (equipmentId) =>
    api.get(`/api/facilities/equipments/${equipmentId}/calibrations`).then(res => res.data);

export const createCalibrationRecord = (data) =>
    api.post('/api/facilities/calibrations', data).then(res => res.data);

export const updateCalibrationRecord = (id, data) =>
    api.put(`/api/facilities/calibrations/${id}`, data).then(res => res.data);

export const deleteCalibrationRecord = (id) =>
    api.delete(`/api/facilities/calibrations/${id}`).then(res => res.data);

export const fetchMaintenanceRecords = () =>
    api.get('/api/facilities/maintenances').then(res => res.data);

export const fetchMaintenanceRecordById = (id) =>
    api.get(`/api/facilities/maintenances/${id}`).then(res => res.data);

export const fetchMaintenanceRecordsByEquipment = (equipmentId) =>
    api.get(`/api/facilities/equipments/${equipmentId}/maintenances`).then(res => res.data);

export const createMaintenanceRecord = (data) =>
    api.post('/api/facilities/maintenances', data).then(res => res.data);

export const updateMaintenanceRecord = (id, data) =>
    api.put(`/api/facilities/maintenances/${id}`, data).then(res => res.data);

export const deleteMaintenanceRecord = (id) =>
    api.delete(`/api/facilities/maintenances/${id}`).then(res => res.data);

export const fetchEnvironmentalMonitorings = (area) =>
    api.get('/api/facilities/environments', { params: area ? { area } : {} }).then(res => res.data);

export const fetchEnvironmentalMonitoringById = (id) =>
    api.get(`/api/facilities/environments/${id}`).then(res => res.data);

export const createEnvironmentalMonitoring = (data) =>
    api.post('/api/facilities/environments', data).then(res => res.data);

export const updateEnvironmentalMonitoring = (id, data) =>
    api.put(`/api/facilities/environments/${id}`, data).then(res => res.data);

export const deleteEnvironmentalMonitoring = (id) =>
    api.delete(`/api/facilities/environments/${id}`).then(res => res.data);

// =========================================================================
// [19단계] 내부심사·자체점검·경영검토 (Internal Audit & Management Review)
// 규제 표준: ISO 13485:2016 §8.2.4/§5.6, ISO 22716:2007 §13, ISO 19011:2018
// =========================================================================

// KPI
export const fetchInternalAuditKpi = () =>
    api.get('/api/internal-audits/kpi').then(res => res.data);

// 1. 내부심사 계획 및 관리
export const fetchInternalAudits = (params = {}) =>
    api.get('/api/internal-audits', { params }).then(res => res.data);

export const fetchInternalAuditById = (id) =>
    api.get(`/api/internal-audits/${id}`).then(res => res.data);

export const createInternalAudit = (data) =>
    api.post('/api/internal-audits', data).then(res => res.data);

export const updateInternalAudit = (id, data) =>
    api.put(`/api/internal-audits/${id}`, data).then(res => res.data);

export const deleteInternalAudit = (id) =>
    api.delete(`/api/internal-audits/${id}`).then(res => res.data);

// 2. 심사 체크리스트
export const fetchAuditChecklists = (auditId) =>
    api.get(`/api/internal-audits/${auditId}/checklists`).then(res => res.data);

export const createAuditChecklist = (data) =>
    api.post('/api/internal-audits/checklists', data).then(res => res.data);

export const updateAuditChecklist = (id, data) =>
    api.put(`/api/internal-audits/checklists/${id}`, data).then(res => res.data);

export const deleteAuditChecklist = (id) =>
    api.delete(`/api/internal-audits/checklists/${id}`).then(res => res.data);

// 3. 심사 지적사항 (Findings)
export const fetchAllAuditFindings = () =>
    api.get('/api/internal-audits/findings').then(res => res.data);

export const fetchAuditFindings = (auditId) =>
    api.get(`/api/internal-audits/${auditId}/findings`).then(res => res.data);

export const createAuditFinding = (data) =>
    api.post('/api/internal-audits/findings', data).then(res => res.data);

export const updateAuditFinding = (id, data) =>
    api.put(`/api/internal-audits/findings/${id}`, data).then(res => res.data);

export const deleteAuditFinding = (id) =>
    api.delete(`/api/internal-audits/findings/${id}`).then(res => res.data);

// 4. 경영검토 (Management Review)
export const fetchAllManagementReviews = (params = {}) =>
    api.get('/api/internal-audits/management-reviews', { params }).then(res => res.data);

export const fetchManagementReviewById = (id) =>
    api.get(`/api/internal-audits/management-reviews/${id}`).then(res => res.data);

export const createManagementReview = (data) =>
    api.post('/api/internal-audits/management-reviews', data).then(res => res.data);

export const updateManagementReview = (id, data) =>
    api.put(`/api/internal-audits/management-reviews/${id}`, data).then(res => res.data);

export const deleteManagementReview = (id) =>
    api.delete(`/api/internal-audits/management-reviews/${id}`).then(res => res.data);

// =========================================================================
// [Step 20] 공식 원본 및 전자서명 정책 (Official Records & 21 CFR Part 11 Electronic Signatures)
// =========================================================================

// 0. KPI 요약
export const fetchOfficialRecordsKpi = () =>
    api.get('/api/official-records/kpi').then(res => res.data);

// 1. 전자서명 & 감사대장 (Electronic Signatures)
export const fetchElectronicSignatures = () =>
    api.get('/api/official-records/signatures').then(res => res.data);

export const fetchSignatureById = (id) =>
    api.get(`/api/official-records/signatures/${id}`).then(res => res.data);

export const fetchSignaturesByTarget = (documentType, targetId) =>
    api.get(`/api/official-records/signatures/by-target?documentType=${documentType}&targetId=${targetId}`).then(res => res.data);

export const fetchSignableDocumentTypes = () =>
    api.get('/api/official-records/signable-types').then(res => res.data);

export const createElectronicSignature = (data) =>
    api.post('/api/official-records/signatures', data).then(res => res.data);

export const revokeElectronicSignature = (id, reason) =>
    api.post(`/api/official-records/signatures/${id}/revoke`, { reason }).then(res => res.data);

// 2. 21 CFR Part 11 자가평가 매트릭스
export const fetchPart11Assessments = () =>
    api.get('/api/official-records/part11-assessments').then(res => res.data);

export const createPart11Assessment = (data) =>
    api.post('/api/official-records/part11-assessments', data).then(res => res.data);

export const updatePart11Assessment = (id, data) =>
    api.put(`/api/official-records/part11-assessments/${id}`, data).then(res => res.data);

export const deletePart11Assessment = (id) =>
    api.delete(`/api/official-records/part11-assessments/${id}`).then(res => res.data);

// 3. 공식 원본 및 보존 정책 (DEC-01)
export const fetchOfficialRecordPolicies = () =>
    api.get('/api/official-records/policies').then(res => res.data);

export const createOfficialRecordPolicy = (data) =>
    api.post('/api/official-records/policies', data).then(res => res.data);

export const updateOfficialRecordPolicy = (id, data) =>
    api.put(`/api/official-records/policies/${id}`, data).then(res => res.data);

export const approveOfficialRecordPolicy = (id, version) =>
    api.post(`/api/official-records/policies/${id}/approve`, null, { params: { version } }).then(res => res.data);

export const deleteOfficialRecordPolicy = (id) =>
    api.delete(`/api/official-records/policies/${id}`).then(res => res.data);

// ============================================================================
// 21단계: CSV 밸리데이션 및 운영 승인 (GAMP 5, 21 CFR Part 11, ISO 13485 §4.1.6)
// ============================================================================

// 0. KPI 지표
export const fetchCsvKpi = () =>
    api.get('/api/csv-validation/kpi').then(res => res.data);

// 1. CSV 프로젝트
export const fetchCsvProjects = () =>
    api.get('/api/csv-validation/projects').then(res => res.data);

export const fetchCsvProject = (id) =>
    api.get(`/api/csv-validation/projects/${id}`).then(res => res.data);

export const createCsvProject = (data) =>
    api.post('/api/csv-validation/projects', data).then(res => res.data);

export const updateCsvProject = (id, data) =>
    api.put(`/api/csv-validation/projects/${id}`, data).then(res => res.data);

export const deleteCsvProject = (id) =>
    api.delete(`/api/csv-validation/projects/${id}`).then(res => res.data);

// 2. IQ / OQ / PQ 테스트 프로토콜
export const fetchCsvProtocols = (projectId) =>
    api.get(`/api/csv-validation/projects/${projectId}/protocols`).then(res => res.data);

export const createCsvProtocol = (data) =>
    api.post('/api/csv-validation/protocols', data).then(res => res.data);

export const updateCsvProtocol = (id, data) =>
    api.put(`/api/csv-validation/protocols/${id}`, data).then(res => res.data);

export const deleteCsvProtocol = (id) =>
    api.delete(`/api/csv-validation/protocols/${id}`).then(res => res.data);

// 3. 결함 및 잔여 리스크 관리
export const fetchCsvDefects = (projectId) =>
    api.get(`/api/csv-validation/projects/${projectId}/defects`).then(res => res.data);

export const createCsvDefect = (data) =>
    api.post('/api/csv-validation/defects', data).then(res => res.data);

export const updateCsvDefect = (id, data) =>
    api.put(`/api/csv-validation/defects/${id}`, data).then(res => res.data);

export const deleteCsvDefect = (id) =>
    api.delete(`/api/csv-validation/defects/${id}`).then(res => res.data);

// 4. Go-Live 최종 운영 승인 헌장
export const fetchCsvGoLive = (projectId) =>
    api.get(`/api/csv-validation/projects/${projectId}/go-live`).then(res => res.data);

export const createOrUpdateCsvGoLive = (data) =>
    api.post('/api/csv-validation/go-live', data).then(res => res.data);

















// [Batch 2/3] 마스터 공통 스펙 통합 관리 API
export const getMasterCommonSpecs = () =>
    api.get('/api/products/master-common-specs');

export const syncMasterCommonSpecs = (payload) =>
    api.post('/api/products/master-common-specs/sync', payload);

// [Batch 3/3] 국가별 포장공간비율 법규 기준 동적 관리 API
export const getSpaceRatioRules = () =>
    api.get('/api/space-ratio/rules');

export const updateSpaceRatioRule = (id, payload) =>
    api.put(`/api/space-ratio/rules/${id}`, payload);
