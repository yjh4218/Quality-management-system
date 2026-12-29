import api from './core';
import type { QueryParams } from '../types/query';

// =========================================================================
// [Step 13] 외부연계 및 양방향 추적성 관리 API (Traceability)
// ISO 13485:2016 §7.5.8 / ISO 22716:2007 §8.3 / DEC-02
// =========================================================================

export const fetchTraceabilityKpis = () =>
    api.get('/api/traceability/kpis').then(res => res.data);

export const fetchTraceabilityBatches = (params: QueryParams = {}) =>
    api.get('/api/traceability/batches', { params }).then(res => res.data);

export const fetchTraceabilityBatchById = (id: number | string) =>
    api.get(`/api/traceability/batches/${id}`).then(res => res.data);

export const fetchTraceabilityBatchByNumber = (batchNumber) =>
    api.get(`/api/traceability/batches/number/${encodeURIComponent(batchNumber)}`).then(res => res.data);

export const createTraceabilityBatch = (data) =>
    api.post('/api/traceability/batches', data).then(res => res.data);

export const updateTraceabilityBatch = (id: number | string, data) =>
    api.put(`/api/traceability/batches/${id}`, data).then(res => res.data);

export const deleteTraceabilityBatch = (id: number | string) =>
    api.delete(`/api/traceability/batches/${id}`);

export const fetchTraceabilityLinks = (batchNumber) =>
    api.get('/api/traceability/links', { params: { batchNumber } }).then(res => res.data);

export const createTraceabilityLink = (data) =>
    api.post('/api/traceability/links', data).then(res => res.data);

export const deleteTraceabilityLink = (id: number | string) =>
    api.delete(`/api/traceability/links/${id}`);

export const fetchBidirectionalTraceability = (batchNumber, direction = 'BOTH') =>
    api.get('/api/traceability/matrix', { params: { batchNumber, direction } }).then(res => res.data);

export const fetchExternalIntegrationLogs = (params: QueryParams = {}) =>
    api.get('/api/traceability/integrations', { params }).then(res => res.data);

export const createExternalIntegrationLog = (data) =>
    api.post('/api/traceability/integrations', data).then(res => res.data);

export const reconcileIntegrationLog = (id: number | string, data) =>
    api.post(`/api/traceability/integrations/${id}/reconcile`, data).then(res => res.data);

export const fetchBarcodeRecords = (params: QueryParams = {}) =>
    api.get('/api/traceability/barcodes', { params }).then(res => res.data);

export const issueBarcodeRecord = (data) =>
    api.post('/api/traceability/barcodes', data).then(res => res.data);

export const incrementBarcodePrint = (id: number | string) =>
    api.post(`/api/traceability/barcodes/${id}/print`).then(res => res.data);
