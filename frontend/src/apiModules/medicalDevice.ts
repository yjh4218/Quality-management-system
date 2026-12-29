import api from './core';
import type { QueryParams } from '../types/query';

// [의료기기 품목 마스터 API - Step 06 & ISO 13485]
export const fetchMedicalDevices = (params: QueryParams) =>
    api.get('/api/medical-devices', { params });

export const fetchMedicalDeviceById = (id: number | string) =>
    api.get(`/api/medical-devices/${id}`).then(res => res.data);

export const checkMedicalDeviceDuplicate = (itemCode) =>
    api.get(`/api/medical-devices/check-duplicate/${encodeURIComponent(itemCode)}`).then(res => res.data);

export const fetchMedicalDeviceMetrics = () =>
    api.get('/api/medical-devices/metrics').then(res => res.data);

export const createMedicalDevice = (data) =>
    api.post('/api/medical-devices', data).then(res => res.data);

export const updateMedicalDevice = (id: number | string, data) =>
    api.put(`/api/medical-devices/${id}`, data).then(res => res.data);

export const deleteMedicalDevice = (id: number | string) =>
    api.delete(`/api/medical-devices/${id}`).then(res => res.data);
