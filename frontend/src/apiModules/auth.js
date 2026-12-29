import api from './core';
import { swrCache } from '../utils/swrCache';

export const getDashboard = () =>
    api.get('/api/dashboard').then(res => res.data);

export const getDashboardStats = () =>
    api.get('/api/dashboard/stats').then(res => res.data);

// Auth
export const logout = () => {
    swrCache.invalidateByPrefix('/api/auth/me');
    return api.post('/api/auth/logout');
};
export const login = (username, password) => {
    const params = new URLSearchParams();
    params.append('username', username);
    params.append('password', password);
    return api.post('/api/auth/login', params, {
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
    });
};
export const getCurrentUser = (config = {}) => api.get('/api/auth/me', config);
export const checkUsername = (username) => api.post('/api/auth/check-username', { username });
export const verifySignupCompany = (payload) => api.post('/api/auth/verify-company', payload);
export const registerUser = (userData) => api.post('/api/auth/register', userData);
export const verifyEmail = (token) => api.get(`/api/auth/verify-email?token=${encodeURIComponent(token)}`);
export const changePassword = (data) => api.post('/api/auth/change-password', data);

// Password Reset Verification (2-Way 인증 및 신규 비밀번호 직접 재설정)
export const checkUserForPasswordReset = (username) => api.post('/api/auth/password-reset/check-user', { username });
export const sendPasswordResetCode = (username, method) => api.post('/api/auth/password-reset/send-code', { username, method });
export const verifyPasswordResetCode = (username, code) => api.post('/api/auth/password-reset/verify-code', { username, code });
export const confirmPasswordReset = (username, resetToken, newPassword) => api.post('/api/auth/password-reset/confirm', { username, resetToken, newPassword });
export const requestPasswordResetLink = (username, name, email) => api.post('/api/auth/password-reset/request-link', { username, name, email });
export const confirmPasswordResetByLink = (token, newPassword) => api.post('/api/auth/password-reset/token-confirm', { token, newPassword });

// System Settings
