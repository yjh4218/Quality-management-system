import api from './core';

// ============================================================================
// 21단계: CSV 밸리데이션 및 운영 승인 (GAMP 5, 21 CFR Part 11, ISO 13485 §4.1.6)
// ============================================================================

// 0. KPI 지표
export const fetchCsvKpi = () =>
    api.get('/api/csv-validation/kpi').then(res => res.data);

// 1. CSV 프로젝트
export const fetchCsvProjects = () =>
    api.get('/api/csv-validation/projects').then(res => res.data);

export const fetchCsvProject = (id: number | string) =>
    api.get(`/api/csv-validation/projects/${id}`).then(res => res.data);

export const createCsvProject = (data) =>
    api.post('/api/csv-validation/projects', data).then(res => res.data);

export const updateCsvProject = (id: number | string, data) =>
    api.put(`/api/csv-validation/projects/${id}`, data).then(res => res.data);

export const deleteCsvProject = (id: number | string) =>
    api.delete(`/api/csv-validation/projects/${id}`).then(res => res.data);

// 2. IQ / OQ / PQ 테스트 프로토콜
export const fetchCsvProtocols = (projectId: number | string) =>
    api.get(`/api/csv-validation/projects/${projectId}/protocols`).then(res => res.data);

export const createCsvProtocol = (data) =>
    api.post('/api/csv-validation/protocols', data).then(res => res.data);

export const updateCsvProtocol = (id: number | string, data) =>
    api.put(`/api/csv-validation/protocols/${id}`, data).then(res => res.data);

export const deleteCsvProtocol = (id: number | string) =>
    api.delete(`/api/csv-validation/protocols/${id}`).then(res => res.data);

// 3. 결함 및 잔여 리스크 관리
export const fetchCsvDefects = (projectId: number | string) =>
    api.get(`/api/csv-validation/projects/${projectId}/defects`).then(res => res.data);

export const createCsvDefect = (data) =>
    api.post('/api/csv-validation/defects', data).then(res => res.data);

export const updateCsvDefect = (id: number | string, data) =>
    api.put(`/api/csv-validation/defects/${id}`, data).then(res => res.data);

export const deleteCsvDefect = (id: number | string) =>
    api.delete(`/api/csv-validation/defects/${id}`).then(res => res.data);

// 4. Go-Live 최종 운영 승인 헌장
export const fetchCsvGoLive = (projectId: number | string) =>
    api.get(`/api/csv-validation/projects/${projectId}/go-live`).then(res => res.data);

export const createOrUpdateCsvGoLive = (data) =>
    api.post('/api/csv-validation/go-live', data).then(res => res.data);
