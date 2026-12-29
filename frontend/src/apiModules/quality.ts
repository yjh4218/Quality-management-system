import api from './core';
import { compressImageToWebP } from '../utils/imageCompressor';
import type { QueryParams } from '../types/query';

export const getInboundData = (params: QueryParams = {}) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.excludeStatus) queryParams.append('excludeStatus', params.excludeStatus);
    if (params.grnNumber) queryParams.append('grnNumber', params.grnNumber);
    return api.get(`/api/quality/inbound?${queryParams.toString()}`);
};
export const updateInboundData = (id: number | string, data) => api.put(`/api/quality/inbound/${id}`, data);
export const batchUpdateInboundData = (updates) => api.put('/api/quality/inbound/batch', updates);
export const completeInboundInspection = (id: number | string) => api.post(`/api/quality/inbound/${id}/complete`);
export const getInboundHistory = (id: number | string) => api.get(`/api/quality/inbound/${id}/history`, { skipToast: true }).catch(() => ({ data: [] }));
export const deleteInbound = (id: number | string) => api.delete(`/api/quality/inbound/${id}`);
export const uploadCoaFile = async (file: File, productName = '', onUploadProgress = null) => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post(`/api/quality/inbound/upload-coa?productName=${encodeURIComponent(productName)}`, formData, {
        skipLoading: true,
        ...(typeof onUploadProgress === 'function' ? { onUploadProgress } : {})
    });
};
export const submitQualityReport = (report) => api.post('/api/quality/report', report);
export const triggerWmsFetch = () => api.post('/api/quality/fetch-wms');
export const getLotPpmAnalysis = (params: QueryParams = {}) => {
    const query = new URLSearchParams();
    if (params.itemCode) query.append('itemCode', params.itemCode);
    if (params.productName) query.append('productName', params.productName);
    if (params.lotNumber) query.append('lotNumber', params.lotNumber);
    if (params.startDate) query.append('startDate', params.startDate);
    if (params.endDate) query.append('endDate', params.endDate);
    if (params.groupByMaster !== undefined) query.append('groupByMaster', params.groupByMaster);
    return api.get(`/api/quality-analytics/lot-ppm?${query.toString()}`);
};
export const exportInboundExcel = (params: QueryParams) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.grnNumber) queryParams.append('grnNumber', params.grnNumber);
    return api.get(`/api/quality/export?${queryParams.toString()}`, { responseType: 'blob' });
};
export const importInboundExcel = (file: File) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post('/api/quality/import', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const downloadInboundTemplate = () => api.get('/api/quality/import-template', { responseType: 'blob' });
export const requestCoaEmails = (startDate, endDate, customEmails = {}) => api.post('/api/quality/request-coa', { startDate, endDate, customEmails });
export const getCoaRequestPreview = (startDate, endDate) => api.get(`/api/quality/request-coa/preview?startDate=${startDate}&endDate=${endDate}`);
export const getCoaRequestHistory = (params: QueryParams = {}) => {
    const query = new URLSearchParams();
    const isValid = (v) => v !== undefined && v !== null && String(v).trim() !== '' && String(v).trim().toUpperCase() !== 'ALL' && String(v).trim() !== '전체';
    if (isValid(params.manufacturer)) query.append('manufacturer', String(params.manufacturer).trim());
    if (isValid(params.status)) query.append('status', String(params.status).trim());
    if (isValid(params.startDate)) query.append('startDate', String(params.startDate).trim());
    if (isValid(params.endDate)) query.append('endDate', String(params.endDate).trim());
    const qs = query.toString();
    return api.get(qs ? `/api/quality/coa-requests/history?${qs}` : '/api/quality/coa-requests/history');
};
export const sendCoaReminders = (logIds) => api.post('/api/quality/coa-requests/remind', { logIds });
export const getInboundLabelInfo = (inboundId: number | string) => api.get(`/api/quality/inbound/${inboundId}/label-info`);
export const getNonConformingStats = () => api.get('/api/quality/non-conforming-stats', { skipToast: true });
export const getItemInspectionLevel = (itemCode) =>
    api.get(`/api/quality/inbound/inspection-level/${encodeURIComponent(itemCode)}`, { skipToast: true });
export const getInspectionGradeCriteria = () =>
    api.get('/api/quality-reports/inspection-grade-criteria', { skipToast: true });
export const updateInspectionGradeCriteria = (data) =>
    api.put('/api/quality-reports/inspection-grade-criteria', data);

// [성능 최적화] 마스터 데이터 프론트엔드 인메모리 캐시 (TTL 5분)
// [성능 최적화] 마스터 데이터 캐시 호환 래퍼
