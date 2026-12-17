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
    const { value: initialValue, values = [], onValueChange, stopEditing, eGridCell } = props;
    // 현재 선택 값 상태, 동기 반환용 ref, 포털 드롭다운 보정 좌표 상태
    const [selectedValue, setSelectedValue] = useState(initialValue ?? '');
    const valueRef = useRef(initialValue ?? '');
    const [coords, setCoords] = useState(null);

    // AG-Grid ICellEditor 필수 메서드(getValue, isPopup) 노출
    useImperativeHandle(ref, () => ({
        getValue: () => valueRef.current,
        isPopup: () => false,
    }));

    // 셀 위치(getBoundingClientRect)를 루트/바디 CSS zoom 배율로 나누어 포털 좌표 보정
    useEffect(() => {
        const updateCoords = () => {
            if (!eGridCell) return;
            // 1. 클릭된 셀의 뷰포트 좌표 및 html/body zoom 배율 조회
            const rect = eGridCell.getBoundingClientRect();
            const docZoom = parseFloat(window.getComputedStyle(document.documentElement).zoom) || 1;
            const bodyZoom = parseFloat(window.getComputedStyle(document.body).zoom) || 1;
            const effectiveZoom = docZoom * bodyZoom;

            // 2. zoom 보정된 fixed 좌표 및 최소 폭(140px) 계산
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

    // ESC 키 입력 시 편집 취소(rollback) 처리
    useEffect(() => {
        const handleKeyDown = (e) => {
            if (e.key === 'Escape') {
                stopEditing(true);
            }
        };
        window.addEventListener('keydown', handleKeyDown);
        return () => window.removeEventListener('keydown', handleKeyDown);
    }, [stopEditing]);

    /**
     * 드롭다운 옵션 선택 시 ref·상태를 갱신하고 AG-Grid 편집을 확정 종료합니다.
     * @param {string} val - 선택한 옵션 값
     */
    const handleSelect = (val) => {
        // 1. 동기 ref 및 React 상태 갱신
        valueRef.current = val;
        setSelectedValue(val);
        // 2. AG-Grid v35 CellEditorComponentProxy(reactiveCustomComponents) 공식 값 전달 콜백 호출
        if (typeof onValueChange === 'function') {
            onValueChange(val);
        }
        // 3. 셀 편집 확정 종료 → onCellValueChanged 트리거
        stopEditing(false);
    };

    if (!coords) return null;

    return ReactDOM.createPortal(
        <div
            className="portal-select-backdrop ag-custom-component-popup"
            style={{
                position: 'fixed',
                inset: 0,
                zIndex: 1500,
                backgroundColor: 'transparent',
            }}
            onMouseDown={(e) => {
                if (e.target === e.currentTarget) {
                    e.preventDefault();
                    e.stopPropagation();
                    stopEditing(true);
                }
            }}
        >
            <div
                className="portal-select-dropdown ag-custom-component-popup"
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
                            className="portal-select-option ag-custom-component-popup"
                            onMouseDown={(e) => {
                                e.preventDefault();
                                e.stopPropagation();
                                handleSelect(opt);
                            }}
                            onClick={(e) => {
                                e.preventDefault();
                                e.stopPropagation();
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
