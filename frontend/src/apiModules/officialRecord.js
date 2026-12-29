import api from './core';

// =========================================================================
// [Step 20] 공식 원본 및 전자서명 정책 (Official Records & 21 CFR Part 11 Electronic Signatures)
// =========================================================================

// 0. KPI 요약
export const fetchOfficialRecordsKpi = () =>
    api.get('/api/official-records/kpi').then(res => res.data);

// 1. 전자서명 & 감사대장 (Electronic Signatures)
export const fetchElectronicSignatures = () =>
    api.get('/api/official-records/signatures').then(res => res.data);

export const fetchSignatureById = (id) =>
    api.get(`/api/official-records/signatures/${id}`).then(res => res.data);

export const fetchSignaturesByTarget = (documentType, targetId) =>
    api.get(`/api/official-records/signatures/by-target?documentType=${documentType}&targetId=${targetId}`).then(res => res.data);

export const fetchSignableDocumentTypes = () =>
    api.get('/api/official-records/signable-types').then(res => res.data);

export const createElectronicSignature = (data) =>
    api.post('/api/official-records/signatures', data).then(res => res.data);

export const revokeElectronicSignature = (id, reason) =>
    api.post(`/api/official-records/signatures/${id}/revoke`, { reason }).then(res => res.data);

// 2. 21 CFR Part 11 자가평가 매트릭스
export const fetchPart11Assessments = () =>
    api.get('/api/official-records/part11-assessments').then(res => res.data);

export const createPart11Assessment = (data) =>
    api.post('/api/official-records/part11-assessments', data).then(res => res.data);

export const updatePart11Assessment = (id, data) =>
    api.put(`/api/official-records/part11-assessments/${id}`, data).then(res => res.data);

export const deletePart11Assessment = (id) =>
    api.delete(`/api/official-records/part11-assessments/${id}`).then(res => res.data);

// 3. 공식 원본 및 보존 정책 (DEC-01)
export const fetchOfficialRecordPolicies = () =>
    api.get('/api/official-records/policies').then(res => res.data);

export const createOfficialRecordPolicy = (data) =>
    api.post('/api/official-records/policies', data).then(res => res.data);

export const updateOfficialRecordPolicy = (id, data) =>
    api.put(`/api/official-records/policies/${id}`, data).then(res => res.data);

export const approveOfficialRecordPolicy = (id, version) =>
    api.post(`/api/official-records/policies/${id}/approve`, null, { params: { version } }).then(res => res.data);

export const deleteOfficialRecordPolicy = (id) =>
    api.delete(`/api/official-records/policies/${id}`).then(res => res.data);
