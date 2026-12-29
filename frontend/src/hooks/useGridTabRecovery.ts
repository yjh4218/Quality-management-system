/**
 * @fileoverview MDI 탭 전환 및 리사이즈 시 AG-Grid 뷰포트/행/오버레이 복구 훅
 * @description 오프스크린 상태에서 온스크린으로 탭 전환될 때 AG-Grid 가상 스크롤러가
 * 빈 화면으로 멈추거나 'No Rows To Show' 오버레이가 잔존하는 현상을 3단계 타이밍(rAF, 50ms, 150ms)으로 복원합니다.
 * @related useGridStatePersistence.js, useResponsiveGridColumns.js
 */

import { useEffect, useRef } from 'react';

/**
 * 탭 전환(오프스크린 → 온스크린) 시 AG-Grid의 가상 스크롤러(Virtualization Engine)가
 * 행(rows) 렌더링을 멈추거나 백지로 남는 현상을 방지하고,
 * 탭 활성화 즉시 화면을 온전히 복원 및 동기화하는 훅입니다.
 *
 * @description 복원 시 다음 절차를 순차 실행합니다:
 * 1) 1280px 미만 뷰포트에서 고정 컬럼(`pinned`) 자동 해제
 * 2) `checkGridSize()`로 뷰포트 크기 재측정
 * 3) 행 데이터 존재 시 `setGridOption('rowData', ...)` 동기화 및 `hideOverlay()`로 오버레이 제거
 * 4) `redrawRows()` 및 `refreshCells({ force: true })` 강제 리프레시
 * 5) 옵션에 따라 `sizeColumnsToFit()` 및 `onRecover` 콜백 실행
 * @param {React.RefObject} gridRef - AgGridReact ref 객체
 * @param {boolean} isActive - 현재 탭이 활성화 상태인지 여부
 * @param {Object} [options={}] - 추가 복구 옵션
 * @param {boolean} [options.sizeColumnsToFit=false] - 복원 시 컬럼 너비를 그리드 폭에 맞출지 여부
 * @param {Function|null} [options.onRecover=null] - 150ms 최종 복원 완료 후 실행할 콜백 함수
 * @param {Array|null} [options.rowData=null] - 최신 행 데이터 참조 (오버레이/빈 그리드 복구용)
 * @returns {void}
 */
export default function useGridTabRecovery(gridRef: { current: any }, isActive: boolean, options: { rowData?: unknown; [key: string]: any } = {}): void {
    const { sizeColumnsToFit = false, onRecover = null, rowData = null } = options;
    const isFirstMount = useRef(true);
    const rowDataRef = useRef(rowData);
    rowDataRef.current = rowData;

    const refreshGrid = () => {
        if (!gridRef?.current?.api) return;

        const api = gridRef.current.api;

        const executeRecovery = () => {
            try {
                // 0) 1280px 미만(모바일/소형 모니터)에서는 열고정(pinned) 자동 해제하여 가로 스크롤 보장
                if (typeof window !== 'undefined' && window.innerWidth < 1280 && typeof api.getAllGridColumns === 'function' && typeof api.setColumnsPinned === 'function') {
                    const allCols = api.getAllGridColumns() || [];
                    const pinnedCols = allCols.filter((c) => typeof c.isPinned === 'function' && c.isPinned());
                    if (pinnedCols.length > 0) {
                        api.setColumnsPinned(pinnedCols, null);
                    }
                }
                // 1) 그리드 뷰포트 크기 강제 재측정 (AG Grid 31+)
                if (typeof api.checkGridSize === 'function') {
                    api.checkGridSize();
                }
                // 2) 행 데이터가 존재할 경우 No Rows To Show 오버레이 제거 및 행 노드 재동기화
                const latestRows = rowDataRef.current ?? (typeof api.getGridOption === 'function' ? api.getGridOption('rowData') : null);
                const hasRows = Array.isArray(latestRows)
                    ? latestRows.length > 0
                    : (typeof api.getDisplayedRowCount === 'function' && api.getDisplayedRowCount() > 0);
                if (hasRows) {
                    if (Array.isArray(rowDataRef.current) && typeof api.getDisplayedRowCount === 'function' && api.getDisplayedRowCount() === 0 && typeof api.setGridOption === 'function') {
                        api.setGridOption('rowData', rowDataRef.current);
                    }
                    if (typeof api.hideOverlay === 'function') {
                        api.hideOverlay();
                    }
                }
                // 3) 행 노드 재렌더링 및 셀 내용 강제 리프레시
                if (typeof api.redrawRows === 'function') {
                    api.redrawRows();
                }
                if (typeof api.refreshCells === 'function') {
                    api.refreshCells({ force: true });
                }
                // 3) 컬럼 너비 맞춤 (옵션)
                if (sizeColumnsToFit && typeof api.sizeColumnsToFit === 'function') {
                    api.sizeColumnsToFit();
                }
            } catch (err) {
                // Ignore transient layout errors during transition
            }
        };

        // 1단계: rAF 즉각 복원
        requestAnimationFrame(() => {
            executeRecovery();
        });

        // 2단계: 브라우저 DOM 렌더링 완료 후 2차 보정 (50ms)
        const t1 = setTimeout(() => {
            executeRecovery();
        }, 50);

        // 3단계: 복잡한 flex 뷰포트 레이아웃 안정화 (150ms)
        const t2 = setTimeout(() => {
            executeRecovery();
            if (typeof onRecover === 'function') {
                try {
                    onRecover();
                } catch (e) {
                    // Ignore
                }
            }
        }, 150);

        return () => {
            clearTimeout(t1);
            clearTimeout(t2);
        };
    };

    // 1. isActive prop 변화 감지 (false -> true 복귀 시 즉시 복원)
    useEffect(() => {
        if (isFirstMount.current) {
            isFirstMount.current = false;
            // 최초 마운트가 활성 탭 상태일 때도 안정적인 렌더링을 위해 보정
            if (isActive) {
                const cleanup = refreshGrid();
                return cleanup;
            }
            return;
        }

        if (isActive) {
            const cleanup = refreshGrid();
            return cleanup;
        }
    }, [isActive]);

    // 2. 전역 탭 활성화 커스텀 이벤트 및 윈도우 리사이즈 보정 수신
    useEffect(() => {
        const handleTabActivated = () => {
            if (isActive) {
                refreshGrid();
            }
        };

        window.addEventListener('qms-tab-activated', handleTabActivated);
        window.addEventListener('resize', handleTabActivated);

        return () => {
            window.removeEventListener('qms-tab-activated', handleTabActivated);
            window.removeEventListener('resize', handleTabActivated);
        };
    }, [isActive]);
}
