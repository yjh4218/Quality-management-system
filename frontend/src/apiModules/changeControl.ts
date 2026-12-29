import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// 🔄 Step 11: 변경관리 (Change Control - ISO 13485 §7.3.9 / ISO 22716 §11)
// =========================================================================

// 1. 변경요청서 (Change Requests)
export const fetchChangeRequests = (params: QueryParams) =>
    api.get('/api/quality/change-controls/requests', { params });

export const fetchChangeRequestById = (id: number | string) =>
    api.get(`/api/quality/change-controls/requests/${id}`).then(res => res.data);

export const createChangeRequest = (data) =>
    api.post('/api/quality/change-controls/requests', data).then(res => res.data);

export const updateChangeRequest = (id: number | string, data) =>
    api.put(`/api/quality/change-controls/requests/${id}`, data).then(res => res.data);

export const deleteChangeRequest = (id: number | string) =>
    api.delete(`/api/quality/change-controls/requests/${id}`);

export const transitionChangeStatus = (id: number | string, nextStatus) =>
    api.post(`/api/quality/change-controls/requests/${id}/transition`, null, { params: { nextStatus } }).then(res => res.data);

// 2. CCB 심의 및 효과성 평가
export const reviewCcbChange = (id: number | string, data) =>
    api.post(`/api/quality/change-controls/requests/${id}/ccb-review`, data).then(res => res.data);

export const evaluateChangeEffectiveness = (id: number | string, data) =>
    api.post(`/api/quality/change-controls/requests/${id}/effectiveness`, data).then(res => res.data);

// 3. 실행 조치과제 (Change Action Items)
export const fetchChangeActionItems = (changeRequestId: number | string) =>
    api.get(`/api/quality/change-controls/requests/${changeRequestId}/action-items`).then(res => res.data);

export const createChangeActionItem = (changeRequestId: number | string, data) =>
    api.post(`/api/quality/change-controls/requests/${changeRequestId}/action-items`, data).then(res => res.data);

export const updateChangeActionItem = (changeRequestId: number | string, itemId: number | string, data) =>
    api.put(`/api/quality/change-controls/requests/${changeRequestId}/action-items/${itemId}`, data).then(res => res.data);

export const deleteChangeActionItem = (changeRequestId: number | string, itemId: number | string) =>
    api.delete(`/api/quality/change-controls/requests/${changeRequestId}/action-items/${itemId}`);

// 4. 6대 KPI 통계
export const fetchChangeControlKpi = () =>
    api.get('/api/quality/change-controls/kpi').then(res => res.data);
