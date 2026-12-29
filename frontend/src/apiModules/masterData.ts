import api from './core';
import { compressImageToWebP } from '../utils/imageCompressor';
import type { QueryParams } from '../types/query';

// Master Data APIs (Feature 2, 11)
export const getMasterTemplates = () => api.get('/api/admin/master-data/templates', { skipToast: true }).catch(() => ({ data: [] }));
export const saveMasterTemplate = (template) => api.post('/api/admin/master-data/templates', template);
export const getMasterMaterials = (forceRefresh = false) =>
    api.get('/api/admin/master-data/materials', { skipCache: forceRefresh, skipToast: true }).catch(() => ({ data: [] }));
export const getMasterMaterialsSearch = (params: QueryParams = {}) => {
    const queryParams = new URLSearchParams();
    if (params.bomCode) queryParams.append('bomCode', params.bomCode);
    if (params.componentName) queryParams.append('componentName', params.componentName);
    if (params.type) queryParams.append('type', params.type);
    if (params.detailedType) queryParams.append('detailedType', params.detailedType);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    return api.get(`/api/admin/master-data/materials/search?${queryParams.toString()}`, { skipToast: true }).catch(() => ({ data: [] }));
};
export const saveMasterMaterial = (material) => api.post('/api/admin/master-data/materials', material);
export const checkBomCodeExists = (bomCode) => api.get(`/api/admin/master-data/materials/check-bom-code?bomCode=${bomCode}`);
export const generateBomCode = (type) => api.get(`/api/admin/master-data/materials/generate-code${type ? `?type=${encodeURIComponent(type)}` : ''}`);
export const getMasterStickers = () => api.get('/api/admin/master-data/stickers', { skipToast: true }).catch(() => ({ data: [] }));
export const saveMasterSticker = (sticker) => api.post('/api/admin/master-data/stickers', sticker);

// --- Sales Channels (Distribution Channel Management) ---
export const getSalesChannels = (forceRefresh = false) =>
    api.get('/api/admin/master-data/sales-channels', { skipCache: forceRefresh, skipToast: true }).catch(() => ({ data: [] }));
export const getActiveSalesChannels = (forceRefresh = false) =>
    api.get('/api/admin/master-data/sales-channels/active', { skipCache: forceRefresh, skipToast: true }).catch(() => ({ data: [] }));
export const saveSalesChannel = (channel) => api.post('/api/admin/master-data/sales-channels', channel);
export const toggleSalesChannel = (id: number | string) => api.post(`/api/admin/master-data/sales-channels/${id}/toggle`);
export const deleteSalesChannel = (id: number | string) => api.delete(`/api/admin/master-data/sales-channels/${id}`);
export const getChannelSpecialNotes = (channelId: number | string) => api.get(`/api/sales-channels/${channelId}/special-notes`, { skipToast: true }).catch(() => ({ data: { notes: [] } }));

// Master Data Upload (Common)
export const uploadMasterFile = async (file: File, prefix = 'MASTER') => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    formData.append('prefix', prefix);
    return api.post('/api/admin/master-data/upload', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};

// BOM Category APIs (New - Relocated to stable MasterDataController)
export const getActiveBomCategories = (forceRefresh = false) =>
    api.get('/api/admin/master-data/bom-categories/active', { skipCache: forceRefresh });
export const getAllBomCategories = () => api.get('/api/admin/master-data/bom-categories/all');
export const saveBomCategory = (category) => api.post('/api/admin/master-data/bom-categories', category);
export const softDeleteBomCategory = (id: number | string) => api.delete(`/api/admin/master-data/bom-categories/${id}/soft`);
export const hardDeleteBomCategory = (id: number | string) => api.delete(`/api/admin/master-data/bom-categories/${id}/hard`);

// [Batch 2/3] 마스터 공통 스펙 통합 관리 API
export const getMasterCommonSpecs = () =>
    api.get('/api/products/master-common-specs');

export const syncMasterCommonSpecs = (payload) =>
    api.post('/api/products/master-common-specs/sync', payload);

// [Batch 3/3] 국가별 포장공간비율 법규 기준 동적 관리 API
export const getSpaceRatioRules = () =>
    api.get('/api/space-ratio/rules');

export const updateSpaceRatioRule = (id: number | string, payload) =>
    api.put(`/api/space-ratio/rules/${id}`, payload);
