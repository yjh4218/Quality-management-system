import { swrCache } from '../utils/swrCache';
import api from './core';

export const clearMasterDataCache = () => {
    swrCache.invalidateAll();
};

// Manufacturer APIs
export const getManufacturers = (forceRefresh = false) =>
    api.get('/api/manufacturers', { skipCache: forceRefresh });
export const createManufacturer = (m) => api.post('/api/manufacturers', m);
export const updateManufacturer = (id, m) => api.put(`/api/manufacturers/${id}`, m);
export const deleteManufacturer = (id) => api.delete(`/api/manufacturers/${id}`);
export const restoreManufacturer = (id) => api.post(`/api/manufacturers/${id}/restore`);
export const hardDeleteManufacturer = (id) => api.delete(`/api/manufacturers/${id}/hard`);
export const getCompanyDepartmentsAndEmails = (companyName) => api.get('/api/manufacturers/departments', { params: { companyName } });
export const getManufacturerScorecard = (id) => api.get(`/api/manufacturers/${id}/scorecard`);

// Brand APIs
export const getBrands = (forceRefresh = false) =>
    api.get('/api/brands', { skipCache: forceRefresh });
export const createBrand = (brand) => api.post('/api/brands', brand);
export const updateBrand = (id, brand) => api.put(`/api/brands/${id}`, brand);
export const deleteBrand = (id) => api.delete(`/api/brands/${id}`);
