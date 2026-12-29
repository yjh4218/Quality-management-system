/**
 * @fileoverview 뷰포트 너비 기반 AG-Grid 열고정(Pinned) 자동 제어 및 폭 예산 관리 훅
 * @description 1280px 미만 좁은 화면에서는 열고정을 자동 해제하여 가로 스크롤을 확보하고,
 * 데스크톱(>=1280px)에서는 열고정 토글 및 전체 뷰포트 폭의 35% 상한 내에서 우측→좌측 순으로 고정을 배분합니다.
 * @related useGridTabRecovery.js, useGridStatePersistence.js
 */

import { useState, useEffect, useMemo, useCallback } from 'react';

const NARROW_VIEWPORT_BREAKPOINT = 1280;
const MAX_PINNED_WIDTH_RATIO = 0.35;

/**
 * 뷰포트 폭에 따라 AG-Grid 열고정(pinned)을 자동 제어하고,
 * 데스크톱(>=1280px)에서는 열고정 ON/OFF 토글 및 전체 폭 35% 상한을 보장합니다.
 *
 * @param {Array<Object>} columnDefs - 원본 AG-Grid 컬럼 정의 배열
 * @returns {{ processedColumnDefs: Array<Object>, pinEnabled: boolean, canTogglePin: boolean, togglePin: Function }}
 * 가공된 컬럼 정의, 현재 고정 활성화 여부, 토글 가능 여부, 토글 함수
 */
export default function useResponsiveGridColumns(columnDefs: any[]) {
    // 현재 뷰포트 너비 및 데스크톱 열고정 ON/OFF 상태
    const [windowWidth, setWindowWidth] = useState(() =>
        typeof window !== 'undefined' ? window.innerWidth : 1440
    );
    const [pinEnabled, setPinEnabled] = useState(true);

    // 윈도우 리사이즈 이벤트 구독
    useEffect(() => {
        if (typeof window === 'undefined') return;
        const onResize = () => setWindowWidth(window.innerWidth);
        window.addEventListener('resize', onResize);
        return () => window.removeEventListener('resize', onResize);
    }, []);

    // 1280px 미만에서는 열고정 자동 비활성화
    const isNarrowViewport = windowWidth < NARROW_VIEWPORT_BREAKPOINT;
    const effectivePinEnabled = !isNarrowViewport && pinEnabled;

    /** 데스크톱 환경에서 열고정 ON/OFF를 전환합니다. */
    const togglePin = useCallback(() => {
        setPinEnabled((prev) => !prev);
    }, []);

    // 뷰포트 폭과 35% 예산에 맞춰 열고정(pinned)을 재계산한 컬럼 정의 메모이제이션
    const processedColumnDefs = useMemo(() => {
        if (!Array.isArray(columnDefs)) return columnDefs;

        const stripPins = (cols: any[]) =>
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
