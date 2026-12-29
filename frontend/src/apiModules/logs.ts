import api, { bugReportAxios, getFormattedReporterInfo } from './core';
import type { QueryParams } from '../types/query';

// Global Admin & Profile APIs
export const getAdminLogs = (params: QueryParams = {}) => {
    const queryParams = new URLSearchParams();
    if (params.entityType) queryParams.append('entityType', params.entityType);
    if (params.entityId) queryParams.append('entityId', params.entityId);
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.page !== undefined) queryParams.append('page', params.page);
    if (params.size !== undefined) queryParams.append('size', params.size);
    return api.get(`/api/admin/logs?${queryParams.toString()}`);
};
export const rollbackAuditLog = (logId: number | string) => api.post(`/api/admin/logs/${logId}/restore`);
export const updateProfile = (profileData) => api.put('/api/auth/profile', profileData);

// Page View Logging (비인증 경량 로깅: withCredentials: false로 Preflight CORS 원천 방지)
export const logPageView = (data) => bugReportAxios.post('/api/logs/access/page-move', data).catch(() => { });

// User Access Logs
export const getAccessLogs = (params: QueryParams = {}) => {
    const query: QueryParams = {};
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
export const submitBugReport = (report: QueryParams = {}) => {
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
export const getBugReports = (reportType = '', params: QueryParams = {}) => {
    const query = new URLSearchParams();
    if (reportType && reportType !== 'ALL') query.append('reportType', reportType);
    if (params?.startDate) query.append('startDate', params.startDate);
    if (params?.endDate) query.append('endDate', params.endDate);
    if (params?.all) query.append('all', 'true');
    const qs = query.toString();
    return api.get(`/api/bug-reports${qs ? `?${qs}` : ''}`).then(res => res.data);
};
export const deleteBugReport = (id: number | string) => api.delete(`/api/bug-reports/${id}`).then(res => res.data);
export const getOpenBugReportCount = () => api.get('/api/bug-reports/open-count', { skipLoading: true, skipToast: true }).then(res => res.data?.openCount ?? 0).catch(() => 0);
export const updateBugReportStatus = (id: number | string, status) => api.patch(`/api/bug-reports/${id}/status`, { status }).then(res => res.data);
export const markBugReportsAsReadBatch = (ids) => api.post('/api/bug-reports/read-batch', { ids }).then(res => res.data);
export const updateBugReportsBatchStatus = (ids, status) => api.post('/api/bug-reports/batch-status', { ids, status }).then(res => res.data);
export const markAllBugReportsAsRead = () => api.post('/api/bug-reports/read-all').then(res => res.data);
