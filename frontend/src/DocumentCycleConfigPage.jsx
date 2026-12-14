/**
 * @fileoverview 기본 필수 품질서류 4종(MSDS, 제조공정도, 제품표준서, 안정성테스트보고서)의 정기 갱신 주기·사전 D-Day 알림 설정 및 커스텀 서류 종류를 관리하는 페이지 컴포넌트입니다.
 * @description
 * - 주요 역할 및 워크플로우: 좌측 카드에서 기본 필수서류별 자동 갱신 주기(`periodMonths`)와 사전 자동독촉 D-Day(`reminderDDay`)를 설정·저장하고, 우측 카드에서 커스텀 추가 품질서류 유형 등록 및 활성/비활성 상태를 관리합니다.
 * - 날짜 범위 정책: 날짜 범위 필터 미사용(none — 서류 갱신 주기 및 D-Day 규칙 설정 화면).
 * - MDI 및 권한 정책: `useEffect`에서 `window.__QMS_ACTIVE_PAGE__`를 설정하여 버그 리포트/활성 화면 식별을 지원하며, `onBack` 콜백으로 서류 관리 대시보드로 복귀합니다.
 * - 스타일링 정책: Tailwind CSS 미사용 — MUI(`@mui/material`) `sx` prop 및 인라인 `style` 전용으로 구성되어 있습니다.
 * @api
 * - `api.get('/api/document-requests/cycle-configs')` : 기본 필수서류 갱신 주기 및 D-Day 알림 설정 조회
 * - `api.post('/api/document-requests/cycle-configs')` : 기본 필수서류 갱신 주기 및 D-Day 알림 설정 저장
 * - `api.get('/api/document-requests/custom-types')` : 커스텀 추가서류 유형 목록 조회
 * - `api.post('/api/document-requests/custom-types')` : 신규 커스텀 서류 유형 등록 및 배포
 * - `api.put('/api/document-requests/custom-types/{id}')` : 커스텀 서류 유형 활성/비활성 상태 변경
 * @related
 * - 연관 페이지: `DocumentRequestManagementPage`, `DocumentTypeConfigPage`
 * - UI 라이브러리: `@mui/material` (`Box`, `Button`, `TextField`, `Select`, `MenuItem`, `FormControl`, `InputLabel`, `Typography`, `Card`, `CardContent`, `Divider`, `Switch`, `FormControlLabel`)
 * @compliance ISO 22716(화장품 GMP), ISO 13485 및 식약처(MFDS) 기준 MSDS·제품표준서·제조공정도·안정성테스트보고서 최신성 유지 및 자동 독촉 기준을 지원합니다.
 */
import React, { useState, useEffect } from 'react';
import api from './api';
import { toast } from 'react-toastify';
import { Box, Button, TextField, Select, MenuItem, FormControl, InputLabel, Typography, Card, CardContent, Divider, Switch, FormControlLabel } from '@mui/material';

export default function DocumentCycleConfigPage({ user, onBack }) {
    // 데이터 조회 및 주기 설정 저장 진행 상태
    const [loading, setLoading] = useState(false);
    const [saving, setSaving] = useState(false);

    // 기본 4종 서류 주기 설정
    const [cycleConfigs, setCycleConfigs] = useState({
        MSDS: { periodMonths: 12, reminderDDay: 14 },
        MANUFACTURING_PROCESS_CHART: { periodMonths: 0, reminderDDay: 14 },
        PRODUCT_STANDARD: { periodMonths: 0, reminderDDay: 14 },
        STABILITY_TEST: { periodMonths: 0, reminderDDay: 14 },
        COA: { periodMonths: 1, reminderDDay: 7 }
    });

    // 커스텀 서류 목록
    const [customTypes, setCustomTypes] = useState([]);

    // 커스텀 추가 서류 추가 폼 상태
    const [name, setName] = useState('');
    const [scope, setScope] = useState('PRODUCT');
    const [recurrenceType, setRecurrenceType] = useState('ONE_TIME');
    const [periodMonths, setPeriodMonths] = useState(12);

    /**
     * 초기 마운트 시 활성 페이지 식별자를 설정하고 기본 서류 주기 설정과 커스텀 서류 목록을 로드합니다.
     */
    useEffect(() => {
        window.__QMS_ACTIVE_PAGE__ = '⚙️ 품질서류 갱신 주기 및 종류 설정';
        fetchConfigs();
        fetchCustomTypes();
    }, []);

    /**
     * 서버에서 기본 필수서류 4종 및 COA의 갱신 주기·사전 D-Day 알림 설정을 조회합니다.
     * @returns {Promise<void>}
     */
    const fetchConfigs = async () => {
        // 1. 로딩 상태 활성화 및 설정 조회 API 호출
        setLoading(true);
        try {
            const res = await api.get('/api/document-requests/cycle-configs');
            // 2. 문자열 JSON 또는 객체 응답을 파싱하여 기본 설정에 병합
            if (res.data) {
                const parsed = typeof res.data === 'string' ? JSON.parse(res.data) : res.data;
                setCycleConfigs(prev => ({ ...prev, ...parsed }));
            }
        } catch (err) {
            console.error("서류 주기 설정 로드 실패:", err);
            toast.error("서류 주기 설정 데이터를 불러오지 못했습니다.");
        } finally {
            // 3. 로딩 상태 해제
            setLoading(false);
        }
    };

    /**
     * 등록된 커스텀 추가 품질서류 목록을 조회합니다.
     * @returns {Promise<void>}
     */
    const fetchCustomTypes = async () => {
        try {
            // 1. 커스텀 서류 유형 목록 조회 및 상태 반영
            const res = await api.get('/api/document-requests/custom-types');
            setCustomTypes(res.data || []);
        } catch (err) {
            console.error("커스텀 추가서류 목록 로드 실패:", err);
        }
    };

    /**
     * 특정 기본 필수서류 유형의 갱신 주기(`periodMonths`) 또는 사전 알림(`reminderDDay`) 값을 변경합니다.
     * @param {string} docType - 서류 유형 키 (MSDS, PRODUCT_STANDARD 등)
     * @param {'periodMonths'|'reminderDDay'} field - 변경할 설정 필드명
     * @param {string|number} value - 선택된 정수 값
     */
    const handleCycleChange = (docType, field, value) => {
        setCycleConfigs(prev => ({
            ...prev,
            [docType]: {
                ...prev[docType],
                [field]: parseInt(value, 10)
            }
        }));
    };

    /**
     * 변경된 기본 필수서류 갱신 주기 및 D-Day 알림 규칙을 서버에 저장합니다.
     * @returns {Promise<void>}
     */
    const handleSaveCycleConfigs = async () => {
        // 1. 저장 상태 활성화 및 직렬화된 설정 JSON 전송
        setSaving(true);
        try {
            await api.post('/api/document-requests/cycle-configs', JSON.stringify(cycleConfigs));
            // 2. 저장 완료 알림 표시
            toast.success("기본 필수서류 갱신 주기 및 D-Day 알림 설정이 저장되었습니다.");
        } catch (err) {
            console.error("설정 저장 실패:", err);
            toast.error("설정 저장 중 오류가 발생했습니다.");
        } finally {
            // 3. 저장 상태 해제
            setSaving(false);
        }
    };

    /**
     * 신규 커스텀 서류 유형을 검증 후 등록·전체 배포하고 목록을 갱신합니다.
     * @param {React.FormEvent<HTMLFormElement>} e - 폼 제출 이벤트
     * @returns {Promise<void>}
     */
    const handleCreateCustomType = async (e) => {
        // 1. 기본 폼 제출 차단 및 서류명 공백 검증
        e.preventDefault();
        if (!name.trim()) {
            toast.error("서류 종류명을 입력해 주십시오.");
            return;
        }

        try {
            // 2. 주기 구분(PERIODIC/ONE_TIME)에 따라 등록 페이로드 구성
            const payload = {
                name: name.trim(),
                scope,
                recurrenceType,
                periodMonths: recurrenceType === 'PERIODIC' ? periodMonths : null,
                isActive: true
            };

            // 3. 신규 커스텀 서류 등록 후 입력 폼 초기화 및 목록 재조회
            await api.post('/api/document-requests/custom-types', payload);
            toast.success("신규 커스텀 서류 종류가 등록 및 전체 배포되었습니다.");
            setName('');
            setRecurrenceType('ONE_TIME');
            setPeriodMonths(12);
            fetchCustomTypes();
        } catch (err) {
            const errorMsg = err.response?.data?.message || "등록 실패";
            toast.error(errorMsg);
        }
    };

    /**
     * 커스텀 서류 유형의 활성/비활성 상태를 토글하여 저장합니다.
     * @param {number|string} id - 커스텀 서류 유형 ID
     * @param {boolean} currentActive - 현재 활성 상태
     * @returns {Promise<void>}
     */
    const handleToggleActiveCustomType = async (id, currentActive) => {
        try {
            // 1. 활성 상태 반전 요청 전송
            await api.put(`/api/document-requests/custom-types/${id}`, { isActive: !currentActive });
            // 2. 성공 알림 및 커스텀 서류 목록 재조회
            toast.success("커스텀 서류 상태 변경이 저장되었습니다.");
            fetchCustomTypes();
        } catch (err) {
            toast.error("상태 변경 저장 실패");
        }
    };

    return (
        <div style={{ padding: '24px', backgroundColor: '#f8fafc', minHeight: '100vh' }}>
            {/* 상단 헤더 */}
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '24px' }}>
                <div>
                    <h2 style={{ fontSize: '22px', fontWeight: 'bold', color: '#1e293b', margin: 0 }}>
                        ⚙️ 품질서류 갱신 주기 및 종류 설정
                    </h2>
                    <p style={{ fontSize: '13px', color: '#64748b', margin: '4px 0 0 0' }}>
                        기본 필수 서류 4종의 정기 발송 갱신 주기와 사전 D-Day 알림 규칙 및 커스텀 서류 종류를 관리합니다.
                    </p>
                </div>
                <Button variant="outlined" onClick={onBack} sx={{ borderRadius: '8px', fontWeight: 'bold' }}>
                    ◀ 서류 대시보드로 복귀
                </Button>
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '24px' }}>
                {/* 1. 기본 4종 필수서류 갱신 주기 & D-Day 알림 설정 카드 */}
                <Card sx={{ borderRadius: '16px', boxShadow: '0 1px 3px rgba(0,0,0,0.05)', border: '1px solid #e2e8f0' }}>
                    <CardContent style={{ padding: '24px' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                            <Typography variant="h6" sx={{ fontWeight: 'bold', color: '#1e293b' }}>
                                📑 기본 4종 서류 정기 갱신 주기 & 사전 D-Day 알림
                            </Typography>
                            <Button
                                variant="contained"
                                onClick={handleSaveCycleConfigs}
                                disabled={saving || loading}
                                sx={{ backgroundColor: '#2563eb', borderRadius: '8px', fontWeight: 'bold' }}
                            >
                                {saving ? '저장 중...' : '💾 주기 설정 저장'}
                            </Button>
                        </div>

                        <Divider sx={{ mb: 3 }} />

                        <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
                            {/* MSDS */}
                            <div style={{ padding: '16px', backgroundColor: '#f1f5f9', borderRadius: '12px', border: '1px solid #cbd5e1' }}>
                                <div style={{ fontWeight: 'bold', color: '#334155', marginBottom: '12px' }}>
                                    🧪 MSDS (물질안전보건자료)
                                </div>
                                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                                    <FormControl size="small" fullWidth>
                                        <InputLabel>자동 갱신 주기</InputLabel>
                                        <Select
                                            value={cycleConfigs.MSDS?.periodMonths ?? 12}
                                            label="자동 갱신 주기"
                                            onChange={(e) => handleCycleChange('MSDS', 'periodMonths', e.target.value)}
                                        >
                                            <MenuItem value={0}>최초 1회 제출만 적용 (갱신 없음)</MenuItem>
                                            <MenuItem value={1}>1개월마다 정기 갱신</MenuItem>
                                            <MenuItem value={3}>3개월마다 정기 갱신</MenuItem>
                                            <MenuItem value={6}>6개월마다 정기 갱신</MenuItem>
                                            <MenuItem value={12}>1년마다 정기 갱신 (권장)</MenuItem>
                                            <MenuItem value={24}>2년마다 정기 갱신</MenuItem>
                                        </Select>
                                    </FormControl>

                                    <FormControl size="small" fullWidth>
                                        <InputLabel>사전 자동독촉 D-Day</InputLabel>
                                        <Select
                                            value={cycleConfigs.MSDS?.reminderDDay ?? 14}
                                            label="사전 자동독촉 D-Day"
                                            onChange={(e) => handleCycleChange('MSDS', 'reminderDDay', e.target.value)}
                                        >
                                            <MenuItem value={30}>만료 30일 전 자동 이메일 독촉</MenuItem>
                                            <MenuItem value={14}>만료 14일 전 자동 이메일 독촉 (기본)</MenuItem>
                                            <MenuItem value={7}>만료 7일 전 자동 이메일 독촉</MenuItem>
                                            <MenuItem value={0}>만료 당일 자동 이메일 독촉</MenuItem>
                                        </Select>
                                    </FormControl>
                                </div>
                            </div>

                            {/* 제조공정도 */}
                            <div style={{ padding: '16px', backgroundColor: '#f1f5f9', borderRadius: '12px', border: '1px solid #cbd5e1' }}>
                                <div style={{ fontWeight: 'bold', color: '#334155', marginBottom: '12px' }}>
                                    🏭 제조공정도 (Manufacturing Process Chart)
                                </div>
                                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                                    <FormControl size="small" fullWidth>
                                        <InputLabel>자동 갱신 주기</InputLabel>
                                        <Select
                                            value={cycleConfigs.MANUFACTURING_PROCESS_CHART?.periodMonths ?? 0}
                                            label="자동 갱신 주기"
                                            onChange={(e) => handleCycleChange('MANUFACTURING_PROCESS_CHART', 'periodMonths', e.target.value)}
                                        >
                                            <MenuItem value={0}>최초 1회 제출만 적용 (권장)</MenuItem>
                                            <MenuItem value={6}>6개월마다 정기 갱신</MenuItem>
                                            <MenuItem value={12}>1년마다 정기 갱신</MenuItem>
                                        </Select>
                                    </FormControl>

                                    <FormControl size="small" fullWidth>
                                        <InputLabel>사전 자동독촉 D-Day</InputLabel>
                                        <Select
                                            value={cycleConfigs.MANUFACTURING_PROCESS_CHART?.reminderDDay ?? 14}
                                            label="사전 자동독촉 D-Day"
                                            onChange={(e) => handleCycleChange('MANUFACTURING_PROCESS_CHART', 'reminderDDay', e.target.value)}
                                        >
                                            <MenuItem value={14}>만료 14일 전 자동 독촉</MenuItem>
                                            <MenuItem value={7}>만료 7일 전 자동 독촉</MenuItem>
                                        </Select>
                                    </FormControl>
                                </div>
                            </div>

                            {/* 제품표준서 */}
                            <div style={{ padding: '16px', backgroundColor: '#f1f5f9', borderRadius: '12px', border: '1px solid #cbd5e1' }}>
                                <div style={{ fontWeight: 'bold', color: '#334155', marginBottom: '12px' }}>
                                    📘 제품표준서 (Product Specification)
                                </div>
                                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                                    <FormControl size="small" fullWidth>
                                        <InputLabel>자동 갱신 주기</InputLabel>
                                        <Select
                                            value={cycleConfigs.PRODUCT_STANDARD?.periodMonths ?? 0}
                                            label="자동 갱신 주기"
                                            onChange={(e) => handleCycleChange('PRODUCT_STANDARD', 'periodMonths', e.target.value)}
                                        >
                                            <MenuItem value={0}>최초 1회 제출만 적용 (권장)</MenuItem>
                                            <MenuItem value={12}>1년마다 정기 갱신</MenuItem>
                                        </Select>
                                    </FormControl>

                                    <FormControl size="small" fullWidth>
                                        <InputLabel>사전 자동독촉 D-Day</InputLabel>
                                        <Select
                                            value={cycleConfigs.PRODUCT_STANDARD?.reminderDDay ?? 14}
                                            label="사전 자동독촉 D-Day"
                                            onChange={(e) => handleCycleChange('PRODUCT_STANDARD', 'reminderDDay', e.target.value)}
                                        >
                                            <MenuItem value={14}>만료 14일 전 자동 독촉</MenuItem>
                                            <MenuItem value={7}>만료 7일 전 자동 독촉</MenuItem>
                                        </Select>
                                    </FormControl>
                                </div>
                            </div>

                            {/* 안정성테스트보고서 */}
                            <div style={{ padding: '16px', backgroundColor: '#f1f5f9', borderRadius: '12px', border: '1px solid #cbd5e1' }}>
                                <div style={{ fontWeight: 'bold', color: '#334155', marginBottom: '12px' }}>
                                    🧪 안정성테스트보고서 (Stability Test Report)
                                </div>
                                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                                    <FormControl size="small" fullWidth>
                                        <InputLabel>자동 갱신 주기</InputLabel>
                                        <Select
                                            value={cycleConfigs.STABILITY_TEST?.periodMonths ?? 0}
                                            label="자동 갱신 주기"
                                            onChange={(e) => handleCycleChange('STABILITY_TEST', 'periodMonths', e.target.value)}
                                        >
                                            <MenuItem value={0}>최초 1회 제출만 적용 (권장)</MenuItem>
                                            <MenuItem value={12}>1년마다 정기 갱신</MenuItem>
                                        </Select>
                                    </FormControl>

                                    <FormControl size="small" fullWidth>
                                        <InputLabel>사전 자동독촉 D-Day</InputLabel>
                                        <Select
                                            value={cycleConfigs.STABILITY_TEST?.reminderDDay ?? 14}
                                            label="사전 자동독촉 D-Day"
                                            onChange={(e) => handleCycleChange('STABILITY_TEST', 'reminderDDay', e.target.value)}
                                        >
                                            <MenuItem value={14}>만료 14일 전 자동 독촉</MenuItem>
                                            <MenuItem value={7}>만료 7일 전 자동 독촉</MenuItem>
                                        </Select>
                                    </FormControl>
                                </div>
                            </div>
                        </div>
                    </CardContent>
                </Card>

                {/* 2. 커스텀 품질서류 종류 등록 및 활성화 관리 카드 */}
                <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
                    <Card sx={{ borderRadius: '16px', boxShadow: '0 1px 3px rgba(0,0,0,0.05)', border: '1px solid #e2e8f0' }}>
                        <CardContent style={{ padding: '24px' }}>
                            <Typography variant="h6" sx={{ fontWeight: 'bold', color: '#1e293b', marginBottom: '16px' }}>
                                ➕ 신규 커스텀 품질서류 등록
                            </Typography>
                            <Divider sx={{ mb: 2 }} />

                            <form onSubmit={handleCreateCustomType} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
                                <TextField
                                    label="서류명"
                                    size="small"
                                    placeholder="예: 비건인증서, 잔류용제분석서..."
                                    value={name}
                                    onChange={(e) => setName(e.target.value)}
                                    required
                                    fullWidth
                                />

                                <FormControl size="small" fullWidth>
                                    <InputLabel>적용 범위 (Scope)</InputLabel>
                                    <Select value={scope} label="적용 범위 (Scope)" onChange={(e) => setScope(e.target.value)}>
                                        <option value="PRODUCT">📦 품목 단위 (마스터 제품별 제출)</option>
                                        <option value="MANUFACTURER">🏭 제조사 단위 (공통 서류)</option>
                                    </Select>
                                </FormControl>

                                <FormControl size="small" fullWidth>
                                    <InputLabel>제출/갱신 형태</InputLabel>
                                    <Select value={recurrenceType} label="제출/갱신 형태" onChange={(e) => setRecurrenceType(e.target.value)}>
                                        <option value="ONE_TIME">최초 1회 제출만 필요</option>
                                        <option value="PERIODIC">주기적 정기 갱신 필요</option>
                                    </Select>
                                </FormControl>

                                {recurrenceType === 'PERIODIC' && (
                                    <FormControl size="small" fullWidth>
                                        <InputLabel>갱신 주기 (개월)</InputLabel>
                                        <Select value={periodMonths} label="갱신 주기 (개월)" onChange={(e) => setPeriodMonths(parseInt(e.target.value, 10))}>
                                            <option value={1}>1개월마다</option>
                                            <option value={3}>3개월마다</option>
                                            <option value={6}>6개월마다</option>
                                            <option value={12}>1년마다</option>
                                            <option value={24}>2년마다</option>
                                        </Select>
                                    </FormControl>
                                )}

                                <Button type="submit" variant="contained" sx={{ backgroundColor: '#059669', fontWeight: 'bold', borderRadius: '8px' }}>
                                    ➕ 커스텀 품질서류 등록 및 배포
                                </Button>
                            </form>
                        </CardContent>
                    </Card>

                    {/* 등록된 커스텀 서류 리스트 */}
                    <Card sx={{ borderRadius: '16px', boxShadow: '0 1px 3px rgba(0,0,0,0.05)', border: '1px solid #e2e8f0' }}>
                        <CardContent style={{ padding: '24px' }}>
                            <Typography variant="h6" sx={{ fontWeight: 'bold', color: '#1e293b', marginBottom: '16px' }}>
                                📋 등록된 커스텀 서류 목록 ({customTypes.length}개)
                            </Typography>
                            <Divider sx={{ mb: 2 }} />

                            {customTypes.length === 0 ? (
                                <div style={{ color: '#94a3b8', fontSize: '13px', textAlign: 'center', padding: '20px' }}>
                                    등록된 커스텀 서류가 없습니다.
                                </div>
                            ) : (
                                <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                                    {customTypes.map(ct => (
                                        <div
                                            key={ct.id}
                                            style={{
                                                padding: '12px 16px',
                                                borderRadius: '8px',
                                                border: '1px solid #cbd5e1',
                                                backgroundColor: ct.isActive ? '#fff' : '#f1f5f9',
                                                display: 'flex',
                                                justifyContent: 'space-between',
                                                alignItems: 'center'
                                            }}
                                        >
                                            <div>
                                                <div style={{ fontSize: '14px', fontWeight: 'bold', color: '#1e293b' }}>
                                                    {ct.name}
                                                </div>
                                                <div style={{ fontSize: '12px', color: '#64748b' }}>
                                                    범위: {ct.scope === 'PRODUCT' ? '📦 품목' : '🏭 제조사'} | 주기: {ct.recurrenceType === 'ONE_TIME' ? '최초 1회' : `${ct.periodMonths}개월`}
                                                </div>
                                            </div>

                                            <FormControlLabel
                                                control={
                                                    <Switch
                                                        checked={ct.isActive ?? true}
                                                        onChange={() => handleToggleActiveCustomType(ct.id, ct.isActive)}
                                                        size="small"
                                                        color="primary"
                                                    />
                                                }
                                                label={ct.isActive ? "활성" : "비활성"}
                                            />
                                        </div>
                                    ))}
                                </div>
                            )}
                        </CardContent>
                    </Card>
                </div>
            </div>
        </div>
    );
}
