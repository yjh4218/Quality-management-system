import React, { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import ReactDOM from 'react-dom';

/**
 * @fileoverview AG-Grid v35용 Zoom 보정 Portal 셀렉트 에디터 컴포넌트
 * @description `html { zoom: 0.8 }` 등 루트/바디 CSS `zoom`이 적용된 환경에서도 클릭한 셀(`eGridCell`)의 `getBoundingClientRect()`를 `docZoom * bodyZoom`으로 나누어 보정하고,
 *              `ReactDOM.createPortal(..., document.body)`로 드롭다운을 렌더링해 그리드 `overflow` 잘림 없이 셀 바로 아래에 정확히 정렬합니다.
 *              Tailwind CSS 미사용 (`.portal-select-*` 클래스 및 인라인 `style` 전용).
 * @api 없음 (AG-Grid `ICellEditor` 인터페이스 `getValue`, `isPopup` 구현)
 * @related DataGrid
 * @param {Object} props - AG-Grid 셀 에디터 props (`value`, `values`, `stopEditing`, `eGridCell`)
 * @param {React.Ref} ref - AG-Grid 에디터 인스턴스 ref (`getValue`, `isPopup` 노출)
 * @returns {React.ReactPortal|null} `document.body` 포털 드롭다운 또는 null
 */
const PortalSelectCellEditor = forwardRef((props, ref) => {
    const { value: initialValue, values = [], stopEditing, eGridCell } = props;
    const [selectedValue, setSelectedValue] = useState(initialValue ?? '');
    const valueRef = useRef(initialValue ?? '');
    const [coords, setCoords] = useState(null);

    useImperativeHandle(ref, () => ({
        getValue: () => valueRef.current,
        isPopup: () => false,
    }));

    useEffect(() => {
        const updateCoords = () => {
            if (!eGridCell) return;
            const rect = eGridCell.getBoundingClientRect();
            const docZoom = parseFloat(window.getComputedStyle(document.documentElement).zoom) || 1;
            const bodyZoom = parseFloat(window.getComputedStyle(document.body).zoom) || 1;
            const effectiveZoom = docZoom * bodyZoom;

            setCoords({
                left: rect.left / effectiveZoom,
                top: (rect.bottom + 2) / effectiveZoom,
                width: Math.max(rect.width / effectiveZoom, 140),
            });
        };

        updateCoords();
        window.addEventListener('resize', updateCoords);
        window.addEventListener('scroll', updateCoords, true);
        return () => {
            window.removeEventListener('resize', updateCoords);
            window.removeEventListener('scroll', updateCoords, true);
        };
    }, [eGridCell]);

    useEffect(() => {
        const handleKeyDown = (e) => {
            if (e.key === 'Escape') {
                stopEditing(true);
            }
        };
        window.addEventListener('keydown', handleKeyDown);
        return () => window.removeEventListener('keydown', handleKeyDown);
    }, [stopEditing]);

    const handleSelect = (val) => {
        valueRef.current = val;
        setSelectedValue(val);
        stopEditing(false);
    };

    if (!coords) return null;

    return ReactDOM.createPortal(
        <div
            className="portal-select-backdrop"
            style={{
                position: 'fixed',
                inset: 0,
                zIndex: 1500,
                backgroundColor: 'transparent',
            }}
            onMouseDown={(e) => {
                if (e.target === e.currentTarget) {
                    stopEditing(true);
                }
            }}
        >
            <div
                className="portal-select-dropdown"
                role="listbox"
                style={{
                    position: 'fixed',
                    left: `${coords.left}px`,
                    top: `${coords.top}px`,
                    minWidth: `${coords.width}px`,
                    maxHeight: '240px',
                    overflowY: 'auto',
                    backgroundColor: '#ffffff',
                    border: '1px solid #cbd5e1',
                    borderRadius: '8px',
                    boxShadow: '0 10px 25px -5px rgba(15, 23, 42, 0.16), 0 4px 10px -4px rgba(15, 23, 42, 0.1)',
                    padding: '4px',
                    zIndex: 1501,
                }}
            >
                {values.map((opt) => {
                    const isSelected = opt === selectedValue;
                    return (
                        <div
                            key={opt}
                            role="option"
                            aria-selected={isSelected}
                            className="portal-select-option"
                            onMouseDown={(e) => {
                                e.preventDefault();
                                e.stopPropagation();
                                handleSelect(opt);
                            }}
                            style={{
                                padding: '7px 10px',
                                fontSize: '12.5px',
                                fontWeight: isSelected ? 700 : 500,
                                color: isSelected ? '#1d4ed8' : '#1e293b',
                                backgroundColor: isSelected ? '#eff6ff' : '#ffffff',
                                borderRadius: '6px',
                                cursor: 'pointer',
                                whiteSpace: 'nowrap',
                                display: 'flex',
                                alignItems: 'center',
                                justifyContent: 'space-between',
                            }}
                            onMouseEnter={(e) => {
                                if (!isSelected) e.currentTarget.style.backgroundColor = '#f8fafc';
                            }}
                            onMouseLeave={(e) => {
                                if (!isSelected) e.currentTarget.style.backgroundColor = '#ffffff';
                            }}
                        >
                            <span>{opt}</span>
                            {isSelected && <span style={{ fontSize: '11px', marginLeft: '8px' }}>✓</span>}
                        </div>
                    );
                })}
            </div>
        </div>,
        document.body
    );
});

PortalSelectCellEditor.displayName = 'PortalSelectCellEditor';

export default PortalSelectCellEditor;
