import api from './core';

// =========================================================================
// [고객 불만 및 시판 후 이상사례 평가 (ISO 13485:2016 §8.2.2 / ISO 22716:2007 §10) API - Step 15]
// Defect Resolution: D-9 해소 (LOT 미상 접수 허용 및 안전성 평가 연계)
// =========================================================================

export const fetchComplaintSafetyKpis = () =>
    api.get('/api/complaints/safety/kpis').then(res => res.data);

export const fetchComplaintSafetyEvaluations = (params = {}) =>
    api.get('/api/complaints/safety', { params }).then(res => res.data);

export const fetchComplaintSafetyEvaluationById = (id) =>
    api.get(`/api/complaints/safety/${id}`).then(res => res.data);

export const createComplaintSafetyEvaluation = (data) =>
    api.post('/api/complaints/safety', data).then(res => res.data);

export const createComplaintSafetyFromClaim = (claimId) =>
    api.post(`/api/complaints/safety/from-claim/${claimId}`).then(res => res.data);

export const evaluateComplaintCausality = (id, data) =>
    api.put(`/api/complaints/safety/${id}/causality`, data).then(res => res.data);

export const submitComplaintRegulatoryReport = (id, data) =>
    api.put(`/api/complaints/safety/${id}/regulatory-report`, data).then(res => res.data);

export const recordComplaintInvestigation = (id, data) =>
    api.put(`/api/complaints/safety/${id}/investigation`, data).then(res => res.data);

export const closeComplaintSafetyEvaluation = (id, data) =>
    api.put(`/api/complaints/safety/${id}/close`, data).then(res => res.data);

export const addComplaintActionItem = (id, data) =>
    api.post(`/api/complaints/safety/${id}/actions`, data).then(res => res.data);

export const updateComplaintActionItem = (itemId, data) =>
    api.put(`/api/complaints/safety/actions/${itemId}`, data).then(res => res.data);

export const verifyComplaintActionItem = (itemId, verifiedBy, result) =>
    api.put(`/api/complaints/safety/actions/${itemId}/verify`, null, { params: { verifiedBy, result } }).then(res => res.data);

export const deleteComplaintActionItem = (itemId) =>
    api.delete(`/api/complaints/safety/actions/${itemId}`);
