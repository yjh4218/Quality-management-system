import api from './core';
import { compressImageToWebP } from '../utils/imageCompressor';
import type { QueryParams } from '../types/query';

// Claim APIs
export const getClaims = (params: QueryParams = {}, config = {}) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.country) queryParams.append('country', params.country);
    if (params.qualityStatus) queryParams.append('qualityStatus', params.qualityStatus);
    if (params.claimNumber) queryParams.append('claimNumber', params.claimNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.sharedWithManufacturer !== undefined && params.sharedWithManufacturer !== '') {
        queryParams.append('sharedWithManufacturer', params.sharedWithManufacturer);
    }
    return api.get(`/api/claims?${queryParams.toString()}`, config);
};
export const getClaimsPaged = (params: QueryParams = {}, page = 0, size = 50, config = {}) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.country) queryParams.append('country', params.country);
    if (params.qualityStatus) queryParams.append('qualityStatus', params.qualityStatus);
    if (params.claimNumber) queryParams.append('claimNumber', params.claimNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.sharedWithManufacturer !== undefined && params.sharedWithManufacturer !== '') {
        queryParams.append('sharedWithManufacturer', params.sharedWithManufacturer);
    }
    if (params.isCriticalClaim !== undefined && params.isCriticalClaim !== '') {
        queryParams.append('isCriticalClaim', params.isCriticalClaim);
    }
    if (params.consumerReplyNeeded) queryParams.append('consumerReplyNeeded', params.consumerReplyNeeded);
    queryParams.append('page', page as unknown as string);
    queryParams.append('size', size as unknown as string);
    return api.get(`/api/claims/paged?${queryParams.toString()}`, config);
};
export const getDebugStatus = () => api.get('/api/claims/stats/status');
export const getClaimDashboard = (params: QueryParams = {}, config = {}) => {
    let url = '/api/claims/dashboard';
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);

    const qStr = queryParams.toString();
    if (qStr) url += '?' + qStr;

    return api.get(url, config);
};

export const getClaimById = (id: number | string, fromEmail = false) => api.get(`/api/claims/${id}${fromEmail ? '?fromEmail=true' : ''}`);
export const createClaim = (claim) => api.post('/api/claims', claim);
export const updateClaim = (id: number | string, data) => api.put(`/api/claims/${id}`, data);
export const deleteClaim = (id: number | string) => api.delete(`/api/claims/${id}`);
export const reRequestCriticalCapa = (id: number | string, reason) => api.post(`/api/claims/${id}/re-request`, { reason }).then(res => res.data);
export const uploadClaimResponse = (id: number | string, file: File, productName) => {
    const formData = new FormData();
    formData.append('file', file);
    if (productName) formData.append('productName', productName);
    return api.post(`/api/claims/${id}/upload-response`, formData, { headers: { 'Content-Type': 'multipart/form-data' } });
};
export const uploadClaimPhoto = async (file: File) => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post(`/api/claims/upload-photo`, formData, { headers: { 'Content-Type': 'multipart/form-data' } });
};
export const exportClaimsExcel = (params: QueryParams) => {
    const queryParams = new URLSearchParams();
    if (params.startDate) queryParams.append('startDate', params.startDate);
    if (params.endDate) queryParams.append('endDate', params.endDate);
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.lotNumber) queryParams.append('lotNumber', params.lotNumber);
    if (params.country) queryParams.append('country', params.country);
    if (params.qualityStatus) queryParams.append('qualityStatus', params.qualityStatus);
    if (params.claimNumber) queryParams.append('claimNumber', params.claimNumber);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.sharedWithManufacturer !== undefined && params.sharedWithManufacturer !== '') {
        queryParams.append('sharedWithManufacturer', params.sharedWithManufacturer);
    }
    if (params.isCriticalClaim !== undefined && params.isCriticalClaim !== '') {
        queryParams.append('isCriticalClaim', params.isCriticalClaim);
    }
    if (params.consumerReplyNeeded) queryParams.append('consumerReplyNeeded', params.consumerReplyNeeded);
    return api.get(`/api/claims/export?${queryParams.toString()}`, { responseType: 'blob' });
};
export const getClaimDashboardStats = (startDate, endDate, itemCode, productName, manufacturer) => {
    const params = new URLSearchParams();
    if (startDate) params.append('startDate', startDate);
    if (endDate) params.append('endDate', endDate);
    if (itemCode) params.append('itemCode', itemCode);
    if (productName) params.append('productName', productName);
    if (manufacturer) params.append('manufacturer', manufacturer);
    return api.get(`/api/claims/dashboard?${params.toString()}`);
};

export const getClaimHistory = (id: number | string) => api.get(`/api/claims/${id}/history`);
