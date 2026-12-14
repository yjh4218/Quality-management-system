/**
 * @fileoverview [기능 정의] 대시보드 공용 상단 검색 필터 바 컴포넌트
 * @description [주요 역할] 대시보드별 필터 필드(`fields`) 또는 커스텀 `children`을 균일한 카드 레이아웃으로 배치하고 조회/초기화 실행.
 * - Props 계약: `fields`(필터 정의 배열: `type`, `label`, `icon`, `value`, `onChange`, `options`, `placeholder`), `onSearch`, `onReset`, `children`
 * - Portal/스타일 정책: Portal 미사용(일반 카드 레이아웃). Tailwind CSS 미사용 (`index.css` / MUI `sx` / 인라인 `style` 전용).
 * @api [연동 API] 직접 호출 없음 (상위 대시보드에서 `onSearch`, `onReset` 콜백 전달)
 * @related [연관 모듈] `AnalyticsDashboardShell.jsx`, `DashboardDataTable.jsx`
 */
import React from 'react';

/**
 * 대시보드 내 검색 조건을 균일하게 나열하고 배치하는 필터 바 컴포넌트입니다.
 * 다크 카드 테마에 맞춰 고주파 입력창 및 유리 질감 버튼이 적용되었습니다.
 */
const DashboardFilterBar = ({
    // 필터 필드 정의 배열, 조회/초기화 콜백, 커스텀 필터 슬롯 Props
    fields = [],
    onSearch,
    onReset,
    children
}) => {
    // 1. children 우선 렌더링 또는 fields 배열 기반 select/input 동적 배치 후 우측 액션 버튼 렌더링
    return (
        <div
            className="dashboard-filter-bar"
            style={{
                display: 'flex',
                alignItems: 'flex-end',
                justifyContent: 'space-between',
                flexWrap: 'wrap',
                gap: '20px',
                padding: '24px 28px',
                backgroundColor: '#ffffff', // 밝은 배경 복원
                borderRadius: '20px',
                border: '1px solid #e2e8f0', // 밝은 보더 복원
                boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.03)'
            }}
        >
            {/* 필터 입력 필드 영역 */}
            <div style={{
                display: 'flex',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '18px',
                flex: 1
            }}>
                {children ? children : fields.map((f, idx) => (
                    <div key={idx} style={{ display: 'flex', flexDirection: 'column', gap: '8px', minWidth: '180px' }}>
                        <label style={{ fontSize: '13px', fontWeight: '700', color: '#64748b', display: 'flex', alignItems: 'center', gap: '6px' }}>
                            {f.icon && <span style={{ fontSize: '14px' }}>{f.icon}</span>} {f.label}
                        </label>
                        {f.type === 'select' ? (
                            <select
                                value={f.value}
                                onChange={f.onChange}
                                style={{
                                    padding: '9px 14px',
                                    border: '1px solid #cbd5e1',
                                    borderRadius: '10px',
                                    fontSize: '13.5px',
                                    backgroundColor: '#ffffff', // 하얀색 인풋 복원
                                    color: '#0f172a',
                                    outline: 'none',
                                    cursor: 'pointer',
                                    boxShadow: 'inset 0 1px 2px rgba(0,0,0,0.02)',
                                    transition: 'border-color 0.2s'
                                }}
                                onFocus={e => e.currentTarget.style.borderColor = '#6366f1'}
                                onBlur={e => e.currentTarget.style.borderColor = '#cbd5e1'}
                            >
                                {f.options?.map((opt, oIdx) => (
                                    <option key={oIdx} value={opt.value}>{opt.label}</option>
                                ))}
                            </select>
                        ) : (
                            <input
                                type={f.type || 'text'}
                                value={f.value}
                                onChange={f.onChange}
                                placeholder={f.placeholder || `${f.label} 검색`}
                                style={{
                                    padding: '9px 14px',
                                    border: '1px solid #cbd5e1',
                                    borderRadius: '10px',
                                    fontSize: '13.5px',
                                    backgroundColor: '#ffffff', // 하얀색 인풋 복원
                                    color: '#0f172a',
                                    outline: 'none',
                                    boxShadow: 'inset 0 1px 2px rgba(0,0,0,0.02)',
                                    transition: 'border-color 0.2s'
                                }}
                                onFocus={e => e.currentTarget.style.borderColor = '#6366f1'}
                                onBlur={e => e.currentTarget.style.borderColor = '#cbd5e1'}
                            />
                        )}
                    </div>
                ))}
            </div>

            {/* 필터 검색/초기화 버튼 그룹 */}
            <div style={{
                display: 'flex',
                alignItems: 'center',
                gap: '10px',
                flexWrap: 'wrap',
                flexShrink: 0
            }}>
                {onReset && (
                    <button
                        onClick={onReset}
                        style={{
                            padding: '9px 18px',
                            backgroundColor: '#ffffff',
                            color: '#475569',
                            border: '1px solid #cbd5e1',
                            borderRadius: '10px',
                            cursor: 'pointer',
                            fontSize: '13px',
                            fontWeight: '600',
                            transition: 'all 0.2s ease-in-out',
                            whiteSpace: 'nowrap'
                        }}
                        onMouseEnter={e => {
                            // 호버 시 초기화 버튼 배경 및 텍스트 강조
                            e.currentTarget.style.background = '#f8fafc';
                            e.currentTarget.style.color = '#0f172a';
                        }}
                        onMouseLeave={e => {
                            // 호버 해제 시 초기화 버튼 기본 스타일 복원
                            e.currentTarget.style.background = '#ffffff';
                            e.currentTarget.style.color = '#475569';
                        }}
                    >
                        ♻️ 초기화
                    </button>
                )}
                {onSearch && (
                    <button
                        onClick={onSearch}
                        style={{
                            padding: '9px 22px',
                            background: 'linear-gradient(135deg, #4f46e5, #6366f1)',
                            color: '#ffffff',
                            border: 'none',
                            borderRadius: '10px',
                            cursor: 'pointer',
                            fontSize: '13px',
                            fontWeight: '700',
                            boxShadow: '0 4px 12px rgba(99, 102, 241, 0.2)',
                            transition: 'all 0.2s ease-in-out',
                            whiteSpace: 'nowrap'
                        }}
                        onMouseEnter={e => {
                            // 호버 시 조회 버튼 부상 효과 및 그림자 강조
                            e.currentTarget.style.transform = 'translateY(-1px)';
                            e.currentTarget.style.boxShadow = '0 6px 16px rgba(99, 102, 241, 0.35)';
                        }}
                        onMouseLeave={e => {
                            // 호버 해제 시 조회 버튼 기본 위치 및 그림자 복원
                            e.currentTarget.style.transform = 'none';
                            e.currentTarget.style.boxShadow = '0 4px 12px rgba(99, 102, 241, 0.2)';
                        }}
                    >
                        🔍 조회
                    </button>
                )}
            </div>
        </div>
    );
};

export default DashboardFilterBar;
