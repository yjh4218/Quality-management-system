import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [고객 불만 및 시판 후 이상사례 평가 (ISO 13485:2016 §8.2.2 / ISO 22716:2007 §10) API - Step 15]
// Defect Resolution: D-9 해소 (LOT 미상 접수 허용 및 안전성 평가 연계)
// =========================================================================

export const fetchComplaintSafetyKpis = () =>
    api.get('/api/complaints/safety/kpis').then(res => res.data);

export const fetchComplaintSafetyEvaluations = (params: QueryParams = {}) =>
    api.get('/api/complaints/safety', { params }).then(res => res.data);

export const fetchComplaintSafetyEvaluationById = (id: number | string) =>
    api.get(`/api/complaints/safety/${id}`).then(res => res.data);

export const createComplaintSafetyEvaluation = (data) =>
    api.post('/api/complaints/safety', data).then(res => res.data);

export const createComplaintSafetyFromClaim = (claimId: number | string) =>
    api.post(`/api/complaints/safety/from-claim/${claimId}`).then(res => res.data);

export const evaluateComplaintCausality = (id: number | string, data) =>
    api.put(`/api/complaints/safety/${id}/causality`, data).then(res => res.data);

export const submitComplaintRegulatoryReport = (id: number | string, data) =>
    api.put(`/api/complaints/safety/${id}/regulatory-report`, data).then(res => res.data);

export const recordComplaintInvestigation = (id: number | string, data) =>
    api.put(`/api/complaints/safety/${id}/investigation`, data).then(res => res.data);

export const closeComplaintSafetyEvaluation = (id: number | string, data) =>
    api.put(`/api/complaints/safety/${id}/close`, data).then(res => res.data);

export const addComplaintActionItem = (id: number | string, data) =>
    api.post(`/api/complaints/safety/${id}/actions`, data).then(res => res.data);

export const updateComplaintActionItem = (itemId: number | string, data) =>
    api.put(`/api/complaints/safety/actions/${itemId}`, data).then(res => res.data);

export const verifyComplaintActionItem = (itemId: number | string, verifiedBy, result) =>
    api.put(`/api/complaints/safety/actions/${itemId}/verify`, null, { params: { verifiedBy, result } }).then(res => res.data);

export const deleteComplaintActionItem = (itemId: number | string) =>
    api.delete(`/api/complaints/safety/actions/${itemId}`);
