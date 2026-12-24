/**
 * @fileoverview 유통 채널 포장 특이사항 항목(카테고리) 설정 페이지 컴포넌트
 * @description
 * - 기능: 유통 채널별 포장 특이사항 항목(카테고리 Key, 라벨, 정렬 순서, 사용 여부)의 조회, 신규 항목 추가, 정렬 순서 인라인 수정 및 활성/비활성 토글을 제공합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 전체 특이사항 카테고리 목록(`all=true`)을 조회합니다.
 * - 권한: `channelNoteConfig` 수정 권한이 있어야 항목을 바꿀 수 있습니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링됩니다.
 * - 스타일링: Tailwind CSS 미사용 — index.css/MUI sx/인라인 style 전용 (본 컴포넌트는 MUI `sx` prop 및 인라인 `style` 속성 전용).
 * @api
 * - `api.get('/api/channel-note-categories?all=true')` (GET): 전체 특이사항 카테고리 목록 조회
 * - `api.post('/api/channel-note-categories', payload)` (POST): 신규 특이사항 카테고리 추가
 * - `api.put('/api/channel-note-categories/{id}', payload)` (PUT): 카테고리 사용 여부 및 정렬 순서 수정
 * @related
 * - `./api.js`: Axios 기본 인스턴스
 * - `./SalesChannelManagement.jsx`: 유통 채널 관리 페이지 (본 카테고리를 채널별 특이사항 입력에 사용)
 */
import React, { useState, useEffect } from 'react';
import api from './api';
import { toast } from 'react-toastify';
import {
    Box, Button, Card, CardContent, Typography, TextField,
    Switch, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Paper, Dialog, DialogTitle, DialogContent, DialogActions
} from '@mui/material';
import { usePermissions } from './usePermissions';

export default function ChannelNoteCategoryConfigPage({ user }) {
    const canEdit = usePermissions(user).canEdit('channelNoteConfig');
    // 특이사항 카테고리 목록 및 로딩 상태
    const [categories, setCategories] = useState([]);
    const [loading, setLoading] = useState(true);

    // 신규 관리 항목 추가 모달 상태
    const [openAddModal, setOpenAddModal] = useState(false);
    const [newKey, setNewKey] = useState('');
    const [newLabel, setNewLabel] = useState('');
    const [newOrder, setNewOrder] = useState('');

    /**
     * 컴포넌트 마운트 시 전체 특이사항 카테고리 목록을 초기 로드합니다.
     */
    useEffect(() => {
        fetchCategories();
    }, []);

    /**
     * 전체 특이사항 카테고리 목록을 서버에서 조회합니다.
     */
    const fetchCategories = async () => {
        // 1. 로딩 상태 활성화
        setLoading(true);
        try {
            // 2. 전체 카테고리 조회 API 호출
            const res = await api.get('/api/channel-note-categories?all=true');
            setCategories(res.data || []);
        } catch (err) {
            // 3. 조회 실패 시 에러 로그 및 토스트 표시
            console.error("카테고리 로드 실패:", err);
            toast.error("특이사항 카테고리 항목을 불러오지 못했습니다.");
        } finally {
            // 4. 로딩 상태 해제
            setLoading(false);
        }
    };

    /**
     * 특정 특이사항 카테고리의 사용 여부(`isActive`)를 토글하여 서버에 반영합니다.
     * @param {Object} cat - 상태를 변경할 카테고리 객체
     */
    const handleToggleActive = async (cat) => {
        try {
            // 1. 활성 상태 반전 요청 전송
            await api.put(`/api/channel-note-categories/${cat.id}`, {
                isActive: !cat.isActive
            });
            // 2. 성공 알림 및 최신 목록 재조회
            toast.success(`[${cat.categoryLabel}] 상태가 변경되었습니다.`);
            fetchCategories();
        } catch (err) {
            console.error("상태 변경 실패:", err);
            toast.error("카테고리 상태 변경 실패");
        }
    };

    /**
     * 정렬 순서 입력 필드 포커스 아웃 시 변경된 `displayOrder`를 서버에 저장합니다.
     * @param {Object} cat - 순서를 변경할 카테고리 객체
     * @param {string|number} newOrd - 새로운 정렬 순서 값
     */
    const handleUpdateOrder = async (cat, newOrd) => {
        try {
            // 1. 정수형 정렬 순서 정규화 및 수정 API 호출
            await api.put(`/api/channel-note-categories/${cat.id}`, {
                displayOrder: parseInt(newOrd, 10) || 1
            });
            // 2. 정렬 순서 반영을 위해 목록 재조회
            fetchCategories();
        } catch (err) {
            console.error("순서 변경 실패:", err);
        }
    };

    /**
     * 신규 특이사항 관리 항목 입력값을 검증하고 서버에 등록합니다.
     */
    const handleCreateCategory = async () => {
        // 1. 카테고리 Key 및 라벨 필수 입력 검증
        if (!newKey.trim() || !newLabel.trim()) {
            toast.error("카테고리 Key와 라벨을 모두 입력해 주십시오.");
            return;
        }

        try {
            // 2. 대문자 Key 정규화 및 기본 정렬 순서 계산 후 생성 API 호출
            await api.post('/api/channel-note-categories', {
                categoryKey: newKey.trim().toUpperCase(),
                categoryLabel: newLabel.trim(),
                displayOrder: newOrder ? parseInt(newOrder, 10) : categories.length + 1
            });
            // 3. 성공 알림, 모달/입력 상태 초기화 및 목록 재조회
            toast.success("신규 특이사항 관리 항목이 추가되었습니다.");
            setOpenAddModal(false);
            setNewKey('');
            setNewLabel('');
            setNewOrder('');
            fetchCategories();
        } catch (err) {
            console.error("카테고리 추가 실패:", err);
            const msg = err.response?.data?.message || "카테고리 추가 중 오류가 발생했습니다.";
            toast.error(msg);
        }
    };

    return (
        <div style={{ backgroundColor: '#f8fafc', minHeight: '100vh', padding: '30px 24px' }}>
            <div style={{ maxWidth: '1000px', margin: '0 auto' }}>
                <Card sx={{ borderRadius: '16px', boxShadow: '0 2px 8px rgba(0,0,0,0.05)', mb: 3, border: '1px solid #e2e8f0' }}>
                    <CardContent style={{ padding: '24px' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                            <div>
                                <Typography variant="h5" sx={{ fontWeight: 'bold', color: '#1e293b' }}>
                                    ⚙️ 유통 채널 포장 특이사항 항목(카테고리) 설정
                                </Typography>
                                <Typography variant="body2" sx={{ color: '#64748b', mt: 0.5 }}>
                                    유통 채널별 포장 특이사항을 항목별로 관리하며, 포장사양서에 순서대로 자동 통합 렌더링됩니다.
                                </Typography>
                            </div>
                            <Button
                                variant="contained"
                                onClick={() => setOpenAddModal(true)}
                                sx={{ backgroundColor: '#2563eb', borderRadius: '8px', fontWeight: 'bold' }}
                            >
                                + 관리 항목 추가
                            </Button>
                        </div>
                    </CardContent>
                </Card>

                <TableContainer component={Paper} sx={{ borderRadius: '12px', border: '1px solid #e2e8f0', boxShadow: 'none' }}>
                    <Table>
                        <TableHead sx={{ backgroundColor: '#f1f5f9' }}>
                            <TableRow>
                                <TableCell sx={{ fontWeight: 'bold', color: '#475569', width: '90px' }}>순서</TableCell>
                                <TableCell sx={{ fontWeight: 'bold', color: '#475569' }}>카테고리 Key</TableCell>
                                <TableCell sx={{ fontWeight: 'bold', color: '#475569' }}>카테고리 라벨 (화면 표기)</TableCell>
                                <TableCell sx={{ fontWeight: 'bold', color: '#475569', width: '120px' }}>사용 여부</TableCell>
                            </TableRow>
                        </TableHead>
                        <TableBody>
                            {loading ? (
                                <TableRow>
                                    <TableCell colSpan={4} align="center" sx={{ py: 4, color: '#94a3b8' }}>
                                        항목 목록을 로드하는 중입니다...
                                    </TableCell>
                                </TableRow>
                            ) : categories.length === 0 ? (
                                <TableRow>
                                    <TableCell colSpan={4} align="center" sx={{ py: 4, color: '#94a3b8' }}>
                                        등록된 카테고리 항목이 없습니다.
                                    </TableCell>
                                </TableRow>
                            ) : (
                                categories.map((cat) => (
                                    <TableRow key={cat.id} hover>
                                        <TableCell>
                                            <input
                                                type="number"
                                                value={cat.displayOrder}
                                                onChange={(e) => setCategories(categories.map(c => c.id === cat.id ? { ...c, displayOrder: e.target.value } : c))}
                                                disabled={!canEdit} onBlur={(e) => handleUpdateOrder(cat, e.target.value)}
                                                style={{ width: '50px', padding: '4px 6px', fontSize: '13px', borderRadius: '4px', border: '1px solid #cbd5e1', textAlign: 'center' }}
                                            />
                                        </TableCell>
                                        <TableCell sx={{ fontFamily: 'monospace', fontWeight: 'bold', color: '#1e40af' }}>
                                            {cat.categoryKey}
                                        </TableCell>
                                        <TableCell sx={{ fontWeight: 'bold', color: '#1e293b' }}>
                                            {cat.categoryLabel}
                                        </TableCell>
                                        <TableCell>
                                            <Switch
                                                checked={Boolean(cat.isActive)}
                                                disabled={!canEdit} onChange={() => handleToggleActive(cat)}
                                                color="primary"
                                                size="small"
                                            />
                                        </TableCell>
                                    </TableRow>
                                ))
                            )}
                        </TableBody>
                    </Table>
                </TableContainer>
            </div>

            {/* 신규 카테고리 추가 모달 */}
            <Dialog open={openAddModal} onClose={() => setOpenAddModal(false)} maxWidth="xs" fullWidth>
                <DialogTitle sx={{ fontWeight: 'bold' }}>➕ 신규 특이사항 관리 항목 추가</DialogTitle>
                <DialogContent style={{ paddingTop: '12px' }}>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
                        <TextField
                            label="카테고리 Key (영문 대문자) *"
                            placeholder="예: LABEL_POSITION_RULE"
                            value={newKey}
                            onChange={(e) => setNewKey(e.target.value)}
                            size="small"
                            fullWidth
                        />
                        <TextField
                            label="카테고리 라벨 (한글 표기명) *"
                            placeholder="예: 라벨 부착 위치 규정"
                            value={newLabel}
                            onChange={(e) => setNewLabel(e.target.value)}
                            size="small"
                            fullWidth
                        />
                        <TextField
                            label="정렬 순서"
                            type="number"
                            placeholder="예: 9"
                            value={newOrder}
                            onChange={(e) => setNewOrder(e.target.value)}
                            size="small"
                            fullWidth
                        />
                    </div>
                </DialogContent>
                <DialogActions sx={{ p: 2 }}>
                    <Button onClick={() => setOpenAddModal(false)}>취소</Button>
                    <Button variant="contained" disabled={!canEdit} onClick={handleCreateCategory} sx={{ backgroundColor: '#2563eb' }}>
                        추가 저장
                    </Button>
                </DialogActions>
            </Dialog>
        </div>
    );
}
