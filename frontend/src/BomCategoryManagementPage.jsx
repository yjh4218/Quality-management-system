/**
 * @fileoverview BOM 유형 및 세부유형 마스터 관리 페이지 컴포넌트
 * @description
 * - 기능: 구성품(BOM) 등록 시 사용되는 유형(`mainType`) 및 세부유형(`subType`)의 조회(AG Grid), 신규 등록, 숨김 처리(Soft Delete), 영구 삭제(Hard Delete)를 제공합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 전체 BOM 카테고리 목록을 조회합니다.
 * - 권한: `usePermissions(user)`를 통해 `bomCategories` 리소스의 편집(`canEdit`) 및 삭제(`canDelete`) 권한을 검사합니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링되며 `isActive` prop과 `useGridTabRecovery(gridRef, isActive)`를 통해 탭 전환 시 AG Grid 레이아웃을 복구합니다.
 * - 스타일링: Tailwind CSS 미사용 — index.css/MUI sx/인라인 style 전용 (본 컴포넌트는 `index.css` 클래스, 인라인 `style` 속성, AG Grid 기본 스타일 사용).
 * @api
 * - `api.getAllBomCategories()` (GET): 전체 BOM 카테고리 목록 조회
 * - `api.saveBomCategory(formData)` (POST): 신규 BOM 카테고리 등록
 * - `api.softDeleteBomCategory(id)` (DELETE/PATCH): BOM 카테고리 숨김 처리(비활성화)
 * - `api.hardDeleteBomCategory(id)` (DELETE): BOM 카테고리 영구 삭제
 * @related
 * - `./api.js`: BOM 카테고리 CRUD API 함수
 * - `./usePermissions.js`: 권한 체크 훅
 * - `./hooks/useGridTabRecovery.js`: MDI 탭 전환 시 그리드 복구 훅
 */
import React, { useState, useEffect, useMemo, useRef } from 'react';
import { AgGridReact } from 'ag-grid-react';
import * as api from './api';
import { toast } from 'react-toastify';
import { usePermissions } from './usePermissions';
import useGridTabRecovery from './hooks/useGridTabRecovery';
import SearchActionButtons from './components/common/SearchActionButtons';

const BomCategoryManagementPage = ({ user, isActive = true }) => {
    // 그리드 참조 및 MDI 탭 복구 훅
    const gridRef = useRef(null);
    useGridTabRecovery(gridRef, isActive);
    // 리소스 권한(편집/삭제) 확인
    const { isAdmin, canEdit: checkEdit, canDelete: checkDelete } = usePermissions(user);
    const canEdit = checkEdit('bomCategories');
    const canDelete = checkDelete('bomCategories');
    // 카테고리 목록, 로딩, 중복 제출 방지 및 등록 폼 상태
    const [categories, setCategories] = useState([]);
    const [loading, setLoading] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [formData, setFormData] = useState({
        mainType: '',
        subType: ''
    });

    /**
     * 컴포넌트 마운트 시 전체 BOM 카테고리 목록을 초기 로드합니다.
     */
    useEffect(() => {
        fetchCategories();
    }, []);

    /**
     * 전체 BOM 카테고리 목록을 서버에서 조회하여 상태에 반영합니다.
     */
    const fetchCategories = async () => {
        // 1. 로딩 상태 활성화
        setLoading(true);
        try {
            // 2. BOM 카테고리 전체 목록 API 호출 및 응답 배열 정규화
            const res = await api.getAllBomCategories();
            const list = Array.isArray(res.data) ? res.data : (res.data?.data || []);
            setCategories(list);
        } catch (error) {
            // 3. 조회 실패 시 에러 토스트 표시
            toast.error("카테고리 목록을 불러오지 못했습니다.");
        } finally {
            // 4. 로딩 상태 해제
            setLoading(false);
        }
    };

    /**
     * 신규 BOM 유형/세부유형 등록 폼 제출을 처리하고 로컬 목록 상태에 즉시 반영합니다.
     * @param {React.FormEvent} e - 폼 제출 이벤트
     */
    const handleSubmit = async (e) => {
        e.preventDefault();
        // 1. 필수 입력값 및 중복 제출 여부 검증
        if (!formData.mainType || !formData.subType || isSubmitting) return;
        setIsSubmitting(true);
        try {
            // 2. 신규 BOM 카테고리 등록 API 호출
            const res = await api.saveBomCategory(formData);
            toast.success("카테고리가 성공적으로 등록되었습니다.");
            setFormData({ mainType: '', subType: '' });
            // 3. [로컬 상태 즉각 반영] 응답 데이터가 있으면 전체 재조회 없이 목록에 추가
            if (res.data) {
                const newCat = res.data?.data || res.data;
                setCategories(prev => [...prev, newCat]);
            } else {
                fetchCategories();
            }
        } catch (error) {
            toast.error("저장 실패");
        } finally {
            // 4. 제출 중 상태 해제
            setIsSubmitting(false);
        }
    };

    /**
     * 확인창 이후 선택한 BOM 카테고리를 숨김 처리(`active: false`)하고 로컬 상태를 갱신합니다.
     * @param {number} id - 숨김 처리할 카테고리 ID
     */
    const handleSoftDelete = async (id) => {
        // 1. 사용자 숨김 확인창 검증
        if (!window.confirm("이 항목을 목록에서 숨길까요?")) return;
        try {
            // 2. Soft Delete API 호출 및 안내 토스트 표시
            await api.softDeleteBomCategory(id);
            toast.info("항목이 숨겨졌습니다.");
            // 3. [로컬 상태 즉각 반영] 해당 항목의 active 플래그만 false로 갱신
            setCategories(prev => prev.map(c => c.id === id ? { ...c, active: false } : c));
        } catch (error) {
            toast.error("처리 실패");
        }
    };

    /**
     * 확인창 이후 선택한 BOM 카테고리를 영구 삭제하고 로컬 목록에서 제거합니다.
     * @param {number} id - 영구 삭제할 카테고리 ID
     */
    const handleHardDelete = async (id) => {
        // 1. 영구 삭제 확인창 검증
        if (!window.confirm("이 항목을 영구 삭제하시겠습니까? 복구가 불가능합니다.")) return;
        try {
            // 2. Hard Delete API 호출 및 경고 토스트 표시
            await api.hardDeleteBomCategory(id);
            toast.warn("항목이 영구 삭제되었습니다.");
            // 3. [로컬 상태 즉각 반영] 삭제된 항목을 목록에서 제거
            setCategories(prev => prev.filter(c => c.id !== id));
        } catch (error) {
            toast.error("삭제 실패 (데이터 무결성 확인 필요)");
        }
    };

    const colDefs = useMemo(() => [
        { field: "id", headerName: "ID", width: 80, pinned: 'left' },
        { field: "mainType", headerName: "유형", filter: true, width: 120, cellStyle: { fontWeight: 'bold' } },
        { field: "subType", headerName: "세부유형", filter: true, flex: 1, minWidth: 150 },
        {
            field: "active",
            headerName: "상태",
            width: 120,
            cellRenderer: p => p.value 
                ? <span className="badge" style={{ background: '#ebf8ff', color: '#2b6cb0' }}>사용 중</span>
                : <span className="badge" style={{ background: '#fff5f5', color: '#c53030' }}>숨김 처리</span>
        },
        {
            headerName: "업데이트 정보",
            width: 200,
            valueGetter: p => `${p.data.updatedBy} / ${new Date(p.data.updatedAt).toLocaleDateString()}`,
            cellStyle: { fontSize: '12px', color: '#718096' }
        },
        {
            headerName: "관리",
            width: 150,
            pinned: 'right',
            cellRenderer: p => (
                <div style={{ display: 'flex', gap: '5px', justifyContent: 'center' }}>
                    {p.data.active && (
                        <button 
                            className="outline" 
                            style={{ padding: '4px 8px', fontSize: '12px', opacity: canDelete ? 1 : 0.5, cursor: canDelete ? 'pointer' : 'not-allowed' }} 
                            onClick={() => handleSoftDelete(p.data.id)} 
                            disabled={!canDelete}
                        >
                            숨김
                        </button>
                    )}
                    <button 
                        className="outline" 
                        style={{ padding: '4px 8px', fontSize: '12px', borderColor: '#feb2b2', color: '#c53030', opacity: isAdmin ? 1 : 0.5, cursor: isAdmin ? 'pointer' : 'not-allowed' }} 
                        onClick={() => handleHardDelete(p.data.id)}
                        disabled={!isAdmin}
                    >
                        영구삭제
                    </button>
                </div>
            )
        }
    ], [isAdmin, canDelete]);

    return (
        <div className="page-container" style={{ padding: '24px', display: 'flex', flexDirection: 'column', height: '100%', overflow: 'hidden' }}>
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
                {/* 1단계: 상단 */}
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            ⚙️ BOM 유형/세부유형 설정
                        </h2>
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
                        구성품 등록 시 사용되는 유형 정보를 관리합니다.
                    </div>
                </div>
            </div>

            {/* 검색/조회 바 */}
            <div className="card search-filter-bar" style={{ marginBottom: '12px', padding: '12px 16px', background: '#fff', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <SearchActionButtons
                    onSearch={fetchCategories}
                    loading={loading}
                    inline
                    leftContent={
                        <span style={{ fontSize: '13px', fontWeight: '700', color: '#475569' }}>
                            📋 BOM 유형/세부유형 목록 ({categories.length}건)
                        </span>
                    }
                />
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: '350px 1fr', gap: '24px', flex: 1, minHeight: 0 }}>
                <div className="card" style={{ padding: '20px', height: 'fit-content' }}>
                    <h3 style={{ marginTop: 0, marginBottom: '20px' }}>🆕 신규 유형 등록</h3>
                    <form onSubmit={handleSubmit}>
                        <div className="form-group">
                            <label>유형 (Main Type)</label>
                            <input 
                                value={formData.mainType} 
                                onChange={e => setFormData({...formData, mainType: e.target.value})} 
                                placeholder="예: 용기, 캡, 라벨" 
                                required
                                disabled={!canEdit}
                                style={{ backgroundColor: !canEdit ? '#f8f9fa' : '#fff' }}
                            />
                        </div>
                        <div className="form-group">
                            <label>세부 유형 (Sub Type)</label>
                            <input 
                                value={formData.subType} 
                                onChange={e => setFormData({...formData, subType: e.target.value})} 
                                placeholder="예: PET병, PP, 원터치캡" 
                                required
                                disabled={!canEdit}
                                style={{ backgroundColor: !canEdit ? '#f8f9fa' : '#fff' }}
                            />
                        </div>
                        <button 
                            type="submit" 
                            className="primary" 
                            style={{ width: '100%', marginTop: '10px', opacity: (canEdit && !isSubmitting) ? 1 : 0.5, cursor: (canEdit && !isSubmitting) ? 'pointer' : 'not-allowed' }}
                            disabled={!canEdit || isSubmitting}
                        >
                            {isSubmitting ? '저장 중...' : (canEdit ? '카테고리 저장' : '🛠️ 조회 전용 모드')}
                        </button>
                    </form>
                </div>


                <div className="card" style={{ padding: 0, overflow: 'hidden', display: 'flex', flexDirection: 'column' }}>
                    <div style={{ padding: '20px', borderBottom: '1px solid #edf2f7', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexShrink: 0 }}>
                        <h3 style={{ margin: 0 }}>📋 설정 목록</h3>
                        <button className="secondary" onClick={fetchCategories}>새로고침</button>
                    </div>
                    <div className="ag-theme-alpine" style={{ flex: 1, width: '100%' }}>
                        <AgGridReact theme="legacy"
                            ref={gridRef}
                            rowData={categories} 
                            columnDefs={colDefs} 
                            rowHeight={54}
                            animateRows={true}
                            onRowDoubleClicked={(e) => {
                                if (e?.data) {
                                    setFormData({ mainType: e.data.mainType || '', subType: e.data.subType || '' });
                                    toast.info(`[${e.data.mainType} - ${e.data.subType}] 정보가 입력 폼에 설정되었습니다.`);
                                }
                            }}
                        />
                    </div>
                </div>
            </div>
        </div>
    );
};

export default BomCategoryManagementPage;
