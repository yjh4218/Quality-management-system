/**
 * @fileoverview 전자결재 결재선 템플릿 빌더 페이지 컴포넌트
 * @description
 * - 기능: 결재 문서유형별로 표준 결재선 단계(결재/합의/참조, 기안자 부서장/역할 기반/특정 사용자 지정, 순서 이동)를 구성하고 신규 버전으로 배포하며 버전 이력을 조회합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 선택된 문서유형의 최신 템플릿 및 버전 이력을 조회합니다.
 * - 권한: `usePermissions(currentUser)`를 통해 `approvalTemplates` 리소스의 조회(`canView`) 및 편집(`canEdit`), 관리자(`isAdmin`) 권한을 검사합니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링되며 `showAlert`, `showConfirm` 콜백을 통해 사용자 확인 및 알림을 처리합니다.
 * - 스타일링: Tailwind CSS 미사용 — index.css/MUI sx/인라인 style 전용 (본 컴포넌트는 인라인 `style` 속성 전용).
 * @api
 * - `fetchApprovalDocTypes(true)` (GET): 활성화된 결재 문서유형 목록 조회
 * - `fetchActiveDepartments(userCompany)` (GET): 활성 부서 목록 조회
 * - `fetchCompanyUsersForApproval('', userCompany)` (GET): 회사 소속 결재 가능 사용자 목록 조회
 * - `fetchAdminApprovalTemplateByDocTypeId(docTypeId)` (GET): 문서유형별 현재 결재선 템플릿 조회
 * - `fetchApprovalTemplateHistory(docTypeId)` (GET): 문서유형별 템플릿 버전 이력 조회
 * - `saveApprovalTemplate(payload)` (POST): 결재선 템플릿 신규 버전 배포 저장
 * @related
 * - `./api.js`: 결재 템플릿 및 조직/사용자 조회 API
 * - `./usePermissions.js`: 권한 체크 훅
 * - `./ApprovalDocTypeManagementPage.jsx`: 결재 문서유형 마스터 관리 페이지
 */
import React, { useState, useEffect, useCallback } from 'react';
import {
    fetchApprovalDocTypes,
    fetchAdminApprovalTemplateByDocTypeId,
    fetchApprovalTemplateHistory,
    saveApprovalTemplate,
    fetchActiveDepartments,
    fetchCompanyUsersForApproval
} from './api';
import { usePermissions } from './usePermissions';

const ApprovalTemplateBuilderPage = ({ 
    currentUser, 
    showAlert = (msg) => console.info(msg), 
    showConfirm = (msg, fn) => { if (window.confirm(msg)) fn?.(); } 
}) => {
    // 결재선 템플릿 권한 체크 및 소속 회사명
    const { canView, canEdit, isAdmin } = usePermissions(currentUser);
    const hasView = isAdmin || canView('approvalTemplates');
    const hasEdit = isAdmin || canEdit('approvalTemplates');

    const userCompany = currentUser?.companyName || '';

    // 문서유형, 선택 템플릿 및 버전 이력 패널 상태
    const [docTypes, setDocTypes] = useState([]);
    const [selectedDocTypeId, setSelectedDocTypeId] = useState('');
    const [currentTemplate, setCurrentTemplate] = useState(null);
    const [templateHistory, setTemplateHistory] = useState([]);
    const [showHistory, setShowHistory] = useState(false);

    if (currentUser && !hasView) {
        return (
            <div style={{ padding: '40px 20px', textAlign: 'center', background: '#fff', borderRadius: '8px', margin: '20px', border: '1px solid #fee2e2' }}>
                <div style={{ fontSize: '32px', marginBottom: '12px' }}>⛔</div>
                <h3 style={{ fontSize: '18px', fontWeight: 'bold', color: '#dc2626', marginBottom: '8px' }}>접근 권한 없음</h3>
                <p style={{ fontSize: '14px', color: '#6b7280' }}>이 페이지는 결재선 템플릿 빌더 조회 권한이 있는 사용자만 접근할 수 있습니다.</p>
            </div>
        );
    }

    // 부서·회사 사용자 목록 및 편집 중인 결재선 단계 상태
    const [departments, setDepartments] = useState([]);
    const [companyUsers, setCompanyUsers] = useState([]);
    const [steps, setSteps] = useState([]);

    // 1. 기초 데이터 로드
    /**
     * 컴포넌트 마운트 및 소속 회사 변경 시 문서유형, 활성 부서, 사용자 목록 등 기초 데이터를 병렬 로드합니다.
     */
    useEffect(() => {
        const init = async () => {
            try {
                const [dtRes, deptRes, userRes] = await Promise.all([
                    fetchApprovalDocTypes(true),
                    fetchActiveDepartments(userCompany),
                    fetchCompanyUsersForApproval('', userCompany)
                ]);
                setDocTypes(dtRes.data || []);
                setDepartments(deptRes.data || []);
                setCompanyUsers(userRes.data || []);

                if (dtRes.data && dtRes.data.length > 0) {
                    setSelectedDocTypeId(dtRes.data[0].id);
                }
            } catch (err) {
                showAlert?.("기초 정보를 불러오지 못했습니다.");
            }
        };
        init();
    }, [userCompany, showAlert]);

    // 2. 문서 유형 변경 시 해당 템플릿 로드
    /**
     * 선택된 문서유형 ID에 해당하는 현재 결재선 템플릿을 조회하며, 미등록 시 기본 1단계 프리셋을 구성합니다.
     * @param {string|number} docTypeId - 결재 문서유형 ID
     */
    const loadTemplate = useCallback(async (docTypeId) => {
        if (!docTypeId) return;
        try {
            // 1. 문서유형별 현재 배포 템플릿 조회
            const res = await fetchAdminApprovalTemplateByDocTypeId(docTypeId);
            if (res.data) {
                // 2. 기존 템플릿이 존재하면 메타데이터와 단계 목록 반영
                setCurrentTemplate(res.data);
                setSteps(res.data.steps || []);
            } else {
                // 3. 미등록 문서유형인 경우 기본 1단계(부서장 결재) 프리셋 제공
                setCurrentTemplate(null);
                setSteps(['DEPUTY_HEAD', 'DEPT_HEAD'].map((assigneeRole, i) => ({
                    stepOrder: i + 1,
                    stepType: 'APPROVAL',
                    assigneeType: 'SUBMITTER_MANAGER',
                    assigneeRole,
                    assigneeDepartmentId: '',
                    assigneeUserId: '',
                    isRequired: true
                })));
            }
        } catch (err) {
            setCurrentTemplate(null);
            setSteps([]);
        }
    }, []);

    /**
     * 선택된 문서유형 변경 시 해당 템플릿을 재조회하고 버전 이력 패널을 닫습니다.
     */
    useEffect(() => {
        if (selectedDocTypeId) {
            loadTemplate(selectedDocTypeId);
            setShowHistory(false);
        }
    }, [selectedDocTypeId, loadTemplate]);

    /**
     * 현재 선택된 문서유형의 결재선 템플릿 배포 버전 이력을 조회하여 표시합니다.
     */
    const loadHistory = async () => {
        if (!selectedDocTypeId) return;
        try {
            const res = await fetchApprovalTemplateHistory(selectedDocTypeId);
            setTemplateHistory(res.data || []);
            setShowHistory(true);
        } catch (err) {
            showAlert?.("템플릿 이력을 불러오지 못했습니다.");
        }
    };

    // 단계 조작 함수들
    /**
     * 결재선 목록 끝에 새 결재/합의/참조 단계를 추가합니다.
     * @param {string} [stepType='APPROVAL'] - 단계 유형 ('APPROVAL' | 'AGREEMENT' | 'REFERENCE')
     */
    const addStep = (stepType = 'APPROVAL') => {
        const nextOrder = steps.filter(s => s.stepType !== 'REFERENCE').length + 1;
        setSteps([
            ...steps,
            {
                stepOrder: stepType === 'REFERENCE' ? 0 : nextOrder,
                stepType: stepType,
                assigneeType: 'ROLE',
                assigneeRole: 'DEPT_HEAD',
                assigneeDepartmentId: departments.length > 0 ? departments[0].id : '',
                assigneeUserId: '',
                isRequired: true
            }
        ]);
    };

    /**
     * 특정 인덱스의 결재 단계 필드를 수정합니다.
     * @param {number} index - 수정할 단계 인덱스
     * @param {string} field - 변경할 필드명
     * @param {*} value - 변경할 값
     */
    const updateStep = (index, field, value) => {
        const updated = [...steps];
        updated[index] = { ...updated[index], [field]: value };
        setSteps(updated);
    };

    /**
     * 특정 인덱스의 결재 단계를 제거하고 결재/합의 순번(`stepOrder`)을 재정렬합니다.
     * @param {number} index - 제거할 단계 인덱스
     */
    const removeStep = (index) => {
        // 1. 해당 인덱스 단계 제거
        const updated = steps.filter((_, i) => i !== index);
        // 2. 참조(REFERENCE)를 제외한 결재/합의 순번 재정렬
        let order = 1;
        const reordered = updated.map(s => {
            if (s.stepType === 'REFERENCE') return { ...s, stepOrder: 0 };
            return { ...s, stepOrder: order++ };
        });
        setSteps(reordered);
    };

    /**
     * 특정 결재 단계를 위/아래로 이동하고 결재/합의 순번(`stepOrder`)을 재정렬합니다.
     * @param {number} index - 이동할 단계 인덱스
     * @param {number} direction - 이동 방향 (-1: 위로, 1: 아래로)
     */
    const moveStep = (index, direction) => {
        // 1. 대상 인덱스 유효성 검증 및 두 단계 위치 교환
        const targetIndex = index + direction;
        if (targetIndex < 0 || targetIndex >= steps.length) return;
        const updated = [...steps];
        const temp = updated[index];
        updated[index] = updated[targetIndex];
        updated[targetIndex] = temp;

        // 2. 이동 후 결재/합의 순번 재정렬
        let order = 1;
        const reordered = updated.map(s => {
            if (s.stepType === 'REFERENCE') return { ...s, stepOrder: 0 };
            return { ...s, stepOrder: order++ };
        });
        setSteps(reordered);
    };

    // 템플릿 저장 (새 버전 생성)
    /**
     * 구성된 결재선 단계를 검증하고 확인창 이후 신규 버전 템플릿으로 서버에 배포 저장합니다.
     */
    const handleSaveTemplate = async () => {
        // 1. 문서유형 선택 및 최소 1개 이상 결재/합의 단계 존재 여부 검증
        if (!selectedDocTypeId) return;
        if (steps.filter(s => s.stepType !== 'REFERENCE').length === 0) {
            showAlert?.("최소 1개 이상의 결재/합의 단계가 필요합니다.");
            return;
        }

        // 2. 다음 배포 버전 번호 계산 및 사용자 확인창 표시
        const nextVersion = (currentTemplate?.version || 0) + 1;
        showConfirm?.(`결재선 템플릿을 신규 버전(v${nextVersion})으로 배포하시겠습니까?\n(기존 진행 중인 결재 문서는 기존 템플릿 스냅샷을 유지합니다.)`, async () => {
            try {
                // 3. 숫자형 ID 정규화 후 신규 템플릿 버전 저장 요청
                await saveApprovalTemplate({
                    docTypeId: Number(selectedDocTypeId),
                    steps: steps.map((s, idx) => ({
                        ...s,
                        assigneeDepartmentId: s.assigneeDepartmentId ? Number(s.assigneeDepartmentId) : null,
                        assigneeUserId: s.assigneeUserId ? Number(s.assigneeUserId) : null,
                        stepOrder: s.stepType === 'REFERENCE' ? 0 : s.stepOrder
                    }))
                });
                // 4. 배포 완료 알림 및 최신 템플릿 재조회
                showAlert?.(`템플릿 v${nextVersion}이 성공적으로 배포되었습니다.`);
                loadTemplate(selectedDocTypeId);
            } catch (err) {
                showAlert?.("템플릿 저장에 실패했습니다.");
            }
        });
    };

    const selectedDocType = docTypes.find(d => String(d.id) === String(selectedDocTypeId));

    return (
        <div style={{ padding: '24px', display: 'flex', flexDirection: 'column', height: '100%', gap: '16px', boxSizing: 'border-box' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <div>
                    <h2 style={{ fontSize: '20px', fontWeight: 'bold', color: '#0f172a', margin: 0 }}>
                        📐 결재선 템플릿 빌더
                    </h2>
                    <p style={{ fontSize: '13px', color: '#64748b', margin: '4px 0 0 0' }}>
                        문서유형별 표준 결재선(부서 역할 기반 또는 특정인)을 데이터로 정의하여 유연하게 확장합니다.
                    </p>
                </div>
                <div style={{ display: 'flex', gap: '8px' }}>
                    <button
                        onClick={loadHistory}
                        style={{ padding: '8px 14px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', cursor: 'pointer', fontWeight: 'bold' }}
                    >
                        📜 버전 이력 조회
                    </button>
                    {hasEdit && (
                        <button
                            onClick={handleSaveTemplate}
                            style={{ padding: '8px 18px', backgroundColor: '#2563eb', color: '#fff', border: 'none', borderRadius: '6px', fontWeight: 'bold', fontSize: '13px', cursor: 'pointer' }}
                        >
                            💾 새 버전 배포 ({currentTemplate ? `v${(currentTemplate.version || 1) + 1}` : 'v1'})
                        </button>
                    )}
                </div>
            </div>

            {/* 컨트롤 바 */}
            <div style={{ display: 'flex', gap: '16px', alignItems: 'center', backgroundColor: '#fff', padding: '14px 18px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <label style={{ fontSize: '13px', fontWeight: 'bold', color: '#1e293b' }}>결재 문서유형:</label>
                    <select
                        value={selectedDocTypeId}
                        onChange={(e) => setSelectedDocTypeId(e.target.value)}
                        style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', minWidth: '180px' }}
                    >
                        {docTypes.map(dt => (
                            <option key={dt.id} value={dt.id}>
                                {dt.name} ({dt.code})
                            </option>
                        ))}
                    </select>
                </div>

                {currentTemplate ? (
                    <div style={{ display: 'flex', gap: '12px', fontSize: '12px', color: '#64748b' }}>
                        <span>현재 배포 버전: <b style={{ color: '#0369a1' }}>v{currentTemplate.version}</b></span>
                        <span>배포자: <b>{currentTemplate.createdByName}</b></span>
                        <span>배포일시: <b>{new Date(currentTemplate.createdAt).toLocaleDateString()}</b></span>
                    </div>
                ) : (
                    <span style={{ fontSize: '12px', color: '#ea580c', fontWeight: 'bold' }}>
                        ⚠️ 등록된 결재선 템플릿이 없습니다. 단계를 구성한 후 배포해 주십시오.
                    </span>
                )}
            </div>

            {/* 메인 빌더 영역 */}
            {!showHistory ? (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '12px', flex: 1, backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid #e2e8f0', overflowY: 'auto' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderBottom: '1px solid #f1f5f9', paddingBottom: '12px' }}>
                        <span style={{ fontSize: '14px', fontWeight: 'bold', color: '#0f172a' }}>
                            결재 단계 구성 ({steps.length}단계) {!hasEdit && <span style={{ color: '#64748b', fontSize: '12px', fontWeight: 'normal' }}>(조회 전용)</span>}
                        </span>
                        {hasEdit && (
                            <div style={{ display: 'flex', gap: '8px' }}>
                                <button
                                    onClick={() => addStep('APPROVAL')}
                                    style={{ padding: '6px 12px', backgroundColor: '#0f172a', color: '#fff', border: 'none', borderRadius: '4px', fontSize: '12px', fontWeight: 'bold', cursor: 'pointer' }}
                                >
                                    ➕ 결재 단계 추가
                                </button>
                                <button
                                    onClick={() => addStep('AGREEMENT')}
                                    style={{ padding: '6px 12px', backgroundColor: '#475569', color: '#fff', border: 'none', borderRadius: '4px', fontSize: '12px', fontWeight: 'bold', cursor: 'pointer' }}
                                >
                                    ➕ 합의 단계 추가
                                </button>
                                <button
                                    onClick={() => addStep('REFERENCE')}
                                    style={{ padding: '6px 12px', backgroundColor: '#64748b', color: '#fff', border: 'none', borderRadius: '4px', fontSize: '12px', fontWeight: 'bold', cursor: 'pointer' }}
                                >
                                    ➕ 참조 단계 추가
                                </button>
                            </div>
                        )}
                    </div>

                    {steps.length === 0 ? (
                        <div style={{ textAlign: 'center', padding: '60px 0', color: '#94a3b8' }}>
                            결재 단계가 없습니다. 상단의 '단계 추가' 버튼을 눌러 결재선을 구성해 주십시오.
                        </div>
                    ) : (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                            {steps.map((step, idx) => (
                                <div key={idx} style={{
                                    display: 'grid',
                                    gridTemplateColumns: hasEdit ? '70px 100px 140px 1fr 1fr 90px 100px' : '70px 100px 140px 1fr 1fr 90px',
                                    gap: '10px',
                                    alignItems: 'center',
                                    padding: '12px 16px',
                                    backgroundColor: step.stepType === 'REFERENCE' ? '#f8fafc' : '#ffffff',
                                    borderRadius: '8px',
                                    border: '1px solid #e2e8f0',
                                    boxShadow: '0 1px 2px rgba(0,0,0,0.02)'
                                }}>
                                    {/* 순서 */}
                                    <div style={{ textAlign: 'center' }}>
                                        <span style={{
                                            display: 'inline-block',
                                            width: '28px',
                                            height: '28px',
                                            lineHeight: '28px',
                                            borderRadius: '50%',
                                            backgroundColor: step.stepType === 'REFERENCE' ? '#e2e8f0' : '#0f172a',
                                            color: step.stepType === 'REFERENCE' ? '#475569' : '#fff',
                                            fontWeight: 'bold',
                                            fontSize: '12px'
                                        }}>
                                            {step.stepType === 'REFERENCE' ? '참조' : step.stepOrder}
                                        </span>
                                    </div>

                                    {/* 단계 유형 */}
                                    <div>
                                        <select
                                            value={step.stepType}
                                            onChange={(e) => updateStep(idx, 'stepType', e.target.value)}
                                            disabled={!hasEdit}
                                            style={{ width: '100%', padding: '6px', borderRadius: '4px', border: '1px solid #cbd5e1', fontSize: '12px', fontWeight: 'bold', backgroundColor: !hasEdit ? '#f1f5f9' : '#fff' }}
                                        >
                                            <option value="APPROVAL">결재</option>
                                            <option value="AGREEMENT">합의</option>
                                            <option value="REFERENCE">참조</option>
                                        </select>
                                    </div>

                                    {/* 지정 방식 */}
                                    <div>
                                        <select
                                            value={step.assigneeType}
                                            onChange={(e) => updateStep(idx, 'assigneeType', e.target.value)}
                                            disabled={!hasEdit}
                                            style={{ width: '100%', padding: '6px', borderRadius: '4px', border: '1px solid #cbd5e1', fontSize: '12px', backgroundColor: !hasEdit ? '#f1f5f9' : '#fff' }}
                                        >
                                            <option value="SUBMITTER_MANAGER">상신자 부서 직책</option>
                                            <option value="ROLE">부서 역할 마스터</option>
                                            <option value="USER">특정 사용자</option>
                                        </select>
                                    </div>

                                    {/* 부서 / 역할 / 사용자 세부 지정 */}
                                    {step.assigneeType === 'ROLE' ? (
                                        <>
                                            <div>
                                                <select
                                                    value={step.assigneeDepartmentId || ''}
                                                    onChange={(e) => updateStep(idx, 'assigneeDepartmentId', e.target.value)}
                                                    disabled={!hasEdit}
                                                    style={{ width: '100%', padding: '6px', borderRadius: '4px', border: '1px solid #cbd5e1', fontSize: '12px', backgroundColor: !hasEdit ? '#f1f5f9' : '#fff' }}
                                                >
                                                    <option value="">상신자 소속 부서</option>
                                                    {departments.map(d => (
                                                        <option key={d.id} value={d.id}>{d.name} ({d.code})</option>
                                                    ))}
                                                </select>
                                            </div>
                                            <div>
                                                <select
                                                    value={step.assigneeRole || 'DEPT_HEAD'}
                                                    onChange={(e) => updateStep(idx, 'assigneeRole', e.target.value)}
                                                    disabled={!hasEdit}
                                                    style={{ width: '100%', padding: '6px', borderRadius: '4px', border: '1px solid #cbd5e1', fontSize: '12px', backgroundColor: !hasEdit ? '#f1f5f9' : '#fff' }}
                                                >
                                                    <option value="DEPUTY_HEAD">파트장</option>
                                                    <option value="DEPT_HEAD">팀장</option>
                                                    <option value="DIVISION_HEAD">본부장</option>
                                                    {step.assigneeRole === 'TEAM_LEAD' && <option value="TEAM_LEAD">팀 리더(이전 값)</option>}
                                                </select>
                                            </div>
                                        </>
                                    ) : step.assigneeType === 'USER' ? (
                                        <div style={{ gridColumn: 'span 2' }}>
                                            <select
                                                value={step.assigneeUserId || ''}
                                                onChange={(e) => updateStep(idx, 'assigneeUserId', e.target.value)}
                                                disabled={!hasEdit}
                                                style={{ width: '100%', padding: '6px', borderRadius: '4px', border: '1px solid #cbd5e1', fontSize: '12px', backgroundColor: !hasEdit ? '#f1f5f9' : '#fff' }}
                                            >
                                                <option value="">-- 결재자 지정 --</option>
                                                {companyUsers.map(u => (
                                                    <option key={u.id} value={u.id}>
                                                        {u.name} ({u.username}) - {u.department || '부서미지정'}
                                                    </option>
                                                ))}
                                            </select>
                                        </div>
                                    ) : (
                                        <div style={{ gridColumn: 'span 2', fontSize: '12px', color: '#64748b', fontStyle: 'italic', paddingLeft: '8px' }}>
                                            상신자의 회사 및 소속 부서 기준 '부서장'이 상신 시점에 자동 resolve 됩니다.
                                        </div>
                                    )}

                                    {/* 필수 여부 */}
                                    <div style={{ textAlign: 'center' }}>
                                        <label style={{ fontSize: '12px', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '4px', cursor: hasEdit ? 'pointer' : 'default' }}>
                                            <input
                                                type="checkbox"
                                                checked={step.isRequired !== false}
                                                disabled={!hasEdit}
                                                onChange={(e) => updateStep(idx, 'isRequired', e.target.checked)}
                                            />
                                            필수
                                        </label>
                                    </div>

                                    {/* 조작 버튼 */}
                                    {hasEdit && (
                                        <div style={{ display: 'flex', gap: '4px', justifyContent: 'flex-end' }}>
                                            <button
                                                type="button"
                                                disabled={idx === 0}
                                                onClick={() => moveStep(idx, -1)}
                                                style={{ padding: '3px 6px', fontSize: '11px', cursor: idx === 0 ? 'not-allowed' : 'pointer' }}
                                            >
                                                ▲
                                            </button>
                                            <button
                                                type="button"
                                                disabled={idx === steps.length - 1}
                                                onClick={() => moveStep(idx, 1)}
                                                style={{ padding: '3px 6px', fontSize: '11px', cursor: idx === steps.length - 1 ? 'not-allowed' : 'pointer' }}
                                            >
                                                ▼
                                            </button>
                                            <button
                                                type="button"
                                                onClick={() => removeStep(idx)}
                                                style={{ padding: '3px 6px', fontSize: '11px', backgroundColor: '#fee2e2', color: '#b91c1c', border: '1px solid #fca5a5', borderRadius: '4px', cursor: 'pointer' }}
                                            >
                                                ✕
                                            </button>
                                        </div>
                                    )}
                                </div>
                            ))}
                        </div>
                    )}
                </div>
            ) : (
                /* 버전 이력 뷰 */
                <div style={{ flex: 1, backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid #e2e8f0', overflowY: 'auto' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                        <h3 style={{ fontSize: '16px', fontWeight: 'bold', color: '#0f172a', margin: 0 }}>
                            📜 [{selectedDocType?.name}] 결재선 버전 이력
                        </h3>
                        <button
                            onClick={() => setShowHistory(false)}
                            style={{ padding: '6px 12px', fontSize: '12px', borderRadius: '4px', border: '1px solid #cbd5e1', cursor: 'pointer' }}
                        >
                            ← 빌더로 돌아가기
                        </button>
                    </div>

                    <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                        {templateHistory.map(t => (
                            <div key={t.id} style={{
                                padding: '14px 18px', borderRadius: '8px', border: '1px solid #e2e8f0',
                                backgroundColor: t.isCurrent ? '#f0fdf4' : '#f8fafc'
                            }}>
                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                                        <span style={{ fontWeight: 'bold', fontSize: '14px', color: '#0f172a' }}>v{t.version}</span>
                                        {t.isCurrent && (
                                            <span style={{ fontSize: '11px', padding: '2px 6px', backgroundColor: '#dcfce7', color: '#15803d', fontWeight: 'bold', borderRadius: '4px' }}>
                                                현재 사용 중
                                            </span>
                                        )}
                                    </div>
                                    <span style={{ fontSize: '12px', color: '#64748b' }}>
                                        배포자: {t.createdByName} | 배포일: {new Date(t.createdAt).toLocaleString()}
                                    </span>
                                </div>
                                <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                                    {t.steps.map((st, i) => (
                                        <span key={i} style={{ padding: '3px 8px', backgroundColor: '#e2e8f0', borderRadius: '4px', fontSize: '11px', color: '#334155' }}>
                                            {st.stepOrder}단계: {st.stepType} ({st.assigneeType === 'SUBMITTER_MANAGER' ? '상신자 부서장' : st.assigneeRole || st.assigneeUserName})
                                        </span>
                                    ))}
                                </div>
                            </div>
                        ))}
                    </div>
                </div>
            )}
        </div>
    );
};

export default ApprovalTemplateBuilderPage;
