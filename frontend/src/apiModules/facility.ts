import api from './core';

// =========================================================================
// 18. 시설·설비, 교정 및 유지보수, 환경모니터링 API (ISO 13485 §6.3, §6.4, §7.6 / 21 CFR 820.70, 820.72)
// =========================================================================

export const fetchFacilityKpi = () =>
    api.get('/api/facilities/kpi').then(res => res.data);

export const fetchEquipments = () =>
    api.get('/api/facilities/equipments').then(res => res.data);

export const fetchEquipmentById = (id: number | string) =>
    api.get(`/api/facilities/equipments/${id}`).then(res => res.data);

export const createEquipment = (data) =>
    api.post('/api/facilities/equipments', data).then(res => res.data);

export const updateEquipment = (id: number | string, data) =>
    api.put(`/api/facilities/equipments/${id}`, data).then(res => res.data);

export const deleteEquipment = (id: number | string) =>
    api.delete(`/api/facilities/equipments/${id}`).then(res => res.data);

export const fetchCalibrationRecords = () =>
    api.get('/api/facilities/calibrations').then(res => res.data);

export const fetchCalibrationRecordById = (id: number | string) =>
    api.get(`/api/facilities/calibrations/${id}`).then(res => res.data);

export const fetchCalibrationRecordsByEquipment = (equipmentId: number | string) =>
    api.get(`/api/facilities/equipments/${equipmentId}/calibrations`).then(res => res.data);

export const createCalibrationRecord = (data) =>
    api.post('/api/facilities/calibrations', data).then(res => res.data);

export const updateCalibrationRecord = (id: number | string, data) =>
    api.put(`/api/facilities/calibrations/${id}`, data).then(res => res.data);

export const deleteCalibrationRecord = (id: number | string) =>
    api.delete(`/api/facilities/calibrations/${id}`).then(res => res.data);

export const fetchMaintenanceRecords = () =>
    api.get('/api/facilities/maintenances').then(res => res.data);

export const fetchMaintenanceRecordById = (id: number | string) =>
    api.get(`/api/facilities/maintenances/${id}`).then(res => res.data);

export const fetchMaintenanceRecordsByEquipment = (equipmentId: number | string) =>
    api.get(`/api/facilities/equipments/${equipmentId}/maintenances`).then(res => res.data);

export const createMaintenanceRecord = (data) =>
    api.post('/api/facilities/maintenances', data).then(res => res.data);

export const updateMaintenanceRecord = (id: number | string, data) =>
    api.put(`/api/facilities/maintenances/${id}`, data).then(res => res.data);

export const deleteMaintenanceRecord = (id: number | string) =>
    api.delete(`/api/facilities/maintenances/${id}`).then(res => res.data);

export const fetchEnvironmentalMonitorings = (area) =>
    api.get('/api/facilities/environments', { params: area ? { area } : {} }).then(res => res.data);

export const fetchEnvironmentalMonitoringById = (id: number | string) =>
    api.get(`/api/facilities/environments/${id}`).then(res => res.data);

export const createEnvironmentalMonitoring = (data) =>
    api.post('/api/facilities/environments', data).then(res => res.data);

export const updateEnvironmentalMonitoring = (id: number | string, data) =>
    api.put(`/api/facilities/environments/${id}`, data).then(res => res.data);

export const deleteEnvironmentalMonitoring = (id: number | string) =>
    api.delete(`/api/facilities/environments/${id}`).then(res => res.data);
