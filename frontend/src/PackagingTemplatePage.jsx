/**
 * @fileoverview 포장공정 마스터 템플릿 관리 페이지 컴포넌트
 * @description
 * - 기능: 포장 제형(`PRODUCT_TYPE_LABELS`)별 표준 포장 공정 및 단계별 작업 가이드 템플릿을 AG Grid로 조회하고, 신규 등록 및 수정/조회 Drawer(`TemplateRegistrationDrawer`)를 연동합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 전체 포장공정 마스터 템플릿(기간없음)을 조회합니다.
 * - 권한: `usePermissions(user)`를 통해 `packagingTemplates` 리소스의 편집(`canEdit` -> `canManageBatch`) 권한을 검사합니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링되며 `isActive` prop과 `useGridTabRecovery(gridRef, isActive)`를 통해 탭 전환 시 그리드 레이아웃을 복구합니다.
 * - 스타일링: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용).
 * @api
 * - `api.getMasterTemplates()` (GET): 포장공정 마스터 템플릿 목록 조회
 * @related
 * - `./api.js`: 포장공정 템플릿 조회 API 함수
 * - `./TemplateRegistrationDrawer.jsx`: 포장공정 템플릿 등록/수정 Drawer 컴포넌트
 * - `./usePermissions.js`: 권한 체크 훅
 * - `./hooks/useGridTabRecovery.js`: MDI 탭 전환 시 그리드 복구 훅
 */
import React, { useState, useEffect, useMemo, useRef } from 'react';
import { AgGridReact } from 'ag-grid-react';
import * as api from './api';
import { toast } from 'react-toastify';
import TemplateRegistrationDrawer from './TemplateRegistrationDrawer';
import { usePermissions } from './usePermissions';
import useGridTabRecovery from './hooks/useGridTabRecovery';
import SearchActionButtons from './components/common/SearchActionButtons';

const PRODUCT_TYPE_LABELS = {
    'PET_REGULAR': 'PET병 - 막캡',
    'PET_ONE_TOUCH': 'PET병 - 원터치캡',
    'TUBE': '튜브 형태',
    'MASK': '마스크',
    'PAD_PP': '패드 - PP용기',
    'PAD_POUCH': '패드 - 파우치',
    'GLASS': '유리(초자)',
    'PET_SERUM': 'PET병 - 세럼(헤비브로우)',
    'ETC': '기타'
};

const PackagingTemplatePage = ({ user, isActive = true }) => {
    // 그리드 참조 및 MDI 탭 복구 훅
    const gridRef = useRef(null);
    useGridTabRecovery(gridRef, isActive);
    // 포장공정 템플릿 편집 권한 확인
    const { canEdit: canEditFn } = usePermissions(user);
    const canManageBatch = canEditFn('packagingTemplates');
    
    // 템플릿 목록, 빠른 검색어, Drawer 오픈 여부 및 선택된 템플릿 상태
    const [templates, setTemplates] = useState([]);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [isDrawerOpen, setIsDrawerOpen] = useState(false);
    const [selectedTemplate, setSelectedTemplate] = useState(null);

    /**
     * 컴포넌트 마운트 시 포장공정 마스터 템플릿 목록을 초기 로드합니다.
     */
    useEffect(() => {
        fetchTemplates();
    }, []);

    /**
     * 전체 포장공정 마스터 템플릿 목록을 서버에서 조회합니다.
     */
    const fetchTemplates = async () => {
        try {
            // 1. 마스터 템플릿 조회 API 호출 및 상태 반영
            const res = await api.getMasterTemplates();
            setTemplates(res.data);
        } catch (error) {
            // 2. 조회 실패 시 에러 토스트 표시
            toast.error("템플릿 데이터를 불러오지 못했습니다.");
        }
    };

    /**
     * 신규 포장공정 템플릿 등록을 위해 빈 상태로 Drawer를 엽니다.
     */
    const handleCreateNew = () => {
        // 1. 선택 템플릿 초기화 후 Drawer 오픈
        setSelectedTemplate(null);
        setIsDrawerOpen(true);
    };

    /**
     * 선택한 포장공정 템플릿을 수정하거나 조회하기 위해 Drawer를 엽니다.
     * @param {Object} template - 선택된 템플릿 객체
     */
    const handleEdit = (template) => {
        // 1. 선택 템플릿 바인딩 후 Drawer 오픈
        setSelectedTemplate(template);
        setIsDrawerOpen(true);
    };



    const colDefs = useMemo(() => [
        { 
            headerName: "포장 제형", 
            width: 180, 
            pinned: 'left',
            valueGetter: p => PRODUCT_TYPE_LABELS[p.data.productType] || p.data.productType,
            cellStyle: { fontWeight: 'bold', color: '#2b6cb0' },
            filter: true
        },
        {
            headerName: "공정 단계 요약",
            flex: 1,
            minWidth: 400,
            cellRenderer: p => {
                if (!p.data.steps || p.data.steps.length === 0) {
                    return <span style={{ color: '#cbd5e0', fontSize: '13px' }}>설정된 공정 단계가 없습니다.</span>;
                }
                return (
                    <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', alignItems: 'center', height: '100%', padding: '5px 0' }}>
                        {p.data.steps.map(step => (
                            <span key={step.id} style={{ background: '#ebf8ff', padding: '4px 8px', borderRadius: '4px', fontSize: '12px', color: '#2b6cb0', lineHeight: 'normal' }}>
                                Step {step.stepNumber}: {step.instruction.length > 25 ? step.instruction.substring(0, 25) + '...' : step.instruction}
                            </span>
                        ))}
                    </div>
                );
            }
        },
        { 
            headerName: "단계 수", 
            width: 100,
            valueGetter: p => p.data.steps?.length || 0,
            cellStyle: { textAlign: 'center', fontWeight: 'bold', color: '#4a5568' }
        },
        {
            headerName: "관리",
            width: 100,
            pinned: 'right',
            cellRenderer: p => (
                <button 
                    className="outline" 
                    style={{ padding: '4px 12px', fontSize: '12px' }} 
                    onClick={() => handleEdit(p.data)}
                >
                    {canManageBatch ? '수정' : '조회'}
                </button>
            ),
            cellStyle: { textAlign: 'center' }
        }
    ], []);

    return (
        <div style={{ padding: '20px', height: '100%', width: '100%', minWidth: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>
            
            {/* 3단계 표준 헤더 레이아웃 */}
            <div className="page-header-standard" style={{ 
                marginBottom: '20px', 
                flexDirection: 'column', 
                alignItems: 'flex-start', 
                gap: '12px',
                padding: '24px',
                backgroundColor: '#fff',
                borderRadius: '16px',
                boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.1), 0 2px 4px -1px rgba(0, 0, 0, 0.06)',
                border: '1px solid #f1f5f9'
            }}>
                {/* 1단계: 생성 및 연동 (최상단) */}
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            📋 포장공정 템플릿 관리
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button 
                            className="primary" 
                            onClick={handleCreateNew} 
                            style={{ 
                                padding: '10px 24px', 
                                borderRadius: '10px', 
                                fontWeight: '800', 
                                backgroundColor: '#2563eb',
                                color: '#fff',
                                border: 'none',
                                cursor: canManageBatch ? 'pointer' : 'not-allowed',
                                opacity: canManageBatch ? 1 : 0.5
                            }} 
                            disabled={!canManageBatch}
                        >
                            ➕ 신규 템플릿 등록
                        </button>
                    </div>
                </div>

                {/* 2단계: 핵심 제어 (중단) */}
                <div style={{ 
                    display: 'flex', 
                    justifyContent: 'space-between', 
                    width: '100%', 
                    alignItems: 'center', 
                    gap: '12px',
                    flexWrap: 'wrap',
                    padding: '12px 0', 
                    borderTop: '1px solid #f1f5f9',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div className="qms-action-bar" style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button 
                            className="outline" 
                            onClick={() => alert("포장 템플릿 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '13.5px', padding: '8px 16px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                    </div>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        제품 제형별 표준 포장 공정 및 단계별 작업 가이드를 관리합니다.
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔍 템플릿 검색</label>
                        <div style={{ position: 'relative' }}>
                            <input
                                type="text"
                                placeholder="포장 제형 또는 공정 단계 검색..."
                                value={quickFilterText}
                                onChange={(e) => setQuickFilterText(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && fetchTemplates()}
                                style={{ width: '100%', padding: '8px 36px 8px 12px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', height: '38px' }}
                            />
                            <span style={{ position: 'absolute', right: '10px', top: '50%', transform: 'translateY(-50%)', color: '#94a3b8', fontSize: '14px' }}>🔍</span>
                        </div>
                    </div>
                </div>
                <SearchActionButtons
                    onSearch={fetchTemplates}
                    onReset={() => setQuickFilterText('')}
                />
            </div>

            {/* 데이터 카드 */}
            <div className="card" style={{ padding: '24px', borderRadius: '16px', flex: 1, minHeight: 0, minWidth: 0, width: '100%', overflow: 'hidden', display: 'flex', flexDirection: 'column', background: 'white', border: '1px solid #e2e8f0' }}>
                <div style={{ marginBottom: '15px', fontWeight: '800', fontSize: '14px', color: '#64748b' }}>
                    등록된 템플릿 수: <span style={{ color: '#2563eb' }}>{templates.length}</span> 건
                </div>
                <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', minWidth: 0, minHeight: 0, overflow: 'hidden' }}>
                    <AgGridReact theme="legacy"
                        ref={gridRef}
                        rowData={templates} 
                        columnDefs={colDefs} 
                        rowHeight={54}
                        quickFilterText={quickFilterText}
                        animateRows={true}
                        onRowDoubleClicked={(e) => {
                            if (e?.data) handleEdit(e.data);
                        }}
                    />
                </div>
            </div>

            {isDrawerOpen && (
                <TemplateRegistrationDrawer 
                    template={selectedTemplate} 
                    onClose={(saved) => {
                        setIsDrawerOpen(false);
                        if (saved) fetchTemplates();
                    }}
                    user={user}
                />
            )}
        </div>
    );
};

export default PackagingTemplatePage;
