/**
 * @fileoverview 브랜드 마스터 관리 페이지 컴포넌트
 * @description
 * - 기능: 브랜드(명칭, 유형)의 등록, 인라인 수정, 삭제 및 브랜드별 등록 제품 수 조회, 제품 관리 화면 이동을 제공합니다.
 * - 날짜 범위 정책: 별도의 날짜 범위 필터 없이 전체 브랜드 마스터 목록을 조회합니다.
 * - 권한: `usePermissions(user)`를 통해 `brands` 리소스의 편집(`canEdit`) 및 삭제(`canDelete`) 권한을 검사합니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링되며 브랜드 클릭 시 `onNavigate('products', { brandName })`를 통해 제품 관리 탭으로 이동합니다.
 * - 스타일링: Tailwind CSS 미사용 — index.css/MUI sx/인라인 style 전용 (본 컴포넌트는 `index.css` 클래스 및 인라인 `style` 속성 전용).
 * @api
 * - `getBrands()` (GET): 브랜드 목록 조회
 * - `createBrand({ name, type })` (POST): 신규 브랜드 등록
 * - `updateBrand(id, { name, type })` (PUT): 브랜드 정보 수정
 * - `deleteBrand(id)` (DELETE): 브랜드 삭제
 * @related
 * - `./api.js`: 브랜드 CRUD API 함수
 * - `./usePermissions.js`: 권한 체크 훅
 */
import { useState, useEffect, useMemo } from 'react';
import { getBrands, createBrand, updateBrand, deleteBrand } from './api';
import { usePermissions } from './usePermissions';
import { toast } from 'react-toastify';
import SearchActionButtons from './components/common/SearchActionButtons';

/**
 * 브랜드 마스터 관리 페이지 컴포넌트.
 * [디자인 표준화] 제품코드 마스터의 40px 여백 및 표준 헤더 레이아웃을 적용했습니다.
 * [UX 개선] 입력 폼과 리스트의 시각적 분리를 명확히 하고, 프리미엄 카드 디자인을 적용하여 소규모 마스터 데이터의 관리 편의성을 높였습니다.
 * @param {Object} props
 * @param {Object} props.user - 현재 로그인 사용자 객체
 * @param {Function} [props.onNavigate] - 타 페이지 이동 콜백
 */
const BrandManagementPage = ({ user, onNavigate }) => {
    // 브랜드 목록 및 신규 등록 입력 폼 상태
    const [brands, setBrands] = useState([]);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [newName, setNewName] = useState('');
    const [newType, setNewType] = useState('기타');

    // 인라인 수정 상태 관리
    const [editingId, setEditingId] = useState(null);
    const [editName, setEditName] = useState('');
    const [editType, setEditType] = useState('기타');

    // 리소스 권한(편집/삭제) 확인
    const { canEdit: checkEdit, canDelete: checkDelete } = usePermissions(user);
    const canEdit = checkEdit('brands');
    const canDelete = checkDelete('brands');

    /**
     * 컴포넌트 마운트 시 브랜드 마스터 목록을 초기 로드합니다.
     */
    useEffect(() => {
        fetchBrands();
    }, []);

    /**
     * 전체 브랜드 마스터 목록을 서버에서 조회합니다.
     */
    const fetchBrands = async () => {
        try {
            // 1. 브랜드 목록 조회 API 호출 및 상태 반영
            const res = await getBrands();
            setBrands(res.data);
        } catch (error) {
            // 2. 조회 실패 시 에러 토스트 표시
            toast.error("브랜드 목록 로딩 실패");
        }
    };

    /**
     * 신규 브랜드 등록 폼 제출 시 유효성을 검사하고 서버에 등록합니다.
     * @param {React.FormEvent} e - 폼 제출 이벤트
     */
    const handleAdd = async (e) => {
        e.preventDefault();
        // 1. 브랜드명 필수 입력 검증
        if (!newName.trim()) {
            toast.warn("브랜드명을 입력해 주세요.");
            return;
        }
        try {
            // 2. 브랜드 생성 API 호출
            await createBrand({ name: newName, type: newType });
            // 3. 입력 폼 초기화, 성공 알림 및 목록 새로고침
            setNewName('');
            setNewType('기타');
            toast.success("신규 브랜드가 등록되었습니다.");
            fetchBrands();
        } catch (error) {
            toast.error("등록 실패: 이미 존재하는 브랜드명이거나 서버 오류입니다.");
        }
    };

    /**
     * 특정 브랜드 행을 인라인 수정 모드로 전환합니다.
     * @param {Object} brand - 수정할 브랜드 객체
     */
    const handleStartEdit = (brand) => {
        // 1. 수정 대상 ID 및 기존 이름/유형 상태 바인딩
        setEditingId(brand.id);
        setEditName(brand.name);
        setEditType(brand.type || '기타');
    };

    /**
     * 인라인 수정 모드를 취소하고 편집 상태를 초기화합니다.
     */
    const handleCancelEdit = () => {
        // 1. 편집 대상 ID 및 입력값 초기화
        setEditingId(null);
        setEditName('');
        setEditType('기타');
    };

    /**
     * 인라인 수정된 브랜드명과 유형을 서버에 저장합니다.
     * @param {number} id - 수정할 브랜드 ID
     */
    const handleSaveEdit = async (id) => {
        // 1. 수정 브랜드명 필수 입력 검증
        if (!editName.trim()) {
            toast.warn("브랜드명을 입력해 주세요.");
            return;
        }
        try {
            // 2. 브랜드 수정 API 호출 및 인라인 편집 종료
            await updateBrand(id, { name: editName, type: editType });
            toast.success("브랜드 정보가 수정되었습니다.");
            setEditingId(null);
            // 3. 최신 목록 재조회
            fetchBrands();
        } catch (error) {
            toast.error("수정 실패: 이미 존재하는 브랜드명이거나 서버 오류입니다.");
        }
    };

    /**
     * 확인창 이후 브랜드를 삭제하고 목록을 새로고침합니다.
     * @param {number} id - 삭제할 브랜드 ID
     */
    const handleDelete = async (id) => {
        // 1. 사용자 삭제 확인창 검증
        if (!window.confirm("정말로 이 브랜드를 삭제하시겠습니까? 관련 제품이 있을 경우 삭제가 불가능할 수 있습니다.")) return;
        try {
            // 2. 브랜드 삭제 API 호출 및 목록 새로고침
            await deleteBrand(id);
            toast.success("브랜드가 삭제되었습니다.");
            fetchBrands();
        } catch (error) {
            // 3. 서버 반환 오류 메시지 우선 추출 후 에러 토스트 표시
            const serverMsg = error.response?.data?.message || (typeof error.response?.data === 'string' ? error.response?.data : null);
            toast.error(serverMsg || "삭제 실패: 사용 중인 데이터가 존재할 수 있습니다.");
        }
    };

    /**
     * 브랜드명 클릭 시 해당 브랜드로 필터링된 제품 관리 페이지로 이동합니다.
     * @param {string} brandName - 선택된 브랜드명
     */
    const handleBrandClick = (brandName) => {
        // 1. MDI 네비게이션 콜백이 존재하면 제품 관리 탭으로 이동
        if (onNavigate) {
            onNavigate('products', { brandName });
        }
    };

    /**
     * 날짜 문자열을 `YYYY-MM-DD` 형식으로 포맷팅합니다.
     * @param {string} dateString - 원본 날짜 문자열
     * @returns {string} 포맷된 날짜 문자열 (실패 시 '-')
     */
    const formatDate = (dateString) => {
        if (!dateString) return '-';
        try {
            return new Date(dateString).toISOString().split('T')[0];
        } catch (e) {
            return '-';
        }
    };

    const filteredBrands = useMemo(() => {
        if (!quickFilterText.trim()) return brands;
        const kw = quickFilterText.trim().toLowerCase();
        return brands.filter(b =>
            (b.name || '').toLowerCase().includes(kw) ||
            (b.type || '').toLowerCase().includes(kw)
        );
    }, [brands, quickFilterText]);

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
                            🏷️ 브랜드 마스터 관리
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                        <form onSubmit={handleAdd} style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                            <select
                                value={newType}
                                onChange={e => setNewType(e.target.value)}
                                style={{ padding: '8px 12px', borderRadius: '8px', border: '1px solid #d1d5db', fontSize: '13px', backgroundColor: '#fff' }}
                                disabled={!canEdit}
                            >
                                <option value="화장품(스킨케어)">🧴 화장품(스킨케어)</option>
                                <option value="화장품(헤어케어)">💇 화장품(헤어케어)</option>
                                <option value="공산품">📦 공산품</option>
                                <option value="반려동물(사료)">🐾 반려동물(사료)</option>
                                <option value="기타">🌐 기타</option>
                            </select>
                            <input
                                type="text"
                                value={newName}
                                onChange={e => setNewName(e.target.value)}
                                placeholder="신규 브랜드명..."
                                style={{ padding: '8px 12px', borderRadius: '8px', border: '1px solid #d1d5db', fontSize: '13px', width: '200px' }}
                                disabled={!canEdit}
                            />
                            <button 
                                type="submit"
                                className="primary" 
                                style={{ 
                                    padding: '8px 16px', 
                                    borderRadius: '8px', 
                                    fontWeight: '800', 
                                    backgroundColor: '#2563eb',
                                    color: '#fff',
                                    border: 'none',
                                    cursor: canEdit ? 'pointer' : 'not-allowed',
                                    opacity: canEdit ? 1 : 0.5
                                }} 
                                disabled={!canEdit}
                            >
                                ➕ 브랜드 등록
                            </button>
                        </form>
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
                            onClick={() => alert("브랜드 목록 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '13.5px', padding: '8px 16px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                    </div>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        시스템 내 제품 분류의 최상위 카테고리인 브랜드 정보를 관리합니다.
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔍 브랜드 검색</label>
                        <div style={{ position: 'relative' }}>
                            <input
                                type="text"
                                placeholder="브랜드명 또는 유형 검색..."
                                value={quickFilterText}
                                onChange={(e) => setQuickFilterText(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && fetchBrands()}
                                style={{ width: '100%', padding: '8px 36px 8px 12px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', height: '38px' }}
                            />
                            <span style={{ position: 'absolute', right: '10px', top: '50%', transform: 'translateY(-50%)', color: '#94a3b8', fontSize: '14px' }}>🔍</span>
                        </div>
                    </div>
                </div>
                <SearchActionButtons
                    onSearch={fetchBrands}
                    onReset={() => { setQuickFilterText(''); setNewName(''); setNewType('기타'); }}
                />
            </div>

            {/* 브랜드 목록 카드 */}
            <div className="card" style={{ padding: '24px', borderRadius: '16px', flex: 1, minHeight: 0, minWidth: 0, width: '100%', display: 'flex', flexDirection: 'column', background: 'white', border: '1px solid #e2e8f0', overflow: 'hidden' }}>
                <div style={{ marginBottom: '15px', fontWeight: '800', fontSize: '14px', color: '#64748b', display: 'flex', justifyContent: 'space-between' }}>
                    <span>현황 리스트</span>
                    <span style={{ color: '#2563eb' }}>총 {filteredBrands.length}개 건</span>
                </div>
                <div style={{ flex: 1, overflowY: 'auto', overflowX: 'auto', minWidth: 0 }}>
                    <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
                        <thead>
                            <tr style={{ borderBottom: '2px solid #e2e8f0', color: '#475569', fontWeight: '800', fontSize: '14px' }}>
                                <th style={{ padding: '12px 16px', width: '80px' }}>No</th>
                                <th style={{ padding: '12px 16px' }}>브랜드명</th>
                                <th style={{ padding: '12px 16px', width: '150px' }}>브랜드 유형</th>
                                <th style={{ padding: '12px 16px', width: '150px' }}>등록일자</th>
                                <th style={{ padding: '12px 16px', width: '150px' }}>등록 제품 수</th>
                                <th style={{ padding: '12px 16px', width: '180px', textAlign: 'center' }}>작업</th>
                            </tr>
                        </thead>
                        <tbody>
                            {filteredBrands.map((b, index) => (
                                <tr key={b.id} style={{ borderBottom: '1px solid #f1f5f9', fontSize: '14px', verticalAlign: 'middle', transition: 'background-color 0.2s' }}>
                                    <td style={{ padding: '16px', color: '#94a3b8', fontWeight: '800' }}>
                                        {String(index + 1).padStart(2, '0')}
                                    </td>
                                    
                                    {/* 브랜드명 에디터 분기 */}
                                    <td style={{ padding: '16px', fontWeight: '800', color: '#1e293b' }}>
                                        {editingId === b.id ? (
                                            <input
                                                type="text"
                                                value={editName}
                                                onChange={e => setEditName(e.target.value)}
                                                style={{ padding: '6px 10px', borderRadius: '6px', border: '1px solid #3b82f6', fontSize: '14px', width: '90%', fontWeight: '800' }}
                                            />
                                        ) : (
                                            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                                <span>🔖</span>
                                                <span>{b.name}</span>
                                            </div>
                                        )}
                                    </td>
                                    
                                    {/* 유형 에디터 분기 */}
                                    <td style={{ padding: '16px', color: '#475569' }}>
                                        {editingId === b.id ? (
                                            <select
                                                value={editType}
                                                onChange={e => setEditType(e.target.value)}
                                                style={{ padding: '6px 10px', borderRadius: '6px', border: '1px solid #3b82f6', fontSize: '13px', backgroundColor: '#fff' }}
                                            >
                                                <option value="화장품(스킨케어)">🧴 화장품(스킨케어)</option>
                                                <option value="화장품(헤어케어)">💇 화장품(헤어케어)</option>
                                                <option value="공산품">📦 공산품</option>
                                                <option value="반려동물(사료)">🐾 반려동물(사료)</option>
                                                <option value="기타">🌐 기타</option>
                                            </select>
                                        ) : (
                                            <span style={{ padding: '4px 8px', borderRadius: '6px', backgroundColor: '#f8fafc', border: '1px solid #e2e8f0', fontSize: '12px', fontWeight: '600' }}>
                                                {b.type || '기타'}
                                            </span>
                                        )}
                                    </td>
                                    
                                    <td style={{ padding: '16px', color: '#64748b' }}>
                                        {formatDate(b.createdAt)}
                                    </td>
                                    
                                    <td style={{ padding: '16px' }}>
                                        <button
                                            onClick={() => handleBrandClick(b.name)}
                                            style={{
                                                padding: '4px 12px',
                                                borderRadius: '12px',
                                                border: 'none',
                                                backgroundColor: b.productCount > 0 ? '#eff6ff' : '#f1f5f9',
                                                color: b.productCount > 0 ? '#2563eb' : '#64748b',
                                                fontWeight: '800',
                                                fontSize: '12px',
                                                cursor: 'pointer',
                                                display: 'inline-flex',
                                                alignItems: 'center',
                                                gap: '4px'
                                            }}
                                            title="해당 브랜드 제품 필터링 조회"
                                            disabled={editingId === b.id}
                                        >
                                            📦 {b.productCount || 0} 개 건
                                        </button>
                                    </td>
                                    
                                    {/* 액션 버튼 에디터 분기 */}
                                    <td style={{ padding: '16px', textAlign: 'center' }}>
                                        {editingId === b.id ? (
                                            <div style={{ display: 'flex', gap: '6px', justifyContent: 'center' }}>
                                                <button
                                                    onClick={() => handleSaveEdit(b.id)}
                                                    className="primary"
                                                    style={{ padding: '6px 12px', fontSize: '12px', borderRadius: '6px', backgroundColor: '#10b981', color: '#fff', border: 'none', fontWeight: '800', cursor: 'pointer' }}
                                                >
                                                    저장
                                                </button>
                                                <button
                                                    onClick={handleCancelEdit}
                                                    className="outline"
                                                    style={{ padding: '6px 12px', fontSize: '12px', borderRadius: '6px', backgroundColor: '#fff', color: '#64748b', border: '1px solid #cbd5e1', fontWeight: '800', cursor: 'pointer' }}
                                                >
                                                    취소
                                                </button>
                                            </div>
                                        ) : (
                                            <div style={{ display: 'flex', gap: '6px', justifyContent: 'center' }}>
                                                <button
                                                    onClick={() => handleStartEdit(b)}
                                                    style={{
                                                        padding: '6px 12px',
                                                        fontSize: '12px',
                                                        borderRadius: '8px',
                                                        color: '#2563eb',
                                                        background: '#eff6ff',
                                                        border: '1px solid #dbeafe',
                                                        fontWeight: '800',
                                                        opacity: canEdit ? 1 : 0.5,
                                                        cursor: canEdit ? 'pointer' : 'not-allowed'
                                                    }}
                                                    disabled={!canEdit}
                                                >
                                                    수정
                                                </button>
                                                <button
                                                    onClick={() => handleDelete(b.id)}
                                                    className="secondary"
                                                    style={{
                                                        padding: '6px 12px',
                                                        fontSize: '12px',
                                                        borderRadius: '8px',
                                                        color: '#ef4444',
                                                        background: '#fef2f2',
                                                        border: '1px solid #fee2e2',
                                                        fontWeight: '800',
                                                        opacity: canDelete ? 1 : 0.5,
                                                        cursor: canDelete ? 'pointer' : 'not-allowed'
                                                    }}
                                                    disabled={!canDelete}
                                                >
                                                    삭제
                                                </button>
                                            </div>
                                        )}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                    {brands.length === 0 && (
                        <div style={{ padding: '100px 20px', textAlign: 'center', color: '#94a3b8' }}>
                            <div style={{ fontSize: '48px', marginBottom: '16px' }}>🏷️</div>
                            <h3 style={{ fontWeight: '800' }}>등록된 브랜드가 없습니다.</h3>
                            <p style={{ fontSize: '13px', marginTop: '8px' }}>상단의 폼을 통해 새로운 브랜드를 시스템에 등록해 주세요.</p>
                        </div>
                    )}
                </div>
            </div>
        </div>
    );
};

export default BrandManagementPage;
