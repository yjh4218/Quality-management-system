import React, { useState, useEffect } from 'react';

/**
 * @fileoverview 테이블 뷰 밀도 조절기 컴포넌트
 * @description 그리드 행 높이를 '컴팩트(`compact`, 38px)'와 '기본(`comfortable`, 54px)' 모드로 토글하고, 선택 상태를 `localStorage`(`qms_density_${storageKey}`)에 저장합니다.
 *              Tailwind CSS 미사용 (인라인 `style` 전용).
 * @api 없음 (localStorage 연동)
 * @related DataGrid
 * @param {Object} props
 * @param {'compact'|'comfortable'} [props.density] - 제어 모드(controlled) 밀도 값
 * @param {Function} [props.onDensityChange] - 밀도 변경 콜백 `(newDensity, rowHeightPx) => void`
 * @param {string} [props.storageKey='grid_density_default'] - localStorage 저장 키 접미사
 * @returns {JSX.Element} 밀도 전환 토글 버튼 그룹
 */
const GridDensityToggle = ({
    density: controlledDensity,
    onDensityChange,
    storageKey = 'grid_density_default'
}) => {
    // 초기 밀도 상태: 제어 prop 우선, 미지정 시 localStorage 저장값('comfortable' 기본) 로드
    const [density, setDensity] = useState(() => {
        if (controlledDensity) return controlledDensity;
        try {
            return localStorage.getItem(`qms_density_${storageKey}`) || 'comfortable';
        } catch {
            return 'comfortable';
        }
    });

    // 외부 제어(controlledDensity) 값 변경 시 내부 상태 동기화
    useEffect(() => {
        if (controlledDensity) {
            setDensity(controlledDensity);
        }
    }, [controlledDensity]);

    /**
     * 선택한 밀도 모드를 저장하고 부모 컴포넌트에 행 높이(38px / 54px)를 전달합니다.
     * @param {'compact'|'comfortable'} newDensity - 선택한 밀도 모드
     */
    const handleSelect = (newDensity) => {
        // 1. 내부 상태 반영 및 localStorage 영속화
        setDensity(newDensity);
        try {
            localStorage.setItem(`qms_density_${storageKey}`, newDensity);
        } catch (e) {
            console.error('Save density failed', e);
        }
        // 2. 콜백으로 밀도 키와 AG-Grid 표준 행 높이(px) 전달
        if (onDensityChange) {
            onDensityChange(newDensity, newDensity === 'compact' ? 38 : 54);
        }
    };

    return (
        <div style={{
            display: 'inline-flex',
            alignItems: 'center',
            background: '#f1f5f9',
            border: '1px solid #cbd5e1',
            borderRadius: '6px',
            padding: '2px',
            gap: '2px'
        }} title="테이블 행 높이 및 표시 밀도 조절">
            <button
                type="button"
                onClick={() => handleSelect('compact')}
                style={{
                    background: density === 'compact' ? '#2563eb' : 'transparent',
                    color: density === 'compact' ? '#ffffff' : '#64748b',
                    border: 'none',
                    borderRadius: '4px',
                    padding: '3px 8px',
                    fontSize: '11px',
                    fontWeight: 700,
                    cursor: 'pointer',
                    transition: 'all 0.15s'
                }}
            >
                📐 컴팩트
            </button>
            <button
                type="button"
                onClick={() => handleSelect('comfortable')}
                style={{
                    background: density === 'comfortable' ? '#2563eb' : 'transparent',
                    color: density === 'comfortable' ? '#ffffff' : '#64748b',
                    border: 'none',
                    borderRadius: '4px',
                    padding: '3px 8px',
                    fontSize: '11px',
                    fontWeight: 700,
                    cursor: 'pointer',
                    transition: 'all 0.15s'
                }}
            >
                📏 기본
            </button>
        </div>
    );
};

export default GridDensityToggle;
