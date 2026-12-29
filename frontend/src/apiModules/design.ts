import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [설계개발 및 DHF (ISO 13485:2016 §7.3 / 21 CFR 820.30) API - Step 10]
// =========================================================================

// 1. 설계개발 프로젝트 마스터 (Design Projects)
export const fetchDesignProjects = (params: QueryParams) =>
    api.get('/api/quality/design-controls/projects', { params });

export const fetchDesignProjectById = (id: number | string) =>
    api.get(`/api/quality/design-controls/projects/${id}`).then(res => res.data);

export const createDesignProject = (data) =>
    api.post('/api/quality/design-controls/projects', data).then(res => res.data);

export const updateDesignProject = (id: number | string, data) =>
    api.put(`/api/quality/design-controls/projects/${id}`, data).then(res => res.data);

export const deleteDesignProject = (id: number | string) =>
    api.delete(`/api/quality/design-controls/projects/${id}`);

export const advanceDesignProjectPhase = (id: number | string, nextPhase) =>
    api.post(`/api/quality/design-controls/projects/${id}/phase`, null, { params: { nextPhase } }).then(res => res.data);

export const updateDesignProjectDhfStatus = (id: number | string, dhfStatus) =>
    api.post(`/api/quality/design-controls/projects/${id}/dhf-status`, null, { params: { dhfStatus } }).then(res => res.data);

// 2. 설계통제 항목 및 추적성 (Control Items)
export const fetchDesignControlItems = (projectId: number | string) =>
    api.get(`/api/quality/design-controls/projects/${projectId}/items`).then(res => res.data);

export const createDesignControlItem = (projectId: number | string, data) =>
    api.post(`/api/quality/design-controls/projects/${projectId}/items`, data).then(res => res.data);

export const updateDesignControlItem = (projectId: number | string, itemId: number | string, data) =>
    api.put(`/api/quality/design-controls/projects/${projectId}/items/${itemId}`, data).then(res => res.data);

export const deleteDesignControlItem = (projectId: number | string, itemId: number | string) =>
    api.delete(`/api/quality/design-controls/projects/${projectId}/items/${itemId}`);

// 3. 설계 심의 및 단계 게이트 (Reviews)
export const fetchDesignReviewRecords = (projectId: number | string) =>
    api.get(`/api/quality/design-controls/projects/${projectId}/reviews`).then(res => res.data);

export const createDesignReviewRecord = (projectId: number | string, data) =>
    api.post(`/api/quality/design-controls/projects/${projectId}/reviews`, data).then(res => res.data);

export const updateDesignReviewRecord = (projectId: number | string, recordId: number | string, data) =>
    api.put(`/api/quality/design-controls/projects/${projectId}/reviews/${recordId}`, data).then(res => res.data);

export const deleteDesignReviewRecord = (projectId: number | string, recordId: number | string) =>
    api.delete(`/api/quality/design-controls/projects/${projectId}/reviews/${recordId}`);

// 4. 요구사항 추적성 매트릭스 (RTM) & KPI
export const fetchDesignTraceabilityMatrix = (projectId: number | string) =>
    api.get(`/api/quality/design-controls/projects/${projectId}/traceability-matrix`).then(res => res.data);

export const fetchDesignKpiMetrics = () =>
    api.get('/api/quality/design-controls/kpi').then(res => res.data);
