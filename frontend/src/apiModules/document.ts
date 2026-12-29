import api from './core';
import type { QueryParams } from '../types/query';

// [통제문서 및 개정관리(DMS) API - Step 07 & ISO 13485 / ISO 22716]
export const fetchControlledDocuments = (params: QueryParams) =>
    api.get('/api/controlled-documents', { params });

export const fetchControlledDocumentById = (id: number | string) =>
    api.get(`/api/controlled-documents/${id}`).then(res => res.data);

export const fetchControlledDocumentRevisionHistory = (docNo) =>
    api.get(`/api/controlled-documents/history/${encodeURIComponent(docNo)}`).then(res => res.data);

export const fetchControlledDocumentMetrics = () =>
    api.get('/api/controlled-documents/metrics').then(res => res.data);

export const createControlledDocument = (data) =>
    api.post('/api/controlled-documents', data).then(res => res.data);

export const updateControlledDocument = (id: number | string, data) =>
    api.put(`/api/controlled-documents/${id}`, data).then(res => res.data);

export const createControlledDocumentRevision = (id: number | string, data) =>
    api.post(`/api/controlled-documents/${id}/revision`, data).then(res => res.data);

export const updateControlledDocumentStatus = (id: number | string, data) =>
    api.patch(`/api/controlled-documents/${id}/status`, data).then(res => res.data);

export const deleteControlledDocument = (id: number | string) =>
    api.delete(`/api/controlled-documents/${id}`);
