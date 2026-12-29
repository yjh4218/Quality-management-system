import api from './core';
import { compressImageToWebP } from '../utils/imageCompressor';
import type { QueryParams } from '../types/query';

// Production Audit (Photo Audit) APIs
export const getProductionAudits = (manufacturerName, params: QueryParams = {}) => {
    const query = new URLSearchParams();
    if (manufacturerName) query.append('manufacturerName', manufacturerName);
    if (params?.startDate) query.append('startDate', params.startDate);
    if (params?.endDate) query.append('endDate', params.endDate);
    if (params?.all) query.append('all', 'true');
    const qs = query.toString();
    return api.get(`/api/production-audits${qs ? `?${qs}` : ''}`);
};
export const getProductionAuditById = (id: number | string) =>
    api.get(`/api/production-audits/${id}`);
export const getPendingProductionAudits = (manufacturerName) =>
    api.get(`/api/production-audits/pending${manufacturerName ? `?manufacturerName=${encodeURIComponent(manufacturerName)}` : ''}`);
export const getProductionAuditPackagingContext = (itemCode) =>
    api.get(`/api/production-audits/packaging-context/${encodeURIComponent(itemCode)}`, { skipToast: true });
export const createProductionAudit = (data) => api.post(`/api/production-audits`, data);
export const updateProductionAudit = (id: number | string, data) => api.put(`/api/production-audits/${id}`, data);
export const deleteProductionAudit = (id: number | string) => api.delete(`/api/production-audits/${id}`);
export const toggleProductDisclosure = (itemCode, isDisclosed) =>
    api.patch(`/api/production-audits/pending/${encodeURIComponent(itemCode)}/disclosure`, { isDisclosed });
export const getProductionAuditHistory = (id: number | string) => api.get(`/api/production-audits/${id}/history`);
export const getProductionAuditEmailPreview = (id: number | string) => api.get(`/api/production-audits/${id}/email-preview`);
export const sendProductionAuditEmail = (id: number | string, emailRequest) => api.post(`/api/production-audits/${id}/send-email`, emailRequest);
export const exportAuditsExcel = (params: QueryParams) => {
    const queryParams = new URLSearchParams();
    if (params.manufacturerName) queryParams.append('manufacturerName', params.manufacturerName);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.all) queryParams.append('all', 'true');
    return api.get(`/api/production-audits/export?${queryParams.toString()}`, { responseType: 'blob' });
};

// Manufacturer Audit Management
export const getAuditGradeThresholds = () => api.get('/api/audit-templates/grade-thresholds').then(res => res.data);
export const getAuditTemplates = () => api.get('/api/audit-templates').then(res => res.data);
export const getAuditTemplate = (id: number | string) => api.get(`/api/audit-templates/${id}`).then(res => res.data);
export const uploadAuditPhoto = async (file: File) => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post('/api/manufacturer-audits/upload-photo', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const saveAuditTemplate = (data) => api.post('/api/audit-templates', data).then(res => res.data);
export const deleteAuditTemplate = (id: number | string) => api.delete(`/api/audit-templates/${id}`);

export const searchManufacturerAudits = (params: QueryParams) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.manufacturerName) queryParams.append('manufacturerName', params.manufacturerName);
    return api.get(`/api/manufacturer-audits/search?${queryParams.toString()}`).then(res => res.data);
};
export const saveManufacturerAudit = (data) => {
    if (data.id) return api.put(`/api/manufacturer-audits/${data.id}`, data).then(res => res.data);
    return api.post('/api/manufacturer-audits', data).then(res => res.data);
};
export const deleteManufacturerAudit = (id: number | string) => api.delete(`/api/manufacturer-audits/${id}`);
