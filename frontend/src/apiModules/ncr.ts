import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [14단계] 부적합품 관리 및 출하승인 (NCR & Release Controls) API
// ISO 13485:2016 §8.3 / ISO 22716:2007 §8.4 / 21 CFR 820.90
// =========================================================================

export const fetchNcrKpis = () =>
    api.get('/api/ncr/kpis').then(res => res.data);

export const fetchNcrs = (params: QueryParams = {}) =>
    api.get('/api/ncr', { params }).then(res => res.data);

export const fetchNcrById = (id: number | string) =>
    api.get(`/api/ncr/${id}`).then(res => res.data);

export const fetchNcrByNumber = (ncrNumber) =>
    api.get(`/api/ncr/by-number/${encodeURIComponent(ncrNumber)}`).then(res => res.data);

export const createNcr = (data) =>
    api.post('/api/ncr', data).then(res => res.data);

export const createNcrFromInbound = (inboundId: number | string) =>
    api.post(`/api/ncr/from-inbound/${inboundId}`).then(res => res.data);

export const updateNcr = (id: number | string, data) =>
    api.put(`/api/ncr/${id}`, data).then(res => res.data);

export const submitNcrInvestigation = (id: number | string, data) =>
    api.patch(`/api/ncr/${id}/investigation`, data).then(res => res.data);

export const decideNcrDisposition = (id: number | string, data) =>
    api.post(`/api/ncr/${id}/disposition`, data).then(res => res.data);

export const updateNcrQuarantine = (id: number | string, data) =>
    api.patch(`/api/ncr/${id}/quarantine`, data).then(res => res.data);

export const closeNcr = (id: number | string, data) =>
    api.post(`/api/ncr/${id}/close`, data).then(res => res.data);

export const checkReleaseEligibility = (params: QueryParams = {}) =>
    api.get('/api/ncr/check-release-eligibility', { params }).then(res => res.data);

export const addNcrActionItem = (id: number | string, data) =>
    api.post(`/api/ncr/${id}/actions`, data).then(res => res.data);

export const completeNcrActionItem = (actionId: number | string) =>
    api.patch(`/api/ncr/actions/${actionId}/complete`).then(res => res.data);

export const verifyNcrActionItem = (actionId: number | string, result, notes = '') =>
    api.patch(`/api/ncr/actions/${actionId}/verify`, null, { params: { result, notes } }).then(res => res.data);

export const cancelNcrActionItem = (actionId: number | string, reason) =>
    api.post(`/api/ncr/actions/${actionId}/cancel`, { reason }).then(res => res.data);

export const ncrCancellationApi = {
    history: (id: number | string) => api.get(`/api/ncr/${id}/cancellation-requests`).then(res => res.data),
    request: (id: number | string, reason) => api.post(`/api/ncr/${id}/cancellation-requests`, { reason }).then(res => res.data),
    approve: (id: number | string, requestId: number | string, comment) => api.post(`/api/ncr/${id}/cancellation-requests/${requestId}/approve`, { comment }).then(res => res.data),
    reject: (id: number | string, requestId: number | string, comment) => api.post(`/api/ncr/${id}/cancellation-requests/${requestId}/reject`, { comment }).then(res => res.data)
};
