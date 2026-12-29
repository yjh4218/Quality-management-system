import api from './core';
import { compressImageToWebP } from '../utils/imageCompressor';
import { RECIPIENT_HEADER } from '../utils/recipientConfirm';
import type { QueryParams } from '../types/query';

// Product APIs
export const getProducts = () => api.get('/api/products');
export const createProduct = (product) => api.post('/api/products', product);
export const updateProduct = (id: number | string, product) => api.put(`/api/products/${id}`, product);
export const getProductById = (id: number | string) => api.get(`/api/products/${id}`);
export const getSharedManufacturers = (id: number | string) => api.get(`/api/products/${id}/shared-manufacturers`);
export const uploadFile = async (file: File, productName = '') => {
    const processedFile = await compressImageToWebP(file);
    const formData = new FormData();
    formData.append('file', processedFile);
    return api.post(`/api/products/upload?productName=${encodeURIComponent(productName)}`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const uploadIngredients = (file: File) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post('/api/products/upload-ingredients', formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const getProductHistory = (id: number | string) => api.get(`/api/products/${id}/history`, { skipToast: true }).catch(() => ({ data: [] }));
export const deleteProduct = (id: number | string) => api.delete(`/api/products/${id}`);
export const restoreProduct = (id: number | string) => api.post(`/api/products/${id}/restore`);
export const restoreDeletedClaim = (id: number | string) => api.post(`/api/claims/${id}/restore`);
export const getActiveMailTemplates = (category) => api.get(`/api/mail-templates/active${category ? `?category=${category}` : ''}`);
export const getClaimEmailPreview = (id: number | string, templateCode) => api.get(`/api/claims/${id}/email-preview?templateCode=${templateCode}`);
export const sendClaimEmail = (id: number | string, emailForm, confirmation) => api.post(`/api/claims/${id}/send-email`, emailForm,
    confirmation ? { headers: { [RECIPIENT_HEADER]: confirmation } } : undefined);
/** 저장 전에 수신자를 확인한다. 확인한 값은 응답의 config.headers 에 남는다. */
export const checkClaimRecipients = (id: number | string, toEmail) =>
    api.post(`/api/claims/${id}/recipient-check`, { toEmail }, /** @type {any} */ ({ skipToast: true }));
export const classifyRecipients = (manufacturers, emails) =>
    api.post('/api/mail-recipients/classify', { manufacturers, emails },
        /** @type {any} */ ({ skipToast: true, skipLoading: true, skipBugReport: true }));
export const hardDeleteProduct = (id: number | string) => api.delete(`/api/products/${id}/hard`);
export const checkDuplicateItemCode = (itemCode) => api.get(`/api/products/check-duplicate/${itemCode}`);
export const loadMasterProduct = (itemCode) => api.get(`/api/products/master/${itemCode}`, { skipToast: true }).catch(() => ({ data: null }));
export const getProductByItemCode = loadMasterProduct;
export const searchProducts = (params: QueryParams) => {
    const queryParams = new URLSearchParams();
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.englishProductName) queryParams.append('englishProductName', params.englishProductName);
    if (params.brand) queryParams.append('brand', params.brand);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.ingredients) queryParams.append('ingredients', params.ingredients);
    if (params.isMaster !== undefined) queryParams.append('isMaster', params.isMaster);
    if (params.channelNames && params.channelNames.length > 0) {
        params.channelNames.forEach(ch => queryParams.append('channelNames', ch));
    }
    if (params.page !== undefined) queryParams.append('page', params.page);
    if (params.size !== undefined) queryParams.append('size', params.size);
    return api.get(`/api/products/search?${queryParams.toString()}`);
};
export const exportProductsExcel = (params: QueryParams) => {
    const queryParams = new URLSearchParams();
    if (params.itemCode) queryParams.append('itemCode', params.itemCode);
    if (params.productName) queryParams.append('productName', params.productName);
    if (params.englishProductName) queryParams.append('englishProductName', params.englishProductName);
    if (params.brand) queryParams.append('brand', params.brand);
    if (params.manufacturer) queryParams.append('manufacturer', params.manufacturer);
    if (params.ingredients) queryParams.append('ingredients', params.ingredients);
    return api.get(`/api/products/export?${queryParams.toString()}`, { responseType: 'blob' });
};
export const scanComplianceIngredients = (payload) => api.post('/api/compliance/scan', payload);
export const evaluateIngredientPrecautions = (payload, config = { skipToast: true }) => api.post('/api/compliance/evaluate-precautions', payload, config);
export const downloadIngredientTemplate = () => api.get('/api/products/ingredient-template', { responseType: 'blob' });

// Packaging Spec APIs
export const getPackagingSpecs = (productId: number | string) => api.get(`/api/packaging-specs/product/${productId}`);
export const getFullPackagingSpec = (productId: number | string) => api.get(`/api/packaging-specs/full/product/${productId}`);
export const saveFullPackagingSpec = (dto) => api.post('/api/packaging-specs/save-full', dto);
export const getProductInfoByItemCode = (itemCode) => api.get(`/api/packaging-specs/product-info/${itemCode}`);
export const createPackagingSpec = (productId: number | string) => api.post(`/api/packaging-specs/product/${productId}`);
export const savePackagingSpec = (spec) => api.post('/api/packaging-specs', spec); // This might be used for updates
export const copyMasterPackagingSpec = (productId: number | string, masterProductId: number | string) =>
    api.post(`/api/packaging-specs/copy-master?productId=${productId}&masterProductId=${masterProductId}`);
export const downloadPackagingSpecExcel = (productId: number | string) => api.get(`/api/packaging-specs/export-excel/${productId}`, {
    responseType: 'blob',
    headers: {
        'Accept': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet, application/octet-stream'
    }
});
export const downloadPackagingSpecPdf = (productId: number | string) => api.get(`/api/packaging-specs/export-pdf/${productId}`, {
    responseType: 'blob',
    headers: {
        'Accept': 'application/pdf, application/octet-stream'
    }
});
export const getPackagingMethodImages = (specId: number | string) => api.get(`/api/packaging-specs/${specId}/method-images`);
export const copyPackagingMethodImagesFromProduct = (targetSpecId: number | string, sourceItemCode) =>
    api.post(`/api/packaging-specs/${targetSpecId}/method-images/copy-from-product/${encodeURIComponent(sourceItemCode)}`);
export const aggregateBomByComponents = (components) =>
    api.post('/api/packaging-specs/components/aggregate-bom', components);
export const uploadPackagingSpec3DSnapshot = (specId: number | string, mode, imageBase64, viewConfig = null) =>
    api.post(`/api/packaging-specs/${specId}/3d-snapshot`, { mode, imageBase64, viewConfig });
export const uploadPackagingSpecLabelImage = (specId: number | string, labelType, file: File) => {
    const formData = new FormData();
    formData.append('labelType', labelType);
    formData.append('file', file);
    return api.post(`/api/packaging-specs/${specId}/label-image`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
    });
};
export const getProductBomSummaries = (params: QueryParams = {}) => {
    const query = new URLSearchParams();
    if (params.productId) query.append('productId', params.productId);
    if (params.itemCode) query.append('itemCode', params.itemCode);
    if (params.keyword) query.append('keyword', params.keyword);
    if (params.bomType) query.append('bomType', params.bomType);
    if (params.latestOnly !== undefined) query.append('latestOnly', params.latestOnly);
    const qs = query.toString();
    return api.get(`/api/packaging-specs/product-bom-summary${qs ? `?${qs}` : ''}`);
};


export const checkProductSpaceRatio = (productId: number | string) => {
    return api.post(`/api/products/${productId}/space-ratio-check`, {}, { skipToast: true }).catch(() => ({ data: null }));
};

/**
 * 독립 계산기 API
 */
export const calculateSpaceRatio = (params: QueryParams) => {
    return api.post(`/api/space-ratio/calculator`, params);
};

/**
 * 이력 로그 조회 API
 */
export const getSpaceRatioLogs = (page = 0, size = 20) => {
    return api.get(`/api/space-ratio/logs?page=${page}&size=${size}`);
};
