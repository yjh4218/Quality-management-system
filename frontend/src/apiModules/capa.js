import api from './core';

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
