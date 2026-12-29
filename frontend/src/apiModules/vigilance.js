import api from './core';

// =========================================================================
// 17. 규제보고 (Vigilance & MDR) 및 제품 회수 (Product Recall) API
// =========================================================================

export const fetchVigilanceRecallKpis = () =>
    api.get('/api/vigilance-recall/kpi').then(res => res.data);

export const fetchVigilanceReports = (params = {}) =>
    api.get('/api/vigilance', { params }).then(res => res.data);

export const fetchVigilanceReportById = (id) =>
    api.get(`/api/vigilance/${id}`).then(res => res.data);

export const createVigilanceReport = (data) =>
    api.post('/api/vigilance', data).then(res => res.data);

export const updateVigilanceReport = (id, data) =>
    api.put(`/api/vigilance/${id}`, data).then(res => res.data);

export const submitVigilanceReport = (id, authoritySubmissionNumber, submissionDate) =>
    api.post(`/api/vigilance/${id}/submit`, { authoritySubmissionNumber, submissionDate }).then(res => res.data);

export const transitionVigilanceStatus = (id, status) =>
    api.post(`/api/vigilance/${id}/status`, { status }).then(res => res.data);

export const deleteVigilanceReport = (id) =>
    api.delete(`/api/vigilance/${id}`);

export const fetchProductRecalls = (params = {}) =>
    api.get('/api/recalls', { params }).then(res => res.data);

export const fetchProductRecallById = (id) =>
    api.get(`/api/recalls/${id}`).then(res => res.data);

export const createProductRecall = (data) =>
    api.post('/api/recalls', data).then(res => res.data);

export const updateProductRecall = (id, data) =>
    api.put(`/api/recalls/${id}`, data).then(res => res.data);

export const updateRecallReconciliation = (id, data) =>
    api.put(`/api/recalls/${id}/reconciliation`, data).then(res => res.data);

export const transitionProductRecallStatus = (id, status, closureSummary) =>
    api.post(`/api/recalls/${id}/status`, { status, closureSummary }).then(res => res.data);

export const deleteProductRecall = (id) =>
    api.delete(`/api/recalls/${id}`);
