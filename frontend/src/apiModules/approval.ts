import api from './core';
import type { QueryParams } from '../types/query';
import { swrCache } from '../utils/swrCache';

// ════════════════════════════════════════════════════════════════
// 📋 전자결재 (Approval) & 부서/역할 관리 API
// ════════════════════════════════════════════════════════════════

// 1. 부서 및 부서 역할 관리 API
export const fetchActiveDepartments = (companyName) =>
    api.get('/api/departments', { params: { companyName }, skipToast: true });

export const fetchCompanyUsersForApproval = (keyword, companyName) =>
    api.get('/api/departments/users', { params: { keyword, companyName }, skipToast: true });

export const fetchAdminDepartments = (companyName, activeOnly = false) =>
    api.get('/api/admin/departments', { params: { companyName, activeOnly } });

export const fetchAdminDepartment = (id: number | string) =>
    api.get(`/api/admin/departments/${id}`);

export const saveDepartment = (data) =>
    data.id ? api.put(`/api/admin/departments/${data.id}`, data) : api.post('/api/admin/departments', data);

export const deleteDepartment = (id: number | string) =>
    api.delete(`/api/admin/departments/${id}`);

export const assignDepartmentRole = (deptId: number | string, data) =>
    api.post(`/api/admin/departments/${deptId}/roles`, data);

export const removeDepartmentRole = (deptId: number | string, roleCode) =>
    api.delete(`/api/admin/departments/${deptId}/roles/${roleCode}`);

export const fetchDepartmentRoleHistory = (deptId: number | string) =>
    api.get(`/api/admin/departments/${deptId}/roles`);

export const initBatchDepartments = (companyName) =>
    api.post('/api/admin/departments/batch-init', null, { params: companyName ? { companyName } : {} });

// 2. 결재 문서유형 & 템플릿 & 알림규칙 관리 API
export const fetchApprovalDocTypes = (activeOnly = false) =>
    api.get(activeOnly ? '/api/approval-doc-types' : '/api/admin/approval-doc-types');

export const saveApprovalDocType = (data) => {
    swrCache.invalidateByPrefix('/api/approval-doc-types');
    swrCache.invalidateByPrefix('/api/admin/approval-doc-types');
    return data.id ? api.put(`/api/admin/approval-doc-types/${data.id}`, data) : api.post('/api/admin/approval-doc-types', data);
};

export const fetchApprovalTemplate = (docTypeCode) =>
    api.get(`/api/approval-templates/${docTypeCode}`);

export const fetchDivisionHead = () =>
    api.get('/api/approvals/division-head');

export const fetchAdminApprovalTemplateByDocTypeId = (docTypeId: number | string) =>
    api.get(`/api/admin/approval-templates/${docTypeId}`);

export const fetchApprovalTemplateHistory = (docTypeId: number | string) =>
    api.get(`/api/admin/approval-templates/${docTypeId}/history`);

export const saveApprovalTemplate = (data) =>
    api.post('/api/admin/approval-templates', data);

export const fetchNotificationRules = () =>
    api.get('/api/admin/notification-rules');

export const updateNotificationRule = (id: number | string, isActive) =>
    api.put(`/api/admin/notification-rules/${id}`, { isActive });

// 3. 결재 상신 및 문서 처리 API
export const submitApproval = (data) =>
    api.post('/api/approvals', data);

export const fetchApprovalInbox = (tab = 'PENDING', page = 0, size = 20, extraParams: QueryParams = {}) => {
    const params: QueryParams = { tab, page, size };
    if (extraParams?.startDate) params.startDate = extraParams.startDate;
    if (extraParams?.endDate) params.endDate = extraParams.endDate;
    return api.get('/api/approvals', { params });
};

export const fetchApprovalDocumentDetail = (id: number | string) =>
    api.get(`/api/approvals/${id}`);

export const approveApprovalDocument = (id: number | string, comment) =>
    api.post(`/api/approvals/${id}/approve`, { comment });

export const rejectApprovalDocument = (id: number | string, comment) =>
    api.post(`/api/approvals/${id}/reject`, { comment });

export const recallApprovalDocument = (id: number | string) =>
    api.post(`/api/approvals/${id}/recall`);

export const resubmitApprovalDocument = (id: number | string, data) =>
    api.post(`/api/approvals/${id}/resubmit`, data);

export const addAdhocApprover = (id: number | string, userId: number | string, stepType = 'APPROVAL') =>
    api.post(`/api/approvals/${id}/adhoc-approver`, { userId, stepType });

export const fetchApprovalStatusBySource = (docTypeCode, sourceRecordId: number | string) =>
    api.get('/api/approvals/status-by-source', { params: { docTypeCode, sourceRecordId }, skipToast: true });

export const markApprovalDocumentAsRead = (id: number | string) =>
    api.post(`/api/approvals/${id}/read`, null, { skipToast: true });

export const markApprovalDocumentsAsReadBatch = (documentIds) =>
    api.post('/api/approvals/read-batch', { documentIds }, { skipToast: true });

export const markAllApprovalDocumentsAsRead = (boxType) =>
    api.post('/api/approvals/read-all', null, { params: { boxType }, skipToast: true });

export const fetchApprovalUnreadCounts = () =>
    api.get('/api/approvals/unread-counts', { skipToast: true, skipBugReport: true });
