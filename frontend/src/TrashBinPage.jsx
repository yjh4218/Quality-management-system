/**
 * @fileoverview [기능 정의] 소프트 삭제(`is_deleted = true`)된 품목·제조사·문서 등 시스템 데이터를 조회하고 복구하거나 영구 삭제하는 휴지통 관리 페이지입니다.
 * @description
 * - 주요 역할: 소프트 삭제된 항목 목록 조회, 단건 복구(`handleRestore`), 영구 삭제(`handleHardDelete`) 기능을 제공합니다.
 * - 날짜 범위 정책: 별도의 기간 필터 없이 현재 휴지통에 보관 중인 전체 삭제 항목을 조회합니다 (기간없음).
 * - 권한: `usePermissions(user)`의 `isAdmin` 플래그를 기준으로 영구 삭제(`hardDeleteTrashItem`) 버튼을 관리자 전용으로 제어합니다.
 * - 스타일링: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용).
 * @api `getTrashItems`, `restoreTrashItem`, `hardDeleteTrashItem` (`/api/admin/trash/**`)
 * @related `usePermissions`, `AgGridReact`, `LogManagementPage.jsx`
 */
import React, { useState, useEffect, useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { getTrashItems, restoreTrashItem, hardDeleteTrashItem } from './api';
import { toast } from 'react-toastify';
import { usePermissions } from './usePermissions';
import SearchActionButtons from './components/common/SearchActionButtons';

const TrashBinPage = ({ user }) => {
    // 휴지통 그리드 데이터, 빠른 검색어, 로딩 상태 및 관리자 권한 여부
    const [rowData, setRowData] = useState([]);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [loading, setLoading] = useState(false);
    const { isAdmin, canDelete } = usePermissions(user);
    const canRestore = canDelete('trashBin');

    // 최초 마운트 시 휴지통 보관 목록 로드
    useEffect(() => {
        loadTrashItems();
    }, []);

    /**
     * 서버에서 소프트 삭제된 휴지통 항목 전체 목록을 조회합니다.
     */
    const loadTrashItems = async () => {
        // 1. 로딩 상태 활성화 및 휴지통 API 호출
        setLoading(true);
        try {
            const res = await getTrashItems();
            // 2. 응답 데이터 그리드 상태 반영
            setRowData(res.data || []);
        } catch (error) {
            // 3. 조회 실패 시 토스트 오류 안내
            toast.error("휴지통 내역을 불러오는데 실패했습니다.");
        } finally {
            setLoading(false);
        }
    };

    /**
     * 소프트 삭제된 특정 엔티티를 원래 상태로 복구합니다.
     * @param {string} entityType - 엔티티 유형 (PRODUCT, INBOUND, AUDIT, CLAIM, MANUFACTURER 등)
     * @param {number|string} id - 복구 대상 레코드 ID
     */
    const handleRestore = async (entityType, id) => {
        // 1. 사용자 확인창 검증
        if (!window.confirm("선택한 항목을 복구하시겠습니까?")) return;
        
        try {
            // 2. 복구 API 호출 및 성공 안내
            await restoreTrashItem(entityType, id);
            toast.success("항목이 성공적으로 복구되었습니다.");
            // 3. 휴지통 목록 재조회
            loadTrashItems();
        } catch (error) {
            const msg = error.response?.data?.message || error.response?.data?.error || "복구 중 오류가 발생했습니다.";
            toast.error(`복구 실패: ${msg}`);
        }
    };

    /**
     * 휴지통 항목을 DB에서 영구 삭제(Hard Delete)합니다. (관리자 전용)
     * @param {string} entityType - 엔티티 유형
     * @param {number|string} id - 영구 삭제 대상 레코드 ID
     */
    const handleHardDelete = async (entityType, id) => {
        // 1. 되돌릴 수 없는 작업에 대한 사용자 최종 확인
        if (!window.confirm("정말로 이 항목을 영구적으로 삭제하시겠습니까? 이 작업은 되돌릴 수 없습니다.")) return;

        try {
            // 2. 영구 삭제 API 호출 및 완료 알림
            await hardDeleteTrashItem(entityType, id);
            toast.success("항목이 영구 삭제되었습니다.");
            // 3. 휴지통 목록 재조회
            loadTrashItems();
        } catch (error) {
            const msg = error.response?.data?.message || error.response?.data?.error || "영구 삭제 중 오류가 발생했습니다.";
            toast.error(`영구 삭제 실패: ${msg}`);
        }
    };

    const colDefs = useMemo(() => [
        { 
            headerName: '유형', 
            field: 'entityType', 
            width: 150,
            cellRenderer: (p) => {
                const types = {
                    'PRODUCT': '📦 제품',
                    'INBOUND': '📥 입고품질',
                    'AUDIT': '📸 생산감리',
                    'CLAIM': '🔍 클레임',
                    'MANUFACTURER': '🏭 제조사',
                    'MANUFACTURER_AUDIT': '📝 제조사 Audit'
                };
                return types[p.value] || p.value;
            }
        },
        { headerName: '식별코드', field: 'identifier', width: 200 },
        { headerName: '내용/명칭', field: 'displayTitle', width: 350, flex: 1 },
        { 
            headerName: '삭제일시', 
            field: 'deletedAt', 
            width: 180,
            valueFormatter: p => p.value ? p.value.replace('T', ' ').substring(0, 19) : '-'
        },
        { 
            headerName: '삭제자', 
            field: 'deletedBy', 
            width: 150,
            valueFormatter: p => p.value || '시스템'
        },
        {
            headerName: '관리',
            width: 180,
            sortable: false,
            filter: false,
            cellRenderer: (p) => (
                <div style={{ display: 'flex', gap: '8px', alignItems: 'center', height: '100%' }}>
                    {canRestore && (isAdmin || !['PRODUCT', 'MANUFACTURER'].includes(p.data.entityType)) && <button 
                        onClick={() => handleRestore(p.data.entityType, p.data.id)} 
                        className="secondary" 
                        style={{ padding: '2px 10px', fontSize: '11px', backgroundColor: '#f0fdf4', color: '#16a34a', border: '1px solid #bbf7d0' }}
                    >
                        🔄 복구
                    </button>}
                    {isAdmin && (
                        <button 
                            onClick={() => handleHardDelete(p.data.entityType, p.data.id)} 
                            className="danger" 
                            style={{ padding: '2px 10px', fontSize: '11px', backgroundColor: '#fef2f2', color: '#dc2626', border: '1px solid #fecaca' }}
                        >
                            🗑️ 영구삭제
                        </button>
                    )}
                </div>
            )
        }
    ], [isAdmin, canRestore]);

    return (
        <div style={{ padding: '20px', height: '100%', width: '100%', minWidth: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>
            
            {/* 2단계 표준 헤더 레이아웃 */}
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
                            🗑️ 데이터 복구 (휴지통)
                        </h2>
                    </div>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button 
                            className="outline" 
                            onClick={loadTrashItems} 
                            disabled={loading}
                            style={{ padding: '10px 20px', borderRadius: '10px', fontWeight: '800', backgroundColor: '#f8fafc', color: '#475569', border: '1px solid #e2e8f0', opacity: loading ? 0.6 : 1 }}
                        >
                            {loading ? '⏳...' : '🔄 새로고침'}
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
                            onClick={() => alert("휴지통 내역 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '13.5px', padding: '8px 16px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                    </div>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        소프트 삭제된 데이터를 확인하고 복구하거나 영구적으로 삭제할 수 있습니다.
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🗑️ 삭제 내역 검색</label>
                        <div style={{ position: 'relative' }}>
                            <input
                                type="text"
                                placeholder="식별코드, 명칭, 삭제자 검색..."
                                value={quickFilterText}
                                onChange={(e) => setQuickFilterText(e.target.value)}
                                style={{ width: '100%', padding: '8px 36px 8px 12px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', height: '38px' }}
                                onKeyDown={(e) => e.key === 'Enter' && loadTrashItems()}
                            />
                            <span style={{ position: 'absolute', right: '10px', top: '50%', transform: 'translateY(-50%)', color: '#94a3b8', fontSize: '14px' }}>🔍</span>
                        </div>
                    </div>
                </div>
                <SearchActionButtons
                    onSearch={loadTrashItems}
                    onReset={() => setQuickFilterText('')}
                    loading={loading}
                />
            </div>

            {/* 데이터 카드 */}
            <div className="card" style={{ padding: '24px', borderRadius: '16px', flex: 1, minHeight: 0, minWidth: 0, width: '100%', overflow: 'hidden', display: 'flex', flexDirection: 'column', background: 'white', border: '1px solid #e2e8f0' }}>
                <div style={{ marginBottom: '15px', fontWeight: '800', fontSize: '14px', color: '#64748b' }}>
                    휴지통 보관 수: <span style={{ color: '#2563eb' }}>{rowData.length}</span> 건
                </div>
                <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', minWidth: 0, minHeight: 0, overflow: 'hidden' }}>
                    <AgGridReact
                        theme="legacy"
                        rowHeight={54}
                        rowData={rowData}
                        columnDefs={colDefs}
                        pagination={true}
                        paginationPageSize={50}
                        quickFilterText={quickFilterText}
                        animateRows={true}
                        onRowDoubleClicked={(e) => {
                            if (e?.data) handleRestore(e.data.entityType, e.data.id);
                        }}
                    />
                </div>
            </div>
        </div>
    );
};

export default TrashBinPage;
