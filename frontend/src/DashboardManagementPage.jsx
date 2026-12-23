/**
 * @fileoverview 사용자/역할별 대시보드 레이아웃 관리 페이지 컴포넌트
 * @description
 * - 기능: 대시보드 위젯(`WIDGET_OPTIONS`) 조합으로 구성된 커스텀 홈 대시보드 레이아웃의 목록 조회, 생성, 수정 및 삭제를 제공합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이(기간없음) 전체 등록된 대시보드 레이아웃 목록을 조회합니다.
 * - 권한: `usePermissions(user)`를 통해 `dashboardLayouts` 리소스의 편집(`canEdit`) 및 삭제(`canDelete`) 권한을 검사하여 버튼 활성화 여부를 제어합니다.
 * - 스타일링: Tailwind CSS 미사용 (`index.css` / MUI `sx` / 인라인 `style` 전용).
 * @api
 * - `getDashboardLayouts()` (GET): 등록된 대시보드 레이아웃 목록 조회
 * - `createDashboardLayout(payload)` (POST): 신규 대시보드 레이아웃 생성
 * - `updateDashboardLayout(id, payload)` (PUT): 기존 대시보드 레이아웃 수정
 * - `deleteDashboardLayout(id)` (DELETE): 대시보드 레이아웃 삭제
 * @related
 * - `./api.js`: 대시보드 레이아웃 CRUD API 함수
 * - `./DashboardPage.jsx`: 설정된 레이아웃 기반 홈 대시보드 렌더링 페이지
 * - `./usePermissions.js`: 권한 체크 훅
 */
import React, { useState, useEffect } from 'react';
import { getDashboardLayouts, createDashboardLayout, updateDashboardLayout, deleteDashboardLayout } from './api';
import { toast } from 'react-toastify';
import { usePermissions } from './usePermissions';
import SearchActionButtons from './components/common/SearchActionButtons';

const WIDGET_OPTIONS = [
    { key: 'WIDGET_ANNOUNCEMENTS', label: '📢 전체공지 배너', description: '최근 등록된 활성 공지사항 배너들을 표시합니다.' },
    { key: 'WIDGET_NEW_PRODUCTS', label: '📦 신규 등록 품목', description: '최근 등록된 신제품 리스트를 표시합니다.' },
    { key: 'WIDGET_PENDING_USERS', label: '👥 사용자 승인 대기', description: '승인이 필요한 신규 가입자 목록을 표시합니다.' },
    { key: 'WIDGET_AUDIT_LOGS', label: '📜 시스템 변경 이력', description: '최근의 데이터 변경/삭제 로그를 표시합니다.' },
    { key: 'WIDGET_QUALITY_INBOUNDS', label: '⚖️ 입고 품질 관리', description: '최근 입고된 품목의 품질 검사 현황을 표시합니다.' },
    { key: 'WIDGET_PENDING_DIMENSIONS', label: '📐 체적 확정 필요', description: '체적 정보가 가안 상태인 품목들을 표시합니다.' },
    { key: 'WIDGET_CONFIRMED_DIMENSIONS', label: '✅ 체적 확정 리스트', description: '최근 체적 정보가 확정된 품목들을 표시합니다.' },
    { key: 'WIDGET_RECENT_CLAIMS', label: '⚠️ 클레임 인입 내역', description: '최근 접수된 제품 클레임 현황을 표시합니다.' },
    { key: 'WIDGET_MFR_COMPLETED_CLAIMS', label: '✅ 제조사 답변 완료 클레임', description: '제조사 응대가 완료된 클레임 내역을 표시합니다.' },
    { key: 'WIDGET_AUDIT_REVIEW', label: '🔍 생산감리 검토 필요', description: '제조사가 제출한 사진감리 검토 대상을 표시합니다.' },
    { key: 'WIDGET_AUDIT_PROGRESS', label: '📸 생산감리 진행 필요', description: '미진행 또는 반려된 생산감리 대상을 표시합니다.' },
];

const DashboardManagementPage = ({ user }) => {
    // 대시보드 레이아웃 권한 체크 (편집/삭제)
    const { canEdit: canEditFn, canDelete: canDeleteFn } = usePermissions(user);
    const canEdit = canEditFn('dashboardLayouts');
    const canDelete = canDeleteFn('dashboardLayouts');

    // 레이아웃 목록 및 생성/편집 모달 폼 상태
    const [layouts, setLayouts] = useState([]);
    const [isModalOpen, setIsModalOpen] = useState(false);
    const [selectedLayout, setSelectedLayout] = useState(null);
    const [formData, setFormData] = useState({ name: '', widgets: [] });

    // 컴포넌트 마운트 시 대시보드 레이아웃 목록 초기 로드
    useEffect(() => {
        fetchLayouts();
    }, []);

    /**
     * 서버에서 등록된 전체 대시보드 레이아웃 목록을 조회하여 상태에 반영합니다.
     */
    const fetchLayouts = async () => {
        try {
            // 1. 대시보드 레이아웃 목록 API 호출
            const data = await getDashboardLayouts();
            // 2. 응답 목록 상태 반영
            setLayouts(data);
        } catch (err) {
            // Silently fail
        }
    };

    /**
     * 대시보드 레이아웃 생성 또는 편집 모달을 열고 폼 데이터를 초기화합니다.
     * @param {Object|null} [layout=null] - 편집할 레이아웃 객체 (null이면 신규 생성 모드)
     */
    const handleOpenModal = (layout = null) => {
        if (layout) {
            // 1. 기존 레이아웃 편집 모드: JSON 문자열 위젯 설정 파싱 후 폼 바인딩
            setSelectedLayout(layout);
            let parsedWidgets = [];
            try {
                parsedWidgets = JSON.parse(layout.widgetConfig || '[]');
            } catch (e) {
                parsedWidgets = [];
            }
            setFormData({ name: layout.name, widgets: parsedWidgets });
        } else {
            // 2. 신규 레이아웃 생성 모드: 빈 폼 초기화
            setSelectedLayout(null);
            setFormData({ name: '', widgets: [] });
        }
        // 3. 모달 열기
        setIsModalOpen(true);
    };

    /**
     * 선택된 위젯 키를 레이아웃 위젯 배열에 추가하거나 제거합니다.
     * @param {string} widgetKey - 토글할 위젯 키
     */
    const handleToggleWidget = (widgetKey) => {
        setFormData(prev => {
            const isSelected = prev.widgets.includes(widgetKey);
            if (isSelected) {
                return { ...prev, widgets: prev.widgets.filter(w => w !== widgetKey) };
            } else {
                return { ...prev, widgets: [...prev.widgets, widgetKey] };
            }
        });
    };

    /**
     * 대시보드 레이아웃 생성/수정 폼 입력값을 검증하고 서버에 저장합니다.
     * @param {React.FormEvent} e - 폼 제출 이벤트
     */
    const handleSave = async (e) => {
        e.preventDefault();
        // 1. 레이아웃명 및 최소 1개 이상 위젯 선택 여부 검증
        if (!formData.name) return toast.warning("레이아웃 이름을 입력해주세요.");
        if (formData.widgets.length === 0) return toast.warning("최소 하나 이상의 위젯을 선택해주세요.");

        try {
            // 2. 위젯 배열 JSON 직렬화 페이로드 구성
            const payload = {
                name: formData.name,
                widgetConfig: JSON.stringify(formData.widgets)
            };

            // 3. 수정 또는 신규 생성 API 호출
            if (selectedLayout) {
                await updateDashboardLayout(selectedLayout.id, payload);
                toast.success("레이아웃이 수정되었습니다.");
            } else {
                await createDashboardLayout(payload);
                toast.success("새 레이아웃이 생성되었습니다.");
            }
            // 4. 모달 닫기 및 레이아웃 목록 재조회
            setIsModalOpen(false);
            fetchLayouts();
        } catch (err) {
            // Silently fail
        }
    };

    /**
     * 사용자 확인 이후 지정된 대시보드 레이아웃을 삭제하고 목록을 갱신합니다.
     * @param {number} id - 삭제할 레이아웃 ID
     */
    const handleDelete = async (id) => {
        // 1. 삭제 확인창 표시
        if (!window.confirm("정말 이 레이아웃을 삭제하시겠습니까? 해당 레이아웃을 사용하던 권한들은 기본 레이아웃으로 복구됩니다.")) return;
        try {
            // 2. 삭제 API 호출 및 목록 재조회
            await deleteDashboardLayout(id);
            toast.success("레이아웃이 삭제되었습니다.");
            fetchLayouts();
        } catch (err) {
            // Silently fail
        }
    };

    return (
        <div style={{ padding: '20px', height: '100%', overflowY: 'auto' }}>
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
                            🎨 대시보드 제작 및 관리
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button 
                            className="primary" 
                            onClick={() => handleOpenModal()} 
                            style={{ 
                                padding: '10px 24px', 
                                borderRadius: '10px', 
                                fontWeight: '800', 
                                backgroundColor: '#2563eb',
                                color: '#fff',
                                border: 'none',
                                cursor: canEdit ? 'pointer' : 'default',
                                opacity: canEdit ? 1 : 0.5
                            }} 
                            disabled={!canEdit}
                        >
                            ➕ 새 대시보드 제작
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
                        권한별 홈 화면의 위젯 구성 및 레이아웃을 중앙에서 통제합니다.
                    </div>
                </div>
            </div>

            {/* 검색/조회 바 */}
            <div className="card search-filter-bar" style={{ marginBottom: '12px', padding: '12px 16px', background: '#fff', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <SearchActionButtons
                    onSearch={fetchLayouts}
                    inline
                    leftContent={
                        <span style={{ fontSize: '13px', fontWeight: '700', color: '#475569' }}>
                            🎨 등록된 대시보드 레이아웃 ({layouts.length}건)
                        </span>
                    }
                />
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(300px, 1fr))', gap: '20px' }}>
                {layouts.map(layout => (
                    <div 
                        key={layout.id} 
                        style={{ 
                            padding: '20px', 
                            border: '1px solid #e2e8f0', 
                            borderRadius: '12px', 
                            backgroundColor: 'white',
                            boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.1)'
                        }}
                    >
                        <h3 style={{ margin: '0 0 10px 0' }}>{layout.name}</h3>
                        <div style={{ fontSize: '13px', color: '#64748b', marginBottom: '15px' }}>
                            설정 위젯: {(() => {
                                try {
                                    const widgets = JSON.parse(layout.widgetConfig);
                                    return widgets.length + "개";
                                } catch(e) { return "0개"; }
                            })()}
                        </div>
                        <div style={{ display: 'flex', gap: '10px' }}>
                             <button 
                                 onClick={() => handleOpenModal(layout)}
                                 style={{ flex: 1, padding: '8px', borderRadius: '4px', border: '1px solid #4f46e5', color: '#4f46e5', backgroundColor: 'transparent', cursor: canEdit ? 'pointer' : 'default', opacity: canEdit ? 1 : 0.5 }}
                                 disabled={!canEdit}
                             >
                                 편집
                             </button>
                             <button 
                                 onClick={() => handleDelete(layout.id)}
                                 style={{ flex: 1, padding: '8px', borderRadius: '4px', border: '1px solid #ef4444', color: '#ef4444', backgroundColor: 'transparent', cursor: canDelete ? 'pointer' : 'default', opacity: canDelete ? 1 : 0.5 }}
                                 disabled={!canDelete}
                             >
                                 삭제
                             </button>
                        </div>
                    </div>
                ))}
            </div>

            {isModalOpen && (
                <div style={{ 
                    position: 'fixed', top: 0, left: 0, right: 0, bottom: 0, 
                    backgroundColor: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1100 
                }}>
                    <div style={{ 
                        backgroundColor: 'white', padding: '30px', borderRadius: '16px', width: '90%', maxWidth: '800px', 
                        maxHeight: '90vh', overflowY: 'auto' 
                    }}>
                        <h2>{selectedLayout ? '대시보드 편집' : '새 대시보드 제작'}</h2>
                        <form onSubmit={handleSave}>
                            <div style={{ marginBottom: '20px' }}>
                                <label style={{ display: 'block', marginBottom: '8px', fontWeight: '600' }}>레이아웃 이름</label>
                                <input 
                                    type="text" 
                                    value={formData.name}
                                    onChange={e => setFormData({ ...formData, name: e.target.value })}
                                    style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid #cbd5e1' }}
                                    placeholder="예: 품질팀 전용 대시보드"
                                />
                            </div>

                            <div style={{ marginBottom: '20px' }}>
                                <label style={{ display: 'block', marginBottom: '12px', fontWeight: '600' }}>포함할 위젯 선택 (순서대로 표시됨)</label>
                                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: '15px' }}>
                                    {WIDGET_OPTIONS.map(opt => {
                                        const isChecked = formData.widgets.includes(opt.key);
                                        return (
                                            <div 
                                                key={opt.key}
                                                onClick={() => handleToggleWidget(opt.key)}
                                                style={{ 
                                                    padding: '12px', border: '1px solid', borderColor: isChecked ? '#4f46e5' : '#e2e8f0',
                                                    borderRadius: '8px', cursor: 'pointer', backgroundColor: isChecked ? '#f5f3ff' : 'white',
                                                    transition: 'all 0.2s'
                                                }}
                                            >
                                                <div style={{ fontWeight: '700', fontSize: '14px', marginBottom: '4px' }}>{opt.label}</div>
                                                <div style={{ fontSize: '11px', color: '#64748b' }}>{opt.description}</div>
                                            </div>
                                        );
                                    })}
                                </div>
                            </div>

                            <div className="modal-footer" style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', paddingTop: '15px', borderTop: '1px solid #edf2f7' }}>
                                <button type="button" className="secondary" onClick={() => setIsModalOpen(false)} style={{ minWidth: '80px' }}>닫기</button>
                                <button type="submit" className="primary" style={{ minWidth: '120px', backgroundColor: '#003366', color: 'white', border: 'none', borderRadius: '4px', padding: '10px 20px', cursor: 'pointer', fontWeight: 'bold' }}>💾 저장하기</button>
                            </div>
                        </form>
                    </div>
                </div>
            )}
        </div>
    );
};

export default DashboardManagementPage;
