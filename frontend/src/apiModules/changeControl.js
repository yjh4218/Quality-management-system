import api from './core';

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
