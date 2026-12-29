import api from './core';

// Dashboard Layout APIs
export const getDashboardLayouts = () => api.get('/api/dashboard-layouts').then(res => res.data);
export const createDashboardLayout = (data) => api.post('/api/dashboard-layouts', data).then(res => res.data);
export const updateDashboardLayout = (id: number | string, data) => api.put(`/api/dashboard-layouts/${id}`, data).then(res => res.data);
export const deleteDashboardLayout = (id: number | string) => api.delete(`/api/dashboard-layouts/${id}`);

// Page Guide Management
export const getPageGuides = () => api.get('/api/guides').then(res => res.data);
export const getPageGuide = (pageKey) => api.get(`/api/guides/${pageKey}`, { skipToast: true }).then(res => res.data);
export const savePageGuide = (data) => api.post('/api/guides', data).then(res => res.data);
export const deletePageGuide = (id: number | string) => api.delete(`/api/guides/${id}`);

// [휴지통 관련]
export const getTrashItems = () => api.get('/api/admin/trash');
export const restoreTrashItem = (type, id: number | string) => api.post(`/api/admin/trash/${type}/${id}/restore`);
export const hardDeleteTrashItem = (type, id: number | string) => api.delete(`/api/admin/trash/${type}/${id}`);
