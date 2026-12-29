import api from './core';

// =========================================================================
// [Step 12] 공급업체 및 위탁제조 관리 (Supplier & Contract Manufacturer Management)
// ISO 13485:2016 §4.1.5, §7.4 / ISO 22716:2007 §12 / 21 CFR 820.50
// =========================================================================

// 1. 공급업체 품질 적격성 마스터 (ASL)
export const fetchSupplierQualifications = (params = {}) =>
    api.get('/api/quality/suppliers/qualifications', { params }).then(res => res.data);

export const fetchSupplierQualificationById = (id) =>
    api.get(`/api/quality/suppliers/qualifications/${id}`).then(res => res.data);

export const createSupplierQualification = (data) =>
    api.post('/api/quality/suppliers/qualifications', data).then(res => res.data);

export const updateSupplierQualification = (id, data) =>
    api.put(`/api/quality/suppliers/qualifications/${id}`, data).then(res => res.data);

export const deleteSupplierQualification = (id) =>
    api.delete(`/api/quality/suppliers/qualifications/${id}`);

export const transitionSupplierStatus = (id, status, approvedBy = '') =>
    api.post(`/api/quality/suppliers/qualifications/${id}/status`, null, {
        params: { status, approvedBy }
    }).then(res => res.data);

// 2. 공급업체 정기 종합평가
export const fetchSupplierEvaluations = (params = {}) =>
    api.get('/api/quality/suppliers/evaluations', { params }).then(res => res.data);

export const fetchSupplierEvaluationsByQualification = (qualificationId) =>
    api.get(`/api/quality/suppliers/qualifications/${qualificationId}/evaluations`).then(res => res.data);

export const createSupplierEvaluation = (data) =>
    api.post('/api/quality/suppliers/evaluations', data).then(res => res.data);

export const updateSupplierEvaluation = (id, data) =>
    api.put(`/api/quality/suppliers/evaluations/${id}`, data).then(res => res.data);

export const deleteSupplierEvaluation = (id) =>
    api.delete(`/api/quality/suppliers/evaluations/${id}`);

// 3. 품질협약서 (Quality Assurance Agreement - QAA)
export const fetchQualityAgreements = (params = {}) =>
    api.get('/api/quality/suppliers/agreements', { params }).then(res => res.data);

export const fetchQualityAgreementById = (id) =>
    api.get(`/api/quality/suppliers/agreements/${id}`).then(res => res.data);

export const createQualityAgreement = (data) =>
    api.post('/api/quality/suppliers/agreements', data).then(res => res.data);

export const updateQualityAgreement = (id, data) =>
    api.put(`/api/quality/suppliers/agreements/${id}`, data).then(res => res.data);

export const deleteQualityAgreement = (id) =>
    api.delete(`/api/quality/suppliers/agreements/${id}`);

// 4. 공급업체 6대 핵심 KPI 통계
export const fetchSupplierKpi = () =>
    api.get('/api/quality/suppliers/kpi').then(res => res.data);
