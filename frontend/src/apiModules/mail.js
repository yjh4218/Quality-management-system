import api from './core';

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
