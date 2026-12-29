import api from './core';

// =============================================================================
// [교육훈련 및 자격관리(Training & Competence) API - Step 08 & ISO 13485 / ISO 22716]
// =============================================================================

// 1. 교육과정 마스터 (Training Courses)
export const fetchTrainingCourses = (params) =>
    api.get('/api/training/courses', { params });

export const fetchTrainingCourseById = (id) =>
    api.get(`/api/training/courses/${id}`).then(res => res.data);

export const createTrainingCourse = (data) =>
    api.post('/api/training/courses', data).then(res => res.data);

export const updateTrainingCourse = (id, data) =>
    api.put(`/api/training/courses/${id}`, data).then(res => res.data);

export const deleteTrainingCourse = (id) =>
    api.delete(`/api/training/courses/${id}`);

// 2. 교육이수 및 평가 기록 (Training Records)
export const fetchTrainingRecords = (params) =>
    api.get('/api/training/records', { params });

export const fetchTrainingRecordById = (id) =>
    api.get(`/api/training/records/${id}`).then(res => res.data);

export const createTrainingRecord = (data) =>
    api.post('/api/training/records', data).then(res => res.data);

export const updateTrainingRecord = (id, data) =>
    api.put(`/api/training/records/${id}`, data).then(res => res.data);

export const deleteTrainingRecord = (id) =>
    api.delete(`/api/training/records/${id}`);

// 3. 직무 자격 적격성 매트릭스 (User Qualifications)
export const fetchUserQualifications = (params) =>
    api.get('/api/training/qualifications', { params });

export const fetchUserQualificationById = (id) =>
    api.get(`/api/training/qualifications/${id}`).then(res => res.data);

export const createUserQualification = (data) =>
    api.post('/api/training/qualifications', data).then(res => res.data);

export const updateUserQualification = (id, data) =>
    api.put(`/api/training/qualifications/${id}`, data).then(res => res.data);

export const deleteUserQualification = (id) =>
    api.delete(`/api/training/qualifications/${id}`);

// 4. 대시보드 KPI 서머리 통계
export const fetchTrainingMetrics = () =>
    api.get('/api/training/metrics').then(res => res.data);
