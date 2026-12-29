import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [19단계] 내부심사·자체점검·경영검토 (Internal Audit & Management Review)
// 규제 표준: ISO 13485:2016 §8.2.4/§5.6, ISO 22716:2007 §13, ISO 19011:2018
// =========================================================================

// KPI
export const fetchInternalAuditKpi = () =>
    api.get('/api/internal-audits/kpi').then(res => res.data);

// 1. 내부심사 계획 및 관리
export const fetchInternalAudits = (params: QueryParams = {}) =>
    api.get('/api/internal-audits', { params }).then(res => res.data);

export const fetchInternalAuditById = (id: number | string) =>
    api.get(`/api/internal-audits/${id}`).then(res => res.data);

export const createInternalAudit = (data) =>
    api.post('/api/internal-audits', data).then(res => res.data);

export const updateInternalAudit = (id: number | string, data) =>
    api.put(`/api/internal-audits/${id}`, data).then(res => res.data);

export const deleteInternalAudit = (id: number | string) =>
    api.delete(`/api/internal-audits/${id}`).then(res => res.data);

// 2. 심사 체크리스트
export const fetchAuditChecklists = (auditId: number | string) =>
    api.get(`/api/internal-audits/${auditId}/checklists`).then(res => res.data);

export const createAuditChecklist = (data) =>
    api.post('/api/internal-audits/checklists', data).then(res => res.data);

export const updateAuditChecklist = (id: number | string, data) =>
    api.put(`/api/internal-audits/checklists/${id}`, data).then(res => res.data);

export const deleteAuditChecklist = (id: number | string) =>
    api.delete(`/api/internal-audits/checklists/${id}`).then(res => res.data);

// 3. 심사 지적사항 (Findings)
export const fetchAllAuditFindings = () =>
    api.get('/api/internal-audits/findings').then(res => res.data);

export const fetchAuditFindings = (auditId: number | string) =>
    api.get(`/api/internal-audits/${auditId}/findings`).then(res => res.data);

export const createAuditFinding = (data) =>
    api.post('/api/internal-audits/findings', data).then(res => res.data);

export const updateAuditFinding = (id: number | string, data) =>
    api.put(`/api/internal-audits/findings/${id}`, data).then(res => res.data);

export const deleteAuditFinding = (id: number | string) =>
    api.delete(`/api/internal-audits/findings/${id}`).then(res => res.data);

// 4. 경영검토 (Management Review)
export const fetchAllManagementReviews = (params: QueryParams = {}) =>
    api.get('/api/internal-audits/management-reviews', { params }).then(res => res.data);

export const fetchManagementReviewById = (id: number | string) =>
    api.get(`/api/internal-audits/management-reviews/${id}`).then(res => res.data);

export const createManagementReview = (data) =>
    api.post('/api/internal-audits/management-reviews', data).then(res => res.data);

export const updateManagementReview = (id: number | string, data) =>
    api.put(`/api/internal-audits/management-reviews/${id}`, data).then(res => res.data);

export const deleteManagementReview = (id: number | string) =>
    api.delete(`/api/internal-audits/management-reviews/${id}`).then(res => res.data);
