import { useState, useEffect, useMemo, useCallback } from 'react';

const NARROW_VIEWPORT_BREAKPOINT = 1280;
const MAX_PINNED_WIDTH_RATIO = 0.35;

/**
 * 뷰포트 폭에 따라 AG-Grid 열고정(pinned)을 자동 제어하고,
 * 데스크톱(>=1280px)에서는 열고정 ON/OFF 토글 및 전체 폭 35% 상한을 보장합니다.
 */
export default function useResponsiveGridColumns(columnDefs) {
    const [windowWidth, setWindowWidth] = useState(() =>
        typeof window !== 'undefined' ? window.innerWidth : 1440
    );
    const [pinEnabled, setPinEnabled] = useState(true);

    useEffect(() => {
        if (typeof window === 'undefined') return;
        const onResize = () => setWindowWidth(window.innerWidth);
        window.addEventListener('resize', onResize);
        return () => window.removeEventListener('resize', onResize);
    }, []);

    const isNarrowViewport = windowWidth < NARROW_VIEWPORT_BREAKPOINT;
    const effectivePinEnabled = !isNarrowViewport && pinEnabled;

    const togglePin = useCallback(() => {
        setPinEnabled((prev) => !prev);
    }, []);

    const processedColumnDefs = useMemo(() => {
        if (!Array.isArray(columnDefs)) return columnDefs;

        const stripPins = (cols) =>
            cols.map((col) => {
                const next = { ...col, pinned: undefined };
                if (Array.isArray(col.children)) {
                    next.children = stripPins(col.children);
                }
                return next;
            });

        if (!effectivePinEnabled) {
            return stripPins(columnDefs);
        }

        // 데스크톱(>=1280px): 고정 컬럼 폭 합계가 뷰포트/테이블 폭의 35%를 넘지 않도록 제한
        const maxPinnedBudget = Math.max(240, Math.floor(windowWidth * MAX_PINNED_WIDTH_RATIO));
        let usedPinnedWidth = 0;

        // 우측 액션 컬럼 먼저 예산 배분(주요 액션 버튼 유지), 이후 좌측 컬럼 순차 배분
        const rightIndices = new Set();
        columnDefs.forEach((col, idx) => {
            if (col?.pinned === 'right') {
                const w = Number(col.width || col.minWidth || 120);
                if (usedPinnedWidth + w <= maxPinnedBudget) {
                    usedPinnedWidth += w;
                    rightIndices.add(idx);
                }
            }
        });

        const leftIndices = new Set();
        columnDefs.forEach((col, idx) => {
            if (col?.pinned === 'left') {
                const w = Number(col.width || col.minWidth || 120);
                if (usedPinnedWidth + w <= maxPinnedBudget) {
                    usedPinnedWidth += w;
                    leftIndices.add(idx);
                }
            }
        });

        return columnDefs.map((col, idx) => {
            if (col?.pinned === 'right' && !rightIndices.has(idx)) {
                return { ...col, pinned: undefined };
            }
            if (col?.pinned === 'left' && !leftIndices.has(idx)) {
                return { ...col, pinned: undefined };
            }
            return col;
        });
    }, [columnDefs, effectivePinEnabled, windowWidth]);

    return {
        processedColumnDefs,
        pinEnabled: effectivePinEnabled,
        canTogglePin: !isNarrowViewport,
        togglePin
    };
}
