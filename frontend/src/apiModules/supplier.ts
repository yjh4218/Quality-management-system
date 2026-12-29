import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [Step 12] 공급업체 및 위탁제조 관리 (Supplier & Contract Manufacturer Management)
// ISO 13485:2016 §4.1.5, §7.4 / ISO 22716:2007 §12 / 21 CFR 820.50
// =========================================================================

// 1. 공급업체 품질 적격성 마스터 (ASL)
export const fetchSupplierQualifications = (params: QueryParams = {}) =>
    api.get('/api/quality/suppliers/qualifications', { params }).then(res => res.data);

export const fetchSupplierQualificationById = (id: number | string) =>
    api.get(`/api/quality/suppliers/qualifications/${id}`).then(res => res.data);

export const createSupplierQualification = (data) =>
    api.post('/api/quality/suppliers/qualifications', data).then(res => res.data);

export const updateSupplierQualification = (id: number | string, data) =>
    api.put(`/api/quality/suppliers/qualifications/${id}`, data).then(res => res.data);

export const deleteSupplierQualification = (id: number | string) =>
    api.delete(`/api/quality/suppliers/qualifications/${id}`);

export const transitionSupplierStatus = (id: number | string, status, approvedBy = '') =>
    api.post(`/api/quality/suppliers/qualifications/${id}/status`, null, {
        params: { status, approvedBy }
    }).then(res => res.data);

// 2. 공급업체 정기 종합평가
export const fetchSupplierEvaluations = (params: QueryParams = {}) =>
    api.get('/api/quality/suppliers/evaluations', { params }).then(res => res.data);

export const fetchSupplierEvaluationsByQualification = (qualificationId: number | string) =>
    api.get(`/api/quality/suppliers/qualifications/${qualificationId}/evaluations`).then(res => res.data);

export const createSupplierEvaluation = (data) =>
    api.post('/api/quality/suppliers/evaluations', data).then(res => res.data);

export const updateSupplierEvaluation = (id: number | string, data) =>
    api.put(`/api/quality/suppliers/evaluations/${id}`, data).then(res => res.data);

export const deleteSupplierEvaluation = (id: number | string) =>
    api.delete(`/api/quality/suppliers/evaluations/${id}`);

// 3. 품질협약서 (Quality Assurance Agreement - QAA)
export const fetchQualityAgreements = (params: QueryParams = {}) =>
    api.get('/api/quality/suppliers/agreements', { params }).then(res => res.data);

export const fetchQualityAgreementById = (id: number | string) =>
    api.get(`/api/quality/suppliers/agreements/${id}`).then(res => res.data);

export const createQualityAgreement = (data) =>
    api.post('/api/quality/suppliers/agreements', data).then(res => res.data);

export const updateQualityAgreement = (id: number | string, data) =>
    api.put(`/api/quality/suppliers/agreements/${id}`, data).then(res => res.data);

export const deleteQualityAgreement = (id: number | string) =>
    api.delete(`/api/quality/suppliers/agreements/${id}`);

// 4. 공급업체 6대 핵심 KPI 통계
export const fetchSupplierKpi = () =>
    api.get('/api/quality/suppliers/kpi').then(res => res.data);
