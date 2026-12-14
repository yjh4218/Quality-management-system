/**
 * @fileoverview 제조사(협력사) 정보 관리 페이지 컴포넌트
 * @description
 * - 기능: 제조사 마스터 목록 조회(AG Grid), 다중 키워드 통합 검색, 신규 등록 및 수정 Drawer 연동, 삭제, 제조사 품질 등급 스코어카드 모달 조회를 제공합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 전체 제조사 마스터 목록을 조회합니다.
 * - 권한: `usePermissions(user)`를 통해 `manufacturers` 리소스의 편집(`canEdit`) 및 삭제(`canDelete`) 권한을 검사합니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링되며 `isActive` prop과 `useGridTabRecovery(gridRef, isActive)`를 통해 탭 전환 시 AG Grid 레이아웃을 복구합니다.
 * - 스타일링: Tailwind CSS 미사용 — index.css/MUI sx/인라인 style 전용 (본 컴포넌트는 `index.css` 클래스, 인라인 `style` 속성, AG Grid 기본 스타일 사용).
 * @api
 * - `getManufacturers()` (GET): 제조사 목록 조회
 * - `deleteManufacturer(id)` (DELETE): 제조사 삭제
 * - `getManufacturerScorecard(id)` (GET): 제조사 품질 등급 스코어카드 조회
 * @related
 * - `./api.js`: 제조사 및 스코어카드 API 함수
 * - `./ManufacturerDrawer.jsx`: 제조사 등록/수정 Drawer 컴포넌트
 * - `./ManufacturerCategoryPage.jsx`: 제조사 구분 관리 페이지
 * - `./usePermissions.js`: 권한 체크 훅
 * - `./hooks/useGridTabRecovery.js`: MDI 탭 전환 시 그리드 복구 훅
 */
import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { getManufacturers, deleteManufacturer, getManufacturerScorecard } from './api';
import ManufacturerDrawer from './ManufacturerDrawer';
import { usePermissions } from './usePermissions';
import { toast } from 'react-toastify';
import { matchesMultiFieldTokens } from './utils/searchUtils';
import useGridTabRecovery from './hooks/useGridTabRecovery';
import CommonLoadingView from './components/common/CommonLoadingView';
import { finishLoadingAfterPaint } from './hooks/useDataLoading';

/**
 * 제조사 정보 관리 페이지 컴포넌트.
 * [디자인 표준화] 제품코드 마스터의 20px 여백 및 표준 그리드 레이아웃을 적용했습니다.
 * [UX 개선] 기존 카드 형태에서 Ag-Grid 기반의 데이터 중심 레이아웃으로 전환하여 대량의 협력사 정보를 효율적으로 관리합니다.
 * @param {Object} props
 * @param {Object} props.user - 현재 로그인 사용자 객체
 * @param {boolean} [props.isActive=true] - MDI 탭 활성화 여부
 */
const ManufacturerManagementPage = ({ user, isActive = true }) => {
    // 그리드 참조 및 MDI 탭 복구 훅
    const gridRef = useRef(null);
    useGridTabRecovery(gridRef, isActive);
    // 리소스 권한(편집/삭제) 확인
    const { canEdit: checkEdit, canDelete: checkDelete } = usePermissions(user);
    const canEdit = checkEdit('manufacturers');
    const canDelete = checkDelete('manufacturers');
    // 제조사 목록, 선택된 제조사, Drawer/스코어카드 모달 및 통합 검색 상태
    const [rowData, setRowData] = useState([]);
    const [selectedManufacturer, setSelectedManufacturer] = useState(null);
    const [isDrawerOpen, setIsDrawerOpen] = useState(false);
    const [loading, setLoading] = useState(true);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [scorecardData, setScorecardData] = useState(null);
    const [isScorecardOpen, setIsScorecardOpen] = useState(false);

    /**
     * 선택한 제조사의 품질 등급 스코어카드 데이터를 조회하여 모달을 엽니다.
     * @param {Object} mfr - 선택된 제조사 객체
     */
    const handleShowScorecard = async (mfr) => {
        try {
            // 1. 제조사 스코어카드 API 호출 및 모달 표시
            const res = await getManufacturerScorecard(mfr.id);
            setScorecardData(res.data);
            setIsScorecardOpen(true);
        } catch (error) {
            // 2. 조회 실패 시 에러 토스트 표시
            toast.error("품질 등급 스코어카드를 불러오지 못했습니다.");
        }
    };

    /**
     * 전체 제조사 마스터 목록을 서버에서 조회하여 그리드 데이터에 반영합니다.
     */
    const fetchManufacturers = useCallback(async () => {
        try {
            // 1. 로딩 상태 활성화 및 제조사 목록 API 호출
            setLoading(true);
            const res = await getManufacturers();
            setRowData(res.data);
        } catch (error) {
            // 2. 조회 실패 시 에러 토스트 표시
            toast.error("제조사 정보를 불러오지 못했습니다.");
        } finally {
            // 3. 브라우저 페인트 완료 후 로딩 스피너 종료
            finishLoadingAfterPaint(setLoading);
        }
    }, []);

    // 다중 필드 토큰 기반 클라이언트 통합 검색 필터링
    const filteredRowData = useMemo(() => {
        if (!quickFilterText) return rowData;
        return rowData.filter(item =>
            matchesMultiFieldTokens(
                [item.name, item.code, item.businessNumber, item.contactPerson, item.email, item.phone, item.category],
                quickFilterText
            )
        );
    }, [rowData, quickFilterText]);

    /**
     * 컴포넌트 마운트 시 제조사 마스터 목록을 초기 로드합니다.
     */
    useEffect(() => {
        fetchManufacturers();
    }, [fetchManufacturers]);

    /**
     * AG Grid 행 더블클릭 시 해당 제조사 상세 수정 Drawer를 엽니다.
     * @param {Object} params - AG Grid 행 더블클릭 이벤트 파라미터
     */
    const handleRowDoubleClicked = (params) => {
        // 1. 선택된 제조사 데이터 바인딩 후 Drawer 오픈
        setSelectedManufacturer(params.data);
        setIsDrawerOpen(true);
    };

    /**
     * 신규 제조사 등록을 위해 빈 상태로 Drawer를 엽니다.
     */
    const handleAddClick = () => {
        // 1. 선택 제조사 초기화 후 Drawer 오픈
        setSelectedManufacturer(null);
        setIsDrawerOpen(true);
    };

    /**
     * 확인창 이후 제조사 정보를 삭제하고 목록을 새로고침합니다.
     * @param {number} id - 삭제할 제조사 ID
     */
    const handleDelete = async (id) => {
        // 1. 사용자 삭제 확인창 검증
        if (!window.confirm("정말 이 제조사 정보를 삭제하시겠습니까? 관련 데이터가 존재할 경우 오류가 발생할 수 있습니다.")) return;
        try {
            // 2. 제조사 삭제 API 호출 및 목록 새로고침
            await deleteManufacturer(id);
            toast.success("제조사 정보가 삭제되었습니다.");
            fetchManufacturers();
        } catch (error) {
            toast.error("삭제 실패: 관련 데이터가 존재할 수 있습니다.");
        }
    };

    const columnDefs = useMemo(() => [
        {
            field: "identificationCode",
            headerName: "식별 코드",
            width: 170,
            filter: true,
            pinned: 'left',
            valueGetter: (params) => params.data?.identificationCode || params.data?.manufacturerCode || '',
            cellRenderer: (params) => {
                const code = params.value;
                if (!code) return <span style={{ color: '#94a3b8' }}>-</span>;
                return (
                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px', height: '100%' }}>
                        <span style={{ fontFamily: 'monospace', fontWeight: 700, color: '#0f172a' }}>{code}</span>
                        <button
                            type="button"
                            title="식별코드 복사"
                            onClick={(e) => {
                                e.stopPropagation();
                                navigator.clipboard?.writeText(code);
                                toast.success(`식별코드(${code})가 복사되었습니다.`);
                            }}
                            style={{
                                border: '1px solid #cbd5e1',
                                background: '#f8fafc',
                                borderRadius: '4px',
                                padding: '1px 6px',
                                fontSize: '11px',
                                cursor: 'pointer',
                                color: '#334155'
                            }}
                        >
                            복사
                        </button>
                    </div>
                );
            }
        },
        { field: "name", headerName: "제조사 명칭", flex: 1, filter: true, cellStyle: { fontWeight: '800', color: '#1a202c' } },
        { field: "category", headerName: "구분", width: 130, filter: true,
          cellRenderer: (params) => <span className="badge primary">{params.value || '미분류'}</span>
        },
        { field: "contactPerson", headerName: "담당자", width: 130, filter: true },
        { field: "phoneNumber", headerName: "연락처", width: 160, filter: true },
        { field: "email", headerName: "이메일", width: 200, filter: true },
        {
            headerName: "품질 등급 및 관리",
            width: 230,
            sortable: false,
            filter: false,
            pinned: 'right',
            cellRenderer: (params) => (
                <div style={{ display: 'flex', gap: '8px', justifyContent: 'center', height: '100%', alignItems: 'center' }}>
                    <button
                        className="secondary"
                        onClick={() => handleShowScorecard(params.data)}
                        style={{ padding: '4px 12px', fontSize: '12px', fontWeight: '800', backgroundColor: '#eff6ff', color: '#1d4ed8', border: '1px solid #bfdbfe' }}
                    >
                        💯 등급
                    </button>
                    <button
                        className="secondary"
                        onClick={() => { setSelectedManufacturer(params.data); setIsDrawerOpen(true); }}
                        style={{ padding: '4px 12px', fontSize: '12px', fontWeight: '800' }}
                    >
                        수정
                    </button>
                    <button
                        className="secondary"
                        onClick={() => handleDelete(params.data.id)}
                        style={{ padding: '4px 12px', fontSize: '12px', fontWeight: '800', color: '#e53e3e', background: '#fff5f5' }}
                        disabled={!canDelete}
                    >
                        삭제
                    </button>
                </div>
            )
        }
    ], [canDelete]);

    if (loading && rowData.length === 0) return (
        <div className="global-loading-overlay">
            <div className="spinner-ring"></div>
            <div className="loading-text">협력사 마스터 데이터를 동기화 중입니다...</div>
        </div>
    );

    return (
        <div style={{ padding: '20px', height: '100%', display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>
            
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
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            🏭 제조사 정보 관리
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button 
                            className="primary" 
                            onClick={handleAddClick} 
                            style={{ 
                                padding: '10px 24px', 
                                borderRadius: '10px', 
                                fontWeight: '800', 
                                backgroundColor: '#2563eb',
                                color: '#fff',
                                border: 'none',
                                cursor: canEdit ? 'pointer' : 'not-allowed',
                                opacity: canEdit ? 1 : 0.5
                            }} 
                            disabled={!canEdit}
                        >
                            ➕ 신규 제조사 등록
                        </button>
                    </div>
                </div>

                {/* 2단계: 핵심 제어 (중단) */}
                <div style={{ 
                    display: 'flex', 
                    justifyContent: 'space-between', 
                    width: '100%', 
                    alignItems: 'center', 
                    padding: '12px 0', 
                    borderTop: '1px solid #f1f5f9',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div style={{ color: '#64748b', fontSize: '13px' }}>
                        협력사별 인증 서류, 담당자 인적사항 및 제조 역량을 통합 관리합니다.
                    </div>
                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button 
                            className="outline" 
                            onClick={() => alert("제조사 목록 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                        <button 
                            className="primary" 
                            onClick={fetchManufacturers} 
                            style={{ backgroundColor: '#2563eb', padding: '10px 24px', fontWeight: 'bold', fontSize: '14px' }}
                        >
                            🔍 조회
                        </button>
                        <button 
                            className="outline" 
                            onClick={() => setQuickFilterText('')} 
                            style={{ padding: '10px 16px', fontSize: '14px' }}
                        >
                            ♻️ 초기화
                        </button>
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏭 제조사 다중 검색 (쉼표[,] 또는 띄어쓰기 구분)</label>
                        <div style={{ position: 'relative' }}>
                            <input
                                type="text"
                                placeholder="예: 콜마, 화장품 또는 신우 003"
                                value={quickFilterText}
                                onChange={(e) => setQuickFilterText(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && fetchManufacturers()}
                                style={{ width: '100%', padding: '8px 36px 8px 12px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', height: '38px' }}
                            />
                            <span style={{ position: 'absolute', right: '10px', top: '50%', transform: 'translateY(-50%)', color: '#94a3b8', fontSize: '14px' }}>🔍</span>
                        </div>
                    </div>
                </div>
            </div>

            {/* 데이터 카드 */}
            <div className="card" style={{ padding: '24px', borderRadius: '16px', flex: 1, display: 'flex', flexDirection: 'column', background: 'white', border: '1px solid #e2e8f0' }}>
                <div style={{ marginBottom: '15px', fontWeight: '800', fontSize: '14px', color: '#64748b' }}>
                    등록된 제조사 수: <span style={{ color: '#2563eb' }}>{filteredRowData.length}</span> / 전체 {rowData.length}건
                </div>
                <div className="ag-theme-alpine" style={{ position: 'relative', flex: 1, width: '100%' }}>
                    {loading && isActive && (
                        <CommonLoadingView variant="page" message="데이터를 조회하고 정리하는 중입니다..." />
                    )}
                    <AgGridReact
                        theme="legacy"
                        ref={gridRef}
                        rowHeight={54}
                        rowData={rowData}
                        columnDefs={columnDefs}
                        pagination={true}
                        paginationPageSize={50}
                        quickFilterText={quickFilterText}
                        animateRows={true}
                        onRowDoubleClicked={handleRowDoubleClicked}
                    />
                </div>
            </div>

            {isDrawerOpen && (
                <ManufacturerDrawer
                    manufacturer={selectedManufacturer}
                    onClose={(saved) => {
                        setIsDrawerOpen(false);
                        if (saved) fetchManufacturers();
                    }}
                    canEdit={canEdit}
                />
            )}

            {isScorecardOpen && scorecardData && (
                <div className="drawer-overlay" onClick={(e) => e.target === e.currentTarget && setIsScorecardOpen(false)} style={{ zIndex: 1100 }}>
                    <div style={{
                        background: '#ffffff', width: '400px', padding: '30px', borderRadius: '16px',
                        margin: 'auto', display: 'flex', flexDirection: 'column', gap: '20px',
                        boxShadow: '0 20px 25px -5px rgba(0,0,0,0.1), 0 10px 10px -5px rgba(0,0,0,0.04)',
                        border: '1px solid #e2e8f0', animation: 'fadeIn 0.2s ease-out'
                    }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderBottom: '1px solid #e2e8f0', paddingBottom: '15px' }}>
                            <h3 style={{ margin: 0, fontSize: '18px', fontWeight: '800', color: '#1e293b' }}>
                                🏭 품질 등급 스코어카드
                            </h3>
                            <button onClick={() => setIsScorecardOpen(false)} style={{ fontSize: '24px', border: 'none', background: 'none', cursor: 'pointer', color: '#94a3b8' }}>&times;</button>
                        </div>

                        <div style={{ textAlign: 'center', padding: '20px 0', backgroundColor: '#f8fafc', borderRadius: '12px', border: '1px solid #f1f5f9' }}>
                            <div style={{ fontSize: '13px', color: '#64748b', fontWeight: 'bold' }}>{scorecardData.manufacturerName}</div>
                            <div style={{ fontSize: '72px', fontWeight: '900', color: 
                                scorecardData.grade === 'A' ? '#10b981' : 
                                scorecardData.grade === 'B' ? '#3b82f6' : 
                                scorecardData.grade === 'C' ? '#f59e0b' : '#ef4444',
                                margin: '10px 0', textShadow: '0 4px 6px rgba(0,0,0,0.05)'
                            }}>
                                {scorecardData.grade}
                            </div>
                            <div style={{ fontSize: '15px', fontWeight: '800', color: '#334155' }}>
                                종합 점수: {scorecardData.finalScore.toFixed(1)} / 100 점
                            </div>
                        </div>

                        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid #f1f5f9', paddingBottom: '8px' }}>
                                <span style={{ color: '#64748b', fontSize: '13px', fontWeight: '600' }}>평가 대상 감사 수</span>
                                <span style={{ color: '#1e293b', fontSize: '13px', fontWeight: '800' }}>{scorecardData.auditCount} 건</span>
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid #f1f5f9', paddingBottom: '8px' }}>
                                <span style={{ color: '#64748b', fontSize: '13px', fontWeight: '600' }}>감사 평균 점수 (기본점)</span>
                                <span style={{ color: '#1e293b', fontSize: '13px', fontWeight: '800' }}>{scorecardData.averageAuditScore.toFixed(1)} 점</span>
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid #f1f5f9', paddingBottom: '8px' }}>
                                <span style={{ color: '#64748b', fontSize: '13px', fontWeight: '600' }}>최근 1개년 클레임 건수</span>
                                <span style={{ color: '#ef4444', fontSize: '13px', fontWeight: '800' }}>{scorecardData.claimCount} 건</span>
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid #f1f5f9', paddingBottom: '8px' }}>
                                <span style={{ color: '#64748b', fontSize: '13px', fontWeight: '600' }}>클레임 누적 감점</span>
                                <span style={{ color: '#ef4444', fontSize: '13px', fontWeight: '800' }}>-{scorecardData.claimDeduction.toFixed(1)} 점</span>
                            </div>
                        </div>

                        <div style={{ fontSize: '11px', color: '#94a3b8', lineHeight: '1.4', background: '#f8fafc', padding: '12px', borderRadius: '8px' }}>
                            💡 <b>평가 기준</b>: 감사 평균 점수를 기본점으로 하되, 최근 1년 내 발생한 CX 품질 클레임 1건당 2점을 감점 처리합니다 (클레임 최대 감점 한도는 -30점입니다).
                        </div>

                        <button className="primary" onClick={() => setIsScorecardOpen(false)} style={{ padding: '12px', borderRadius: '8px', fontWeight: 'bold' }}>
                            확인
                        </button>
                    </div>
                </div>
            )}
        </div>
    );
};

export default ManufacturerManagementPage;
