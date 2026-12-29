import { swrCache } from '../utils/swrCache';
import { toast } from 'react-toastify';
import axios from 'axios';
import { setNameFetcher, rememberUploadedName } from '../utils/fileNames';
import { isRecipientWarning, confirmRecipients, RECIPIENT_HEADER } from '../utils/recipientConfirm';

import type { AxiosRequestConfig } from 'axios';

/**
 * @fileoverview QMS 전역 Axios HTTP 클라이언트 및 도메인 API 모듈
 * @description 동일 출처 프록시(`getBaseURL`) 우선 정책, CSRF(`X-XSRF-TOKEN`) 자동 주입,
 * CUD 성공 시 도메인별 SWR 캐시 자동 무효화(`swrCache.invalidateByPrefix`), 전역 로딩/프로그레스 바 제어 및 도메인 API 함수군을 제공합니다.
 * @api 프록시 경로 `/api/*`, `/uploads/*` (로컬 개발 시 `http://localhost:8080` 또는 `VITE_API_BASE_URL`)
 * @related ../lib/cfProxy.js, ./App.jsx, ./utils/swrCache.js
 */

export { swrCache };

/**
 * CUD(생성/수정/삭제) 요청 성공 시 SWR 캐시를 무효화할 도메인 prefix를 URL에서 추출합니다.
 *
 * @param {string} url 요청 URL 또는 절대 경로
 * @returns {string} 무효화 대상 도메인 prefix (예: `/api/products`, `/api/claims`)
 */
export const extractDomainPrefix = (url?: string | null) => {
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
export const getFileUrl = (path?: string | null) => {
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
const setGlobalLoading = (isLoading: boolean) => {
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
const shouldSkipGlobalProgress = (config?: AxiosRequestConfig | null) => {
    if (!config) return true;
    if (config.silent === true || config.skipLoading === true || config.silentAuthCheck === true) {
        return true;
    }
    const url = String(config.url || '').toLowerCase();
    return SILENT_PROGRESS_PATTERNS.some((pattern) => url.includes(pattern));
};
const setGlobalProgress = (isLoading: boolean) => {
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

const getCookie = (name: string) => {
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

            const sanitizePayloadData = (data: unknown) => {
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

                        const safeStringify = (obj: unknown) => {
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

const getTtlForUrl = (url?: string) => {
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
export default api;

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

// 다른 api 모듈이 쓰는 내부 항목 (api.jsx 는 다시 내보내지 않는다)
export { api, bugReportAxios };
