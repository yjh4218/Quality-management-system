import api from './core';

export const getSystemSettings = (forceRefresh = false) =>
    api.get('/api/system-settings', { skipCache: forceRefresh }).then(res => res.data);
export const saveSystemSettings = (settings) =>
    api.post('/api/system-settings', settings).then(res => res.data);
export const testSendEmail = (targetEmail) =>
    api.post('/api/system-settings/test-email', { targetEmail });

// Admin APIs
export const getUsers = (params = {}) => {
    const queryParams = new URLSearchParams();
    if (params.name) queryParams.append('name', params.name);
    if (params.companyName) queryParams.append('companyName', params.companyName);
    if (params.department) queryParams.append('department', params.department);
    if (params.role) queryParams.append('role', params.role);
    return api.get(`/api/admin/users?${queryParams.toString()}`);
};

// Role Management APIs
export const getRoles = (forceRefresh = false) =>
    api.get('/api/admin/roles', { skipCache: forceRefresh });
export const createRole = (data) => api.post('/api/admin/roles', data);
export const updateRole = (id, data) => api.put(`/api/admin/roles/${id}`, data);
export const deleteRole = (id) => api.delete(`/api/admin/roles/${id}`);
export const getRoleLogs = (id) => api.get(`/api/admin/roles/${id}/logs`);

export const approveUser = (id) => api.post(`/api/admin/users/${id}/approve`);
export const toggleUserStatus = (id) => api.post(`/api/admin/users/${id}/toggle-status`);
export const updateUserRole = (id, role, overrides) => api.put(`/api/admin/users/${id}/role`, { role, overrides }, /** @type {any} */ ({ skipToast: true }));
export const getUserPermissions = (id) => api.get(`/api/admin/users/${id}/permissions`);
export const saveUserPermissions = (id, items, reason) => api.put(`/api/admin/users/${id}/permissions`, { items, reason });
export const updateUserDepartment = (id, department) => api.put(`/api/admin/users/${id}/department`, { department });
export const adminResendVerification = (id) => api.post(`/api/admin/users/${id}/resend-verification`);
export const adminVerifyEmailManual = (id) => api.post(`/api/admin/users/${id}/verify-email-manual`);
export const resendVerificationEmail = (username) => api.post('/api/auth/resend-verification', { username });
export const unlockUser = (id) => api.put(`/api/admin/users/${id}/unlock`, {});
export const resetUserPassword = (id, payloadOrPassword) => {
    const body = typeof payloadOrPassword === 'string'
        ? { mode: 'MANUAL', newPassword: payloadOrPassword, bypassPolicy: true }
        : payloadOrPassword;
    return api.put(`/api/auth/reset-password/${id}`, body);
};

// Quality & WMS
