import api from './core';

// [동적 화면 빌더 API]
export const fetchDynamicScreens = (config = {}) =>
    api.get('/api/dynamic/screens', { skipToast: true, silentAuthCheck: true, ...config });

export const createDynamicScreen = (data) =>
    api.post('/api/dynamic/screens', data);

export const updateDynamicScreen = (id: number | string, data) =>
    api.put(`/api/dynamic/screens/${id}`, data);

export const fetchDynamicSearchCatalogs = () =>
    api.get('/api/dynamic/screens/catalogs');

export const fetchDynamicMasterDataSources = () =>
    api.get('/api/dynamic/screens/data-sources');

export const fetchDynamicMenusTree = (config = {}) =>
    api.get('/api/dynamic/menus/tree', { skipToast: true, silentAuthCheck: true, ...config });

export const createDynamicMenu = (data) =>
    api.post('/api/dynamic/menus', data);

export const updateDynamicMenu = (id: number | string, data) =>
    api.put(`/api/dynamic/menus/${id}`, data);

export const deleteDynamicMenu = (id: number | string) =>
    api.delete(`/api/dynamic/menus/${id}`);

export const fetchScreenMenuMappings = () =>
    api.get('/api/dynamic/menus/screens');

export const linkScreenToMenu = (screenId: number | string, data) =>
    api.put(`/api/dynamic/menus/screens/${screenId}/link`, data);

export const batchReorderDynamicMenus = (items) =>
    api.put('/api/dynamic/menus/batch-reorder', items);
