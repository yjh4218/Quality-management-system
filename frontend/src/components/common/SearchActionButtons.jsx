import React from 'react';

/**
 * @fileoverview QMS/IMS 검색 필터 박스 우측 하단 표준 조회·초기화 버튼 컴포넌트
 * @description 모든 조회·관리 화면의 구역 C(검색 필터 카드 우측 하단)에 `♻️ 초기화` (좌측) → `🔍 조회` (우측, Primary) 순서로 일관되게 배치합니다.
 *              Tailwind CSS 미사용 (`index.css` 공용 클래스 `.outline`/`.primary` 및 인라인 `style` 전용).
 * @related QualitySearchFilter, ControlledDocumentManagementPage
 * @param {Object} props
 * @param {Function} props.onSearch - 조회 버튼 클릭 핸들러
 * @param {Function|null} [props.onReset=null] - 초기화 버튼 클릭 핸들러 (미전달 시 초기화 버튼 미표시)
 * @param {boolean} [props.loading=false] - 조회 중 비활성/문구 전환 여부
 * @param {string} [props.searchLabel='🔍 조회'] - 조회 버튼 표시 문구
 * @param {string} [props.resetLabel='♻️ 초기화'] - 초기화 버튼 표시 문구
 * @param {React.ReactNode} [props.leftContent=null] - 좌측 요약/보조 영역
 * @param {boolean} [props.inline=false] - 필터 입력 그리드 내부 인라인 배치 여부
 * @returns {JSX.Element} 표준 조회/초기화 액션 바
 */
const SearchActionButtons = ({
    onSearch,
    onReset = null,
    loading = false,
    searchLabel = '🔍 조회',
    resetLabel = '♻️ 초기화',
    leftContent = null,
    inline = false,
}) => {
    return (
        <div
            className="search-filter-actions"
            style={{
                display: 'flex',
                justifyContent: leftContent ? 'space-between' : 'flex-end',
                alignItems: 'center',
                marginTop: inline ? 0 : '14px',
                paddingTop: inline ? 0 : '12px',
                borderTop: inline ? 'none' : '1px solid #f1f5f9',
                gap: '8px',
                flexWrap: 'wrap',
                width: '100%',
            }}
        >
            {leftContent && (
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    {leftContent}
                </div>
            )}
            <div style={{ display: 'flex', gap: '8px', alignItems: 'center', marginLeft: 'auto' }}>
                {onReset && (
                    <button
                        type="button"
                        className="outline"
                        onClick={onReset}
                        style={{
                            padding: '8px 16px',
                            fontSize: '13.5px',
                            whiteSpace: 'nowrap',
                            backgroundColor: '#ffffff',
                            color: '#475569',
                            borderColor: '#cbd5e1',
                            fontWeight: 700,
                            flexShrink: 0,
                        }}
                    >
                        {resetLabel}
                    </button>
                )}
                <button
                    type="button"
                    className="primary"
                    onClick={onSearch}
                    disabled={loading}
                    style={{
                        backgroundColor: '#2563eb',
                        color: '#ffffff',
                        padding: '8px 22px',
                        fontWeight: 'bold',
                        fontSize: '13.5px',
                        whiteSpace: 'nowrap',
                        flexShrink: 0,
                    }}
                >
                    {loading ? '⏳ 조회 중...' : searchLabel}
                </button>
            </div>
        </div>
    );
};

export default SearchActionButtons;
