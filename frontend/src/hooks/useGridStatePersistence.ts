/**
 * @fileoverview AG-Grid 컬럼 상태(너비, 순서, 숨김, 정렬 등) localStorage 영속화 훅
 * @description 사용자가 조정한 AG-Grid 컬럼 레이아웃을 디바운스 저장하고 마운트/그리드 API 준비 시 복원합니다.
 * @related useGridTabRecovery.js, useResponsiveGridColumns.js
 */

import { useEffect, useRef, useCallback } from 'react';

/**
 * AG-Grid의 컬럼 설정(컬럼 너비, 순서, 숨김 여부, 정렬 등)을 `localStorage`에 영속화하여,
 * 화면을 새로고침하거나 탭을 닫았다 다시 열어도 사용자가 조정한 컬럼 레이아웃을 복원하는 훅입니다.
 *
 * @description `isApplyingRef` 플래그로 상태 복원 중 발생하는 변경 이벤트의 재저장을 차단하며,
 * 마운트 시 `gridRef.current.api`가 준비될 때까지 최대 20회(100ms 간격) 폴링 후 복원을 수행합니다.
 * @param {React.RefObject} gridRef - AgGridReact ref 객체
 * @param {string} storageKey - `localStorage`에 저장될 고유 키 (예: `'qms_grid_product_master'`)
 * @returns {{ saveColumnState: Function, restoreColumnState: Function, resetColumnState: Function }}
 * 컬럼 상태 저장/복원/초기화 함수 객체
 */
export default function useGridStatePersistence(gridRef: { current: any }, storageKey: string | null | undefined) {
    // 상태 복원 중 재저장 방지 플래그 및 디바운스 타이머
    const isApplyingRef = useRef(false);
    const saveTimerRef = useRef(null);

    // 컬럼 상태 저장 (디바운스 300ms)
    const saveState = useCallback(() => {
        // 복원 적용 중이거나 그리드 API 미준비 시 저장 차단
        if (!storageKey || !gridRef?.current?.api || isApplyingRef.current) return;

        if (saveTimerRef.current) {
            clearTimeout(saveTimerRef.current);
        }

        saveTimerRef.current = setTimeout(() => {
            try {
                const api = gridRef.current?.api;
                if (!api) return;

                const columnState = typeof api.getColumnState === 'function' ? api.getColumnState() : null;
                if (columnState && Array.isArray(columnState) && columnState.length > 0) {
                    localStorage.setItem(storageKey, JSON.stringify(columnState));
                }
            } catch (err) {
                // Ignore localStorage errors (e.g. quota or privacy mode)
            }
        }, 300);
    }, [gridRef, storageKey]);

    // 컬럼 상태 복원
    const restoreState = useCallback(() => {
        if (!storageKey || !gridRef?.current?.api) return;

        try {
            // 1. localStorage에서 저장된 컬럼 상태 배열 파싱
            const saved = localStorage.getItem(storageKey);
            if (!saved) return;

            const parsed = JSON.parse(saved);
            if (!Array.isArray(parsed) || parsed.length === 0) return;

            // 2. 복원 중 변경 이벤트가 재저장되지 않도록 isApplyingRef 잠금 후 적용
            const api = gridRef.current.api;
            if (typeof api.applyColumnState === 'function') {
                isApplyingRef.current = true;
                api.applyColumnState({
                    state: parsed,
                    applyOrder: true
                });
                setTimeout(() => {
                    isApplyingRef.current = false;
                }, 100);
            }
        } catch (err) {
            // Safe fallback if schema changed
            isApplyingRef.current = false;
        }
    }, [gridRef, storageKey]);

    // 컬럼 상태 초기화
    const resetColumnState = useCallback(() => {
        if (!storageKey || !gridRef?.current?.api) return;

        try {
            localStorage.removeItem(storageKey);
            const api = gridRef.current.api;
            if (typeof api.resetColumnState === 'function') {
                api.resetColumnState();
            }
        } catch (err) {
            // Ignore
        }
    }, [gridRef, storageKey]);

    // 그리드 마운트 및 준비 시 복원 & 이벤트 바인딩
    useEffect(() => {
        if (!storageKey || !gridRef?.current) return;

        let checkInterval = null;
        let attempts = 0;

        const tryRestore = () => {
            if (gridRef.current?.api) {
                restoreState();
                if (checkInterval) clearInterval(checkInterval);
            } else if (++attempts > 20) {
                if (checkInterval) clearInterval(checkInterval);
            }
        };

        // 그리드 API 준비 대기
        tryRestore();
        if (!gridRef.current?.api) {
            checkInterval = setInterval(tryRestore, 100);
        }

        return () => {
            if (checkInterval) clearInterval(checkInterval);
            if (saveTimerRef.current) clearTimeout(saveTimerRef.current);
        };
    }, [storageKey, gridRef, restoreState]);

    return {
        saveColumnState: saveState,
        restoreColumnState: restoreState,
        resetColumnState
    };
}

