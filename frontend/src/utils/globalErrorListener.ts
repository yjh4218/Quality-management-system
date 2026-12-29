/**
 * @fileoverview QMS 전역 JavaScript 런타임 오류 및 미처리 Promise 거부 자동 수집 리스너
 * @description React 생명주기 외부/이전에서 발생하는 전역 예외(`error`, `unhandledrejection`)를 포착하고,
 * 사용자 클릭/내비게이션 브레드크럼(최대 10건)과 함께 `/api/bug-reports`로 자동 전송합니다.
 * 브라우저 확장 프로그램 노이즈를 필터링하고 15초 쿨다운으로 중복 전송을 방지하며,
 * 전송 실패 시 `localStorage`(`qms_pending_bug_reports`) 오프라인 큐에 최대 50건까지 보관합니다.
 * @api submitBugReport, getFormattedReporterInfo
 */

import { submitBugReport, getFormattedReporterInfo } from '../api';
import { toast } from 'react-toastify';

declare global {
    interface Window {
        __QMS_ACTIVE_PAGE__?: string;
        __QMS_ERROR_LISTENER_INITIALIZED__?: boolean;
    }
}

const reportedErrors = new Set();
const ERROR_COOLDOWN_MS = 15000;
const breadcrumbs = [];
const MAX_BREADCRUMBS = 10;

const detectEnvironment = (): "PROD" | "LOCAL" => {
    if (typeof window === 'undefined') return 'PROD';
    const host = window.location.hostname || '';
    return (host === 'localhost' || host === '127.0.0.1' || host.startsWith('192.168.')) ? 'LOCAL' : 'PROD';
};

/**
 * 사용자 인터랙션(클릭, 페이지 이동 등)을 디버깅용 브레드크럼 버퍼(최대 `MAX_BREADCRUMBS`개)에 기록합니다.
 *
 * @param {string} action - 기록할 사용자 행동 설명
 * @param {string} [category='UI'] - 행동 분류 태그 (`'UI'`, `'CLICK'`, `'NAV'` 등)
 * @returns {void}
 */
export const addBreadcrumb = (action: string, category: string = 'UI'): void => {
    try {
        const time = new Date().toTimeString().split(' ')[0];
        breadcrumbs.push(`[${time}] [${category}] ${action}`);
        if (breadcrumbs.length > MAX_BREADCRUMBS) {
            breadcrumbs.shift();
        }
    } catch (e) {
        // ignore
    }
};

const isExtensionOrNoise = (errorMsg: string = '', stackTrace: string = ''): boolean => {
    const text = `${errorMsg} ${stackTrace}`.toLowerCase();
    return (
        text.includes('chrome-extension://') ||
        text.includes('moz-extension://') ||
        text.includes('safari-extension://') ||
        text.includes('a listener indicated an asynchronous response') ||
        text.includes('message channel closed') ||
        text.includes('resizeobserver loop completed') ||
        text.includes('resizeobserver loop limit exceeded')
    );
};

/**
 * 전역 오류 정보를 가공하여 서버 버그 리포트 API로 자동 전송하고 사용자에게 알림 토스트를 표시합니다.
 *
 * @description 동일 오류(`errorMsg:url:category`)는 `ERROR_COOLDOWN_MS`(15초) 동안 중복 전송하지 않으며,
 * 네트워크 실패 시 `localStorage` 오프라인 큐에 저장합니다.
 * @param {string} errorMsg - 오류 메시지
 * @param {string} [stackTrace] - 스택 트레이스 문자열
 * @param {string} [source='Global JS Error'] - 오류 발생 원천 (`'Uncaught Exception'`, `'Unhandled Rejection'` 등)
 * @param {string} [category='RUNTIME'] - 오류 분류 (`'RUNTIME'`, `'NETWORK'`, `'PROMISE'`)
 * @returns {Promise<void>}
 */
export const reportGlobalError = async (errorMsg: string, stackTrace?: string, source: string = 'Global JS Error', category: string = 'RUNTIME'): Promise<void> => {
    if (!errorMsg || isExtensionOrNoise(errorMsg, stackTrace)) {
        return;
    }

    const currentUrl = typeof window !== 'undefined' ? window.location.href : '';
    const dedupeKey = `${errorMsg}:${currentUrl}:${category}`;
    if (reportedErrors.has(dedupeKey)) {
        return;
    }
    reportedErrors.add(dedupeKey);
    setTimeout(() => reportedErrors.delete(dedupeKey), ERROR_COOLDOWN_MS);

    const reporterInfo = getFormattedReporterInfo();
    const isNetwork = errorMsg.includes('Load failed') || errorMsg.includes('Failed to fetch') || errorMsg.includes('Network Error');
    const breadcrumbText = breadcrumbs.length > 0 ? `\n\n[최근 사용자 인터랙션 (Breadcrumbs)]\n${breadcrumbs.join('\n')}` : '';

    const payload = {
        reportType: 'BUG',
        environment: detectEnvironment(),
        screenName: window.__QMS_ACTIVE_PAGE__ || (typeof window !== 'undefined' ? window.location.pathname : '전역 감지'),
        url: currentUrl,
        severity: isNetwork ? 'HIGH' : 'CRITICAL',
        errorCategory: category,
        description: `[자동 감지] ${source}: ${errorMsg}`,
        steps: `시스템 전역에서 비정상적인 예외가 감지되어 버그 리포트가 자동 접수되었습니다.\n\n[오류 구분]: ${category}\n[발생 원천]: ${source}\n[에러 메시지]\n${errorMsg}\n\n[Stack Trace]\n${stackTrace || 'N/A'}${breadcrumbText}`,
        reporterName: reporterInfo.name,
        reporterUsername: reporterInfo.username
    };

    try {
        await submitBugReport(payload);
        // 오류 자동 접수 사용자 가시적 피드백 제공 (중복 방지 toastId 설정)
        toast.error(
            `🚨 시스템 오류가 감지되어 관리자에게 버그 리포트가 자동 접수되었습니다.`,
            { autoClose: 5000, toastId: dedupeKey }
        );
    } catch (err) {
        console.warn('[QMS-ErrorListener] Failed to automatically dispatch bug report, storing in offline queue:', err);
        try {
            const queue = JSON.parse(localStorage.getItem('qms_pending_bug_reports') || '[]');
            queue.push({ ...payload, queuedAt: new Date().toISOString() });
            localStorage.setItem('qms_pending_bug_reports', JSON.stringify(queue.slice(-50)));
        } catch (lsErr) {
            // ignore
        }
    }
};

/**
 * 전역 `error`, `unhandledrejection` 리스너 및 클릭·`popstate` 브레드크럼 추적을 1회 초기화합니다.
 *
 * @returns {void}
 */
export const initGlobalErrorListener = (): void => {
    if (typeof window === 'undefined' || window.__QMS_ERROR_LISTENER_INITIALIZED__) {
        return;
    }
    window.__QMS_ERROR_LISTENER_INITIALIZED__ = true;

    // 1. Uncaught Exception 리스너
    window.addEventListener('error', (event) => {
        const errorMsg = event.message || (event.error && event.error.message) || 'Unknown global script error';
        const stackTrace = event.error?.stack || `${event.filename}:${event.lineno}:${event.colno}`;
        const isNetwork = errorMsg.includes('Load failed') || errorMsg.includes('Failed to fetch') || errorMsg.includes('Network Error');
        reportGlobalError(errorMsg, stackTrace, 'Uncaught Exception', isNetwork ? 'NETWORK' : 'RUNTIME');
    });

    // 2. Unhandled Promise Rejection 리스너
    window.addEventListener('unhandledrejection', (event) => {
        const reason = event.reason;
        const errorMsg = reason instanceof Error ? reason.message : (typeof reason === 'string' ? reason : JSON.stringify(reason || ''));
        const stackTrace = reason instanceof Error ? reason.stack : 'N/A';
        const isNetwork = errorMsg.includes('Load failed') || errorMsg.includes('Failed to fetch') || errorMsg.includes('Network Error');
        reportGlobalError(errorMsg, stackTrace, 'Unhandled Rejection', isNetwork ? 'NETWORK' : 'PROMISE');
    });

    // 3. 사용자 클릭 및 내비게이션 브레드크럼 자동 기록
    document.addEventListener('click', (e) => {
        try {
            const target = e.target;
            if (!target) return;
            const btn = (target as Element).closest<HTMLElement & { title: string }>('button, a, [role="button"], input[type="submit"]');
            if (btn) {
                const label = (btn.innerText || btn.getAttribute('aria-label') || btn.title || btn.tagName).trim().slice(0, 40);
                if (label) addBreadcrumb(`Click: "${label}"`, 'CLICK');
            }
        } catch (ignored) {}
    }, { capture: true, passive: true });

    window.addEventListener('popstate', () => {
        addBreadcrumb(`Navigate: ${window.location.pathname}`, 'NAV');
    });

    console.info('🛡️ [QMS] Global error listener successfully initialized with breadcrumbs.');
};

// Auto initialize on module import
initGlobalErrorListener();
