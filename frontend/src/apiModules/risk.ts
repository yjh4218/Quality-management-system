import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [위험관리 (ISO 14971:2019) API - Step 09]
// =========================================================================

// 1. 위험성 평가 문서 (Risk Assessments)
export const fetchRiskAssessments = (params: QueryParams) =>
    api.get('/api/quality/risks', { params });

export const fetchRiskAssessmentById = (id: number | string) =>
    api.get(`/api/quality/risks/${id}`).then(res => res.data);

export const createRiskAssessment = (data) =>
    api.post('/api/quality/risks', data).then(res => res.data);

export const updateRiskAssessment = (id: number | string, data) =>
    api.put(`/api/quality/risks/${id}`, data).then(res => res.data);

export const deleteRiskAssessment = (id: number | string) =>
    api.delete(`/api/quality/risks/${id}`);

export const approveRiskAssessment = (id: number | string, approver) =>
    api.post(`/api/quality/risks/${id}/approve`, null, { params: { approver } }).then(res => res.data);

// 2. 위해요인 및 FMEA 위험 통제 조치 (Hazard Items)
export const fetchRiskHazardItems = (assessmentId: number | string) =>
    api.get(`/api/quality/risks/${assessmentId}/hazards`).then(res => res.data);

export const createRiskHazardItem = (assessmentId: number | string, data) =>
    api.post(`/api/quality/risks/${assessmentId}/hazards`, data).then(res => res.data);

export const updateRiskHazardItem = (assessmentId: number | string, hazardId: number | string, data) =>
    api.put(`/api/quality/risks/${assessmentId}/hazards/${hazardId}`, data).then(res => res.data);

export const deleteRiskHazardItem = (assessmentId: number | string, hazardId: number | string) =>
    api.delete(`/api/quality/risks/${assessmentId}/hazards/${hazardId}`);

// 3. 종합 KPI 지표 및 5x5 FMEA 매트릭스 집계
export const fetchRiskKpiMetrics = () =>
    api.get('/api/quality/risks/kpi').then(res => res.data);
