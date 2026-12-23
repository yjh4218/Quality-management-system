/**
 * @fileoverview 부서 마스터 및 부서별 역할(부서장 등) 관리 탭 컴포넌트
 * @description
 * - 기능: 소속 회사별 부서 등록/수정/비활성화, 표준 6개 부서 일괄 등록, 부서별 역할(예: 부서장 `DEPT_HEAD`) 지정/해제 및 역할 변경 이력 조회를 제공합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 선택된 회사의 부서 마스터 및 역할 이력을 조회합니다.
 * - 권한: `currentUser`의 `ADMIN` / `ROLE_ADMIN` 여부를 판별하여 전체 제조사 조회(`selectedCompany` 전환) 또는 본인 소속 회사(`userCompany`) 제한 및 편집 기능을 제어합니다.
 * - MDI 탭 연동: 조직/결재 관리 화면 내 탭 컴포넌트로 렌더링되며 `showAlert`, `showConfirm` 콜백을 통해 사용자 피드백을 처리합니다.
 * - 스타일링: Tailwind CSS 미사용 — index.css/MUI sx/인라인 style 전용 (본 컴포넌트는 인라인 `style` 속성 및 AG Grid 기본 스타일 사용).
 * @api
 * - `fetchAdminDepartments(companyName, false)` (GET): 관리자용 부서 목록 조회
 * - `getManufacturers()` (GET): 등록된 제조원 마스터 목록 조회 (회사 선택 옵션 구성용)
 * - `initBatchDepartments(companyName)` (POST): 표준 6개 부서 일괄 등록
 * - `saveDepartment(payload)` (POST/PUT): 부서 등록 및 수정
 * - `deleteDepartment(id)` (DELETE): 부서 비활성화
 * - `assignDepartmentRole(deptId, payload)` (POST): 부서 역할 지정
 * - `removeDepartmentRole(deptId, roleCode)` (DELETE): 부서 역할 해제
 * - `fetchDepartmentRoleHistory(deptId)` (GET): 부서 역할 변경 이력 조회
 * - `fetchCompanyUsersForApproval(keyword, company)` (GET): 역할 지정용 회사 소속 사용자 검색
 * @related
 * - `./api.js`: 부서 및 역할 관리 API 함수
 * - `./ApprovalTemplateBuilderPage.jsx`: 부서 역할 기반 결재선 템플릿 빌더
 */
import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { AgGridReact } from 'ag-grid-react';
import {
    fetchAdminDepartments,
    saveDepartment,
    deleteDepartment,
    assignDepartmentRole,
    removeDepartmentRole,
    fetchDepartmentRoleHistory,
    fetchCompanyUsersForApproval,
    getManufacturers,
    initBatchDepartments
} from './api';

const DepartmentManagementTab = ({ 
    currentUser, 
    showAlert = (msg) => console.info(msg), 
    showConfirm = (msg, fn) => { if (window.confirm(msg)) fn?.(); } 
}) => {
    // 관리자 여부 및 로그인 사용자 소속 회사 판별
    const isAdmin = currentUser?.roles?.some(r => (r.authority || r) === 'ROLE_ADMIN') || currentUser?.role === 'ROLE_ADMIN';
    const userCompany = currentUser?.companyName || '';

    // 제조원, 부서 목록, 선택 부서 및 역할 이력 상태
    const [manufacturers, setManufacturers] = useState([]);
    const [isBatchRegistering, setIsBatchRegistering] = useState(false);
    const [selectedCompany, setSelectedCompany] = useState(isAdmin ? '' : userCompany);
    const [departments, setDepartments] = useState([]);
    const [selectedDept, setSelectedDept] = useState(null);
    const [roleHistory, setRoleHistory] = useState([]);
    const [showHistory, setShowHistory] = useState(false);

    // 모달 상태
    const [deptModalOpen, setDeptModalOpen] = useState(false);
    const [editingDept, setEditingDept] = useState(null);
    const [deptForm, setDeptForm] = useState({ companyName: userCompany, code: '', name: '', displayOrder: 1, isActive: true });

    const [roleModalOpen, setRoleModalOpen] = useState(false);
    const [roleForm, setRoleForm] = useState({ roleCode: 'DEPT_HEAD', userId: '' });
    const [userSearchText, setUserSearchText] = useState('');
    const [companyUsers, setCompanyUsers] = useState([]);

    /**
     * 선택된 회사 기준 부서 목록을 조회하고 현재 선택된 부서 상세 정보를 동기화합니다.
     */
    const loadDepartments = useCallback(async () => {
        try {
            const res = await fetchAdminDepartments(selectedCompany || undefined, false);
            setDepartments(res.data || []);
            if (selectedDept) {
                const refreshed = (res.data || []).find(d => d.id === selectedDept.id);
                setSelectedDept(refreshed || null);
            }
        } catch (err) {
            showAlert?.("부서 목록을 불러오지 못했습니다.");
        }
    }, [selectedCompany, selectedDept, showAlert]);

    /**
     * 선택된 회사(`selectedCompany`) 변경 시 부서 목록을 재조회합니다.
     */
    useEffect(() => {
        loadDepartments();
    }, [selectedCompany]);

    // 등록된 제조원 마스터 동적 로드
    /**
     * 컴포넌트 마운트 시 회사 필터 옵션 구성을 위해 등록된 제조원 마스터 목록을 로드합니다.
     */
    useEffect(() => {
        const loadMfrs = async () => {
            try {
                const res = await getManufacturers();
                setManufacturers(res.data || []);
            } catch (e) {
                console.error("Failed to load manufacturers", e);
            }
        };
        loadMfrs();
    }, []);

    // 하드코딩 없는 동적 회사 목록 (로그인 회사 + 등록 제조원 + 부서 등록 회사 통합)
    const companyOptions = useMemo(() => {
        const set = new Set();
        if (userCompany) set.add(userCompany);
        manufacturers.forEach(m => {
            const mName = m.name?.trim() || m.manufacturerName?.trim();
            if (mName) set.add(mName);
        });
        departments.forEach(d => {
            if (d.companyName && d.companyName.trim()) set.add(d.companyName.trim());
        });
        return Array.from(set).sort();
    }, [userCompany, manufacturers, departments]);

    // 표준 6개 부서 일괄 등록 핸들러
    /**
     * 선택된 회사 또는 전체 제조원에 표준 6개 부서(영업, 생산관리, QC, 구매/SCM, R&D, 경영지원)를 일괄 등록합니다.
     */
    const handleBatchInitDepartments = async () => {
        // 1. 선택 회사 여부에 따른 확인 메시지 구성
        const targetName = selectedCompany || "전체 제조사";
        const msg = selectedCompany 
            ? `'${selectedCompany}'에 6개 표준 부서(영업, 생산관리, QC, 구매/SCM, R&D, 경영지원)를 일괄 등록하시겠습니까?`
            : "부서가 누락된 모든 제조원에 표준 6개 부서를 일괄 등록하시겠습니까?";

        showConfirm?.(msg, async () => {
            try {
                // 2. 일괄 등록 API 호출 및 완료 후 부서 목록 재조회
                setIsBatchRegistering(true);
                await initBatchDepartments(selectedCompany || undefined);
                showAlert?.(`${targetName}의 표준 부서가 성공적으로 일괄 등록되었습니다.`);
                await loadDepartments();
            } catch (err) {
                showAlert?.("부서 일괄 등록에 실패했습니다.");
            } finally {
                // 3. 진행 상태 해제
                setIsBatchRegistering(false);
            }
        });
    };

    /**
     * 부서 행 선택 시 상세 패널을 갱신하고 역할 이력 표시를 초기화합니다.
     * @param {Object} dept - 선택된 부서 객체
     */
    const handleSelectDept = useCallback((dept) => {
        setSelectedDept(dept);
        setShowHistory(false);
    }, []);

    /**
     * 특정 부서의 역할 지정/해제 이력을 서버에서 조회하여 표시합니다.
     * @param {number} deptId - 부서 ID
     */
    const loadRoleHistory = useCallback(async (deptId) => {
        try {
            const res = await fetchDepartmentRoleHistory(deptId);
            setRoleHistory(res.data || []);
            setShowHistory(true);
        } catch (err) {
            showAlert?.("역할 이력을 불러오지 못했습니다.");
        }
    }, [showAlert]);

    // 회사 사용자 검색
    /**
     * 역할 지정 대상 선택을 위해 선택 부서(또는 로그인 사용자) 소속 회사 사용자를 키워드로 검색합니다.
     * @param {string} kw - 사용자 이름/계정 검색어
     */
    const searchUsers = useCallback(async (kw) => {
        try {
            const targetCompany = selectedDept?.companyName || userCompany;
            const res = await fetchCompanyUsersForApproval(kw, targetCompany);
            setCompanyUsers(res.data || []);
        } catch (err) {
            console.error("Failed to search users", err);
        }
    }, [selectedDept, userCompany]);

    /**
     * 역할 지정 모달이 열리거나 검색어가 변경될 때 대상 회사 사용자 목록을 재조회합니다.
     */
    useEffect(() => {
        if (roleModalOpen) {
            searchUsers(userSearchText);
        }
    }, [roleModalOpen, userSearchText, searchUsers]);

    // 부서 저장 핸들러
    /**
     * 부서 등록/수정 폼 입력값을 검증하고 서버에 저장합니다.
     * @param {React.FormEvent} e - 폼 제출 이벤트
     */
    const handleSaveDept = async (e) => {
        e.preventDefault();
        // 1. 필수 입력값(부서명 및 신규 등록 시 부서 코드) 검증
        if (!deptForm.name?.trim()) {
            showAlert?.("부서명을 입력해 주세요.");
            return;
        }
        if (!editingDept && !deptForm.code?.trim()) {
            showAlert?.("부서 코드를 입력해 주세요.");
            return;
        }

        try {
            // 2. 부서 등록/수정 API 호출
            await saveDepartment({
                ...deptForm,
                id: editingDept?.id
            });
            // 3. 완료 알림 및 모달 상태 초기화 후 목록 재조회
            showAlert?.(editingDept ? "부서 정보가 수정되었습니다." : "새 부서가 등록되었습니다.");
            setDeptModalOpen(false);
            setEditingDept(null);
            loadDepartments();
        } catch (err) {
            const msg = err.response?.data?.message || err.response?.data || "부서 저장에 실패했습니다.";
            showAlert?.(typeof msg === 'string' ? msg : "부서 저장에 실패했습니다.");
        }
    };

    // 부서 비활성화
    /**
     * 확인창 이후 선택한 부서를 비활성화 처리합니다.
     * @param {Object} dept - 비활성화할 부서 객체
     */
    const handleDeleteDept = (dept) => {
        showConfirm?.(`'${dept.name}' 부서를 비활성화하시겠습니까?`, async () => {
            try {
                await deleteDepartment(dept.id);
                showAlert?.("부서가 비활성화되었습니다.");
                loadDepartments();
            } catch (err) {
                showAlert?.("부서 비활성화에 실패했습니다.");
            }
        });
    };

    // 역할 지정 핸들러
    /**
     * 선택된 부서에 특정 역할(예: `DEPT_HEAD`)과 사용자를 매핑하여 저장합니다.
     * @param {React.FormEvent} e - 폼 제출 이벤트
     */
    const handleAssignRole = async (e) => {
        e.preventDefault();
        // 1. 선택 부서 및 대상 사용자 ID 유효성 검증
        if (!selectedDept) return;
        if (!roleForm.userId) {
            showAlert?.("대상 사용자를 선택해 주세요.");
            return;
        }

        try {
            // 2. 부서 역할 매핑 API 호출
            await assignDepartmentRole(selectedDept.id, {
                roleCode: roleForm.roleCode,
                userId: Number(roleForm.userId)
            });
            // 3. 완료 알림, 모달/폼 초기화 및 부서 목록 재조회
            showAlert?.("부서 역할이 성공적으로 지정되었습니다.");
            setRoleModalOpen(false);
            setRoleForm({ roleCode: 'DEPT_HEAD', userId: '' });
            loadDepartments();
        } catch (err) {
            showAlert?.("역할 지정에 실패했습니다.");
        }
    };

    // 역할 해제 핸들러
    /**
     * 확인창 이후 선택된 부서에서 특정 역할을 해제합니다.
     * @param {Object} role - 해제할 역할 정보 객체
     */
    const handleRemoveRole = (role) => {
        // 1. 역할 해제 확인창 표시
        showConfirm?.(`'${role.roleName}' 역할을 해제하시겠습니까?`, async () => {
            try {
                // 2. 부서 역할 해제 API 호출 및 목록 재조회
                await removeDepartmentRole(selectedDept.id, role.roleCode);
                showAlert?.("역할이 해제되었습니다.");
                loadDepartments();
            } catch (err) {
                showAlert?.("역할 해제에 실패했습니다.");
            }
        });
    };

    // AG Grid 컬럼 정의
    const columnDefs = useMemo(() => [
        { headerName: 'ID', field: 'id', width: 70, cellStyle: { textAlign: 'center' } },
        { headerName: '소속 회사', field: 'companyName', width: 130 },
        { headerName: '부서 코드', field: 'code', width: 110, cellStyle: { fontWeight: 'bold' } },
        { headerName: '부서명', field: 'name', width: 150, cellStyle: { color: '#1e40af', fontWeight: 'bold' } },
        {
            headerName: '현재 팀장', field: 'departmentHeadName', width: 140,
            cellRenderer: (p) => p.value ? (
                <span style={{ backgroundColor: '#e0f2fe', color: '#0369a1', padding: '3px 8px', borderRadius: '4px', fontWeight: 'bold', fontSize: '12px' }}>
                    👑 {p.value}
                </span>
            ) : <span style={{ color: '#94a3b8', fontSize: '12px' }}>- 미지정 -</span>
        },
        { headerName: '정렬 순서', field: 'displayOrder', width: 90, cellStyle: { textAlign: 'center' } },
        {
            headerName: '상태', field: 'isActive', width: 90,
            cellRenderer: (p) => (
                <span style={{
                    padding: '2px 8px', borderRadius: '12px', fontSize: '11px', fontWeight: 'bold',
                    backgroundColor: p.value ? '#dcfce7' : '#fee2e2',
                    color: p.value ? '#15803d' : '#b91c1c'
                }}>
                    {p.value ? '활성' : '비활성'}
                </span>
            )
        },
        {
            headerName: '관리', width: 140, cellRenderer: (p) => {
                const dept = p.data;
                if (!dept) return null;
                return (
                    <div style={{ display: 'flex', gap: '6px', alignItems: 'center', height: '100%' }}>
                        <button
                            onClick={(e) => {
                                e.stopPropagation();
                                setEditingDept(dept);
                                setDeptForm({
                                    companyName: dept.companyName,
                                    code: dept.code,
                                    name: dept.name,
                                    displayOrder: dept.displayOrder,
                                    isActive: dept.isActive
                                });
                                setDeptModalOpen(true);
                            }}
                            style={{ padding: '3px 8px', fontSize: '11px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '4px', cursor: 'pointer' }}
                        >
                            ✏️ 수정
                        </button>
                        {dept.isActive && (
                            <button
                                onClick={(e) => {
                                    e.stopPropagation();
                                    handleDeleteDept(dept);
                                }}
                                style={{ padding: '3px 8px', fontSize: '11px', backgroundColor: '#fee2e2', color: '#b91c1c', border: '1px solid #fca5a5', borderRadius: '4px', cursor: 'pointer' }}
                            >
                                🗑️ 비활성
                            </button>
                        )}
                    </div>
                );
            }
        }
    ], [handleDeleteDept]);

    return (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px', height: '100%', minHeight: 0 }}>
            {/* 상단 툴바 */}
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', backgroundColor: '#fff', padding: '12px 16px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'flex', gap: '12px', alignItems: 'center' }}>
                    <span style={{ fontWeight: 'bold', fontSize: '14px', color: '#1e293b' }}>🏢 회사 구분:</span>
                    {isAdmin ? (
                        <select
                            value={selectedCompany}
                            onChange={(e) => setSelectedCompany(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', fontWeight: 'bold', minWidth: '200px' }}
                        >
                            <option value="">전체 회사 ({companyOptions.length}개 사)</option>
                            {companyOptions.map(c => (
                                <option key={c} value={c}>
                                    {c} {c === userCompany ? '(소속/본사)' : '(제조원)'}
                                </option>
                            ))}
                        </select>
                    ) : (
                        <span style={{ fontWeight: 'bold', color: '#2563eb' }}>{userCompany || '소속 회사'}</span>
                    )}
                    <span style={{ fontSize: '12px', color: '#64748b' }}>
                        총 <b>{departments.length}</b>개 부서
                    </span>
                </div>
                <div style={{ display: 'flex', gap: '8px' }}>
                    {isAdmin && (
                        <button
                            onClick={handleBatchInitDepartments}
                            disabled={isBatchRegistering}
                            style={{
                                padding: '8px 14px',
                                backgroundColor: '#0284c7',
                                color: '#fff',
                                border: 'none',
                                borderRadius: '6px',
                                fontWeight: 'bold',
                                fontSize: '13px',
                                cursor: isBatchRegistering ? 'not-allowed' : 'pointer',
                                display: 'flex',
                                alignItems: 'center',
                                gap: '6px',
                                opacity: isBatchRegistering ? 0.7 : 1
                            }}
                            title="선택된 회사 또는 부서가 없는 제조원에 6대 표준 부서(영업, 생산관리, QC, 구매, R&D, 경영지원)를 일괄 등록합니다."
                        >
                            🏢 {isBatchRegistering ? '일괄 등록 중...' : (selectedCompany ? `'${selectedCompany}' 표준 부서 일괄 등록` : '제조원 표준 부서 일괄 등록')}
                        </button>
                    )}
                    <button
                        onClick={() => {
                            setEditingDept(null);
                            setDeptForm({
                                companyName: selectedCompany || userCompany || (companyOptions[0] || ''),
                                code: '',
                                name: '',
                                displayOrder: departments.length + 1,
                                isActive: true
                            });
                            setDeptModalOpen(true);
                        }}
                        style={{ padding: '8px 16px', backgroundColor: '#0f172a', color: '#fff', border: 'none', borderRadius: '6px', fontWeight: 'bold', fontSize: '13px', cursor: 'pointer' }}
                    >
                        ➕ 신규 부서 등록
                    </button>
                    <button
                        onClick={loadDepartments}
                        style={{ padding: '8px 12px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', cursor: 'pointer', fontSize: '13px' }}
                    >
                        🔄 새로고침
                    </button>
                </div>
            </div>

            {/* 메인 분할 뷰: 좌측 부서 목록, 우측 선택 부서의 역할 마스터 */}
            <div style={{ display: 'grid', gridTemplateColumns: selectedDept ? '1fr 400px' : '1fr', gap: '16px', flex: 1, minHeight: 0 }}>
                {/* 부서 목록 그리드 */}
                <div className="ag-theme-alpine" style={{ width: '100%', height: '100%', minHeight: '350px' }}>
                    <AgGridReact
                        theme="legacy"
                        rowData={departments}
                        columnDefs={columnDefs}
                        rowSelection={{ mode: 'singleRow' }}
                        onRowClicked={(e) => handleSelectDept(e.data)}
                        onRowDoubleClicked={(e) => {
                            if (e?.data) {
                                setEditingDept(e.data);
                                setDeptForm({
                                    companyName: e.data.companyName,
                                    code: e.data.code,
                                    name: e.data.name,
                                    displayOrder: e.data.displayOrder,
                                    isActive: e.data.isActive
                                });
                                setDeptModalOpen(true);
                            }
                        }}
                        animateRows={true}
                        headerHeight={48}
                        rowHeight={54}
                        defaultColDef={{ resizable: true, sortable: true, filter: true }}
                    />
                </div>

                {/* 우측 부서 역할 마스터 패널 */}
                {selectedDept && (
                    <div style={{ backgroundColor: '#fff', border: '1px solid #e2e8f0', borderRadius: '8px', padding: '16px', display: 'flex', flexDirection: 'column', gap: '14px', overflowY: 'auto' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', borderBottom: '1px solid #f1f5f9', paddingBottom: '12px' }}>
                            <div>
                                <div style={{ fontSize: '11px', color: '#64748b' }}>{selectedDept.companyName} / {selectedDept.code}</div>
                                <h3 style={{ fontSize: '16px', fontWeight: 'bold', color: '#0f172a', margin: '4px 0 0 0' }}>
                                    {selectedDept.name} 역할 마스터
                                </h3>
                            </div>
                            <button
                                onClick={() => setSelectedDept(null)}
                                style={{ background: 'none', border: 'none', cursor: 'pointer', color: '#94a3b8', fontSize: '16px' }}
                            >
                                ✕
                            </button>
                        </div>

                        {/* 역할 탭 / 이력 탭 전환 */}
                        <div style={{ display: 'flex', gap: '6px', borderBottom: '1px solid #e2e8f0', paddingBottom: '6px' }}>
                            <button
                                onClick={() => setShowHistory(false)}
                                style={{
                                    padding: '4px 10px', fontSize: '12px', fontWeight: 'bold', borderRadius: '4px', border: 'none',
                                    backgroundColor: !showHistory ? '#0f172a' : 'transparent',
                                    color: !showHistory ? '#fff' : '#64748b',
                                    cursor: 'pointer'
                                }}
                            >
                                현재 역할 ({selectedDept.roles?.length || 0})
                            </button>
                            <button
                                onClick={() => loadRoleHistory(selectedDept.id)}
                                style={{
                                    padding: '4px 10px', fontSize: '12px', fontWeight: 'bold', borderRadius: '4px', border: 'none',
                                    backgroundColor: showHistory ? '#0f172a' : 'transparent',
                                    color: showHistory ? '#fff' : '#64748b',
                                    cursor: 'pointer'
                                }}
                            >
                                📜 역할 변경 이력
                            </button>
                        </div>

                        {!showHistory ? (
                            <>
                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                                    <span style={{ fontSize: '12px', color: '#475569' }}>
                                        부서장·팀장 지정 시 결재선에서 동적으로 매핑됩니다.
                                    </span>
                                    <button
                                        disabled={!isAdmin}
                                        title={isAdmin ? undefined : '직책은 시스템 관리자만 지정할 수 있습니다.'}
                                        onClick={() => {
                                            setRoleForm({ roleCode: 'DEPT_HEAD', userId: '' });
                                            setUserSearchText('');
                                            setRoleModalOpen(true);
                                        }}
                                        style={{ padding: '6px 12px', backgroundColor: '#2563eb', color: '#fff', border: 'none', borderRadius: '4px', fontSize: '12px', fontWeight: 'bold', cursor: 'pointer' }}
                                    >
                                        ➕ 역할 지정
                                    </button>
                                </div>

                                <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                                    {(!selectedDept.roles || selectedDept.roles.length === 0) ? (
                                        <div style={{ textAlign: 'center', padding: '30px 10px', color: '#94a3b8', fontSize: '13px' }}>
                                            지정된 역할이 없습니다.<br />부서장을 먼저 지정해 주십시오.
                                        </div>
                                    ) : (
                                        selectedDept.roles.map(r => (
                                            <div key={r.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px 12px', backgroundColor: '#f8fafc', borderRadius: '6px', border: '1px solid #e2e8f0' }}>
                                                <div>
                                                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                                                        <span style={{
                                                            fontSize: '11px', fontWeight: 'bold', padding: '2px 6px', borderRadius: '4px',
                                                            backgroundColor: r.roleCode === 'DEPT_HEAD' ? '#fef3c7' : '#e0e7ff',
                                                            color: r.roleCode === 'DEPT_HEAD' ? '#92400e' : '#3730a3'
                                                        }}>
                                                            {r.roleName}
                                                        </span>
                                                        <span style={{ fontWeight: 'bold', fontSize: '13px', color: '#1e293b' }}>
                                                            {r.userName}
                                                        </span>
                                                        <span style={{ fontSize: '11px', color: '#64748b' }}>({r.username})</span>
                                                    </div>
                                                    <div style={{ fontSize: '11px', color: '#94a3b8', marginTop: '2px' }}>
                                                        지정일: {r.startedAt ? new Date(r.startedAt).toLocaleDateString() : '-'}
                                                    </div>
                                                </div>
                                                <button
                                                    disabled={!isAdmin}
                                                    onClick={() => handleRemoveRole(r)}
                                                    style={{ padding: '4px 8px', fontSize: '11px', backgroundColor: '#fee2e2', color: '#b91c1c', border: '1px solid #fca5a5', borderRadius: '4px', cursor: 'pointer' }}
                                                >
                                                    해제
                                                </button>
                                            </div>
                                        ))
                                    )}
                                </div>
                            </>
                        ) : (
                            /* 역할 변경 이력 타임라인 */
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', maxHeight: '350px', overflowY: 'auto' }}>
                                {roleHistory.length === 0 ? (
                                    <div style={{ textAlign: 'center', padding: '20px', color: '#94a3b8', fontSize: '12px' }}>
                                        변경 이력이 없습니다.
                                    </div>
                                ) : (
                                    roleHistory.map(h => (
                                        <div key={h.id} style={{ padding: '10px', backgroundColor: '#f8fafc', borderRadius: '6px', border: '1px solid #e2e8f0', fontSize: '12px' }}>
                                            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                                                <span style={{ fontWeight: 'bold', color: '#0f172a' }}>{h.roleName}: {h.userName}</span>
                                                <span style={{
                                                    fontSize: '10px', padding: '1px 6px', borderRadius: '10px',
                                                    backgroundColor: h.isActive ? '#dcfce7' : '#f1f5f9',
                                                    color: h.isActive ? '#15803d' : '#64748b'
                                                }}>
                                                    {h.isActive ? '현재 재임' : '종료'}
                                                </span>
                                            </div>
                                            <div style={{ fontSize: '11px', color: '#64748b', marginTop: '4px' }}>
                                                {h.startedAt ? new Date(h.startedAt).toLocaleDateString() : ''} ~ {h.endedAt ? new Date(h.endedAt).toLocaleDateString() : '현재'}
                                            </div>
                                        </div>
                                    ))
                                )}
                            </div>
                        )}
                    </div>
                )}
            </div>

            {/* 부서 추가/수정 모달 */}
            {deptModalOpen && (
                <div className="modal-overlay">
                    <div style={{ backgroundColor: '#fff', borderRadius: '10px', width: '420px', padding: '24px', boxShadow: '0 20px 25px -5px rgba(0,0,0,0.2)' }}>
                        <h3 style={{ fontSize: '16px', fontWeight: 'bold', marginBottom: '16px', color: '#0f172a' }}>
                            {editingDept ? '부서 정보 수정' : '신규 부서 등록'}
                        </h3>
                        <form onSubmit={handleSaveDept} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>소속 회사</label>
                                <input
                                    type="text"
                                    value={deptForm.companyName}
                                    onChange={(e) => setDeptForm({ ...deptForm, companyName: e.target.value })}
                                    disabled={!isAdmin}
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    required
                                />
                            </div>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>부서 코드 (영문 대문자)</label>
                                <input
                                    type="text"
                                    value={deptForm.code}
                                    onChange={(e) => setDeptForm({ ...deptForm, code: e.target.value.toUpperCase() })}
                                    disabled={!!editingDept}
                                    placeholder="예: SALES, QC, PLANNING"
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    required
                                />
                            </div>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>부서명</label>
                                <input
                                    type="text"
                                    value={deptForm.name}
                                    disabled={!!editingDept && !isAdmin}
                                    title={editingDept && !isAdmin ? '부서 이름은 시스템 관리자만 바꿀 수 있습니다.' : undefined}
                                    onChange={(e) => setDeptForm({ ...deptForm, name: e.target.value })}
                                    placeholder="예: 품질관리팀, 영업팀"
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    required
                                />
                            </div>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>표시 순서</label>
                                <input
                                    type="number"
                                    value={deptForm.displayOrder}
                                    onChange={(e) => setDeptForm({ ...deptForm, displayOrder: parseInt(e.target.value) || 0 })}
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                />
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '12px' }}>
                                <button
                                    type="button"
                                    onClick={() => setDeptModalOpen(false)}
                                    style={{ padding: '8px 16px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', cursor: 'pointer' }}
                                >
                                    취소
                                </button>
                                <button
                                    type="submit"
                                    style={{ padding: '8px 16px', backgroundColor: '#0f172a', color: '#fff', border: 'none', borderRadius: '6px', fontSize: '13px', fontWeight: 'bold', cursor: 'pointer' }}
                                >
                                    저장
                                </button>
                            </div>
                        </form>
                    </div>
                </div>
            )}

            {/* 역할 지정 모달 */}
            {roleModalOpen && (
                <div className="modal-overlay">
                    <div style={{ backgroundColor: '#fff', borderRadius: '10px', width: '420px', padding: '24px', boxShadow: '0 20px 25px -5px rgba(0,0,0,0.2)' }}>
                        <h3 style={{ fontSize: '16px', fontWeight: 'bold', marginBottom: '8px', color: '#0f172a' }}>
                            [{selectedDept?.name}] 부서 역할 지정
                        </h3>
                        <p style={{ fontSize: '12px', color: '#64748b', marginBottom: '16px' }}>
                            새 담당자를 지정하면 이전 담당자의 이력은 자동 보존되며 종료일시가 갱신됩니다.
                        </p>
                        <form onSubmit={handleAssignRole} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>역할 선택</label>
                                <select
                                    value={roleForm.roleCode}
                                    onChange={(e) => setRoleForm({ ...roleForm, roleCode: e.target.value })}
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                >
                                    <option value="DEPUTY_HEAD">파트장</option>
                                    <option value="DEPT_HEAD">팀장</option>
                                    <option value="DIVISION_HEAD">본부장</option>
                                </select>
                            </div>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>
                                    사용자 검색 ({selectedDept?.companyName})
                                </label>
                                <input
                                    type="text"
                                    value={userSearchText}
                                    onChange={(e) => setUserSearchText(e.target.value)}
                                    placeholder="이름 또는 아이디 검색..."
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', marginBottom: '8px' }}
                                />
                                <select
                                    value={roleForm.userId}
                                    onChange={(e) => setRoleForm({ ...roleForm, userId: e.target.value })}
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', maxHeight: '120px' }}
                                    required
                                >
                                    <option value="">-- 담당자를 선택해 주세요 --</option>
                                    {companyUsers.map(u => (
                                        <option key={u.id} value={u.id}>
                                            {u.name} ({u.username}) - {u.department || '부서미지정'} / {u.position || '직급미지정'}
                                        </option>
                                    ))}
                                </select>
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '12px' }}>
                                <button
                                    type="button"
                                    onClick={() => setRoleModalOpen(false)}
                                    style={{ padding: '8px 16px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', cursor: 'pointer' }}
                                >
                                    취소
                                </button>
                                <button
                                    type="submit"
                                    style={{ padding: '8px 16px', backgroundColor: '#2563eb', color: '#fff', border: 'none', borderRadius: '6px', fontSize: '13px', fontWeight: 'bold', cursor: 'pointer' }}
                                >
                                    지정하기
                                </button>
                            </div>
                        </form>
                    </div>
                </div>
            )}
        </div>
    );
};

export default DepartmentManagementTab;
