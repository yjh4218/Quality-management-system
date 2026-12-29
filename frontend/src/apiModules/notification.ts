import api from './core';
import type { QueryParams } from '../types/query';

// --- Manufacturer Categories ---
export const getManufacturerCategories = () => api.get('/api/manufacturer-categories').then(res => res.data);
export const saveManufacturerCategory = (category) => {
    if (category.id) return api.put(`/api/manufacturer-categories/${category.id}`, category).then(res => res.data);
    return api.post('/api/manufacturer-categories', category).then(res => res.data);
};
export const deleteManufacturerCategory = (id: number | string) => api.delete(`/api/manufacturer-categories/${id}`);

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
export const getMyNotifications = (params: QueryParams = {}) => {
    const query: QueryParams = {};
    if (params?.startDate) query.startDate = params.startDate;
    if (params?.endDate) query.endDate = params.endDate;
    if (params?.all) query.all = true;
    return api.get('/api/notifications', { params: query, skipLoading: true, skipToast: true }).catch(() => ({ data: [] }));
};
export const getUnreadNotificationCount = () => api.get('/api/notifications/unread-count', { skipLoading: true, skipToast: true }).catch(() => ({ data: 0 }));
export const readNotification = (id: number | string) => api.post(`/api/notifications/${id}/read`);
export const readAllNotifications = () => api.post('/api/notifications/read-all');
export const readBatchNotifications = (ids) => api.post('/api/notifications/read-batch', { ids });
export const deleteNotification = (id: number | string) => api.delete(`/api/notifications/${id}`);
export const deleteBatchNotifications = (ids) => api.post('/api/notifications/delete-batch', { ids });

// --- Notification Settings APIs ---
export const getNotificationSettings = () => api.get('/api/notifications/settings').then(res => res.data);
export const createNotificationSetting = (setting) => api.post('/api/notifications/settings', setting).then(res => res.data);
export const updateNotificationSetting = (id: number | string, payload) => api.put(`/api/notifications/settings/${id}`, payload).then(res => res.data);

export const getProductTestReports = (productId: number | string) => api.get(`/api/products/${productId}/test-reports`);
export const addProductTestReport = (productId: number | string, data) => api.post(`/api/products/${productId}/test-reports`, data);
export const deleteProductTestReport = (reportId: number | string) => api.delete(`/api/products/test-reports/${reportId}`);
