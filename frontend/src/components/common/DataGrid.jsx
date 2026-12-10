import React, { useRef, useState, useCallback, useEffect } from 'react';
import { AgGridReact } from 'ag-grid-react';
import useGridStatePersistence from '../../hooks/useGridStatePersistence';
import useGridTabRecovery from '../../hooks/useGridTabRecovery';
import useResponsiveGridColumns from '../../hooks/useResponsiveGridColumns';
import CommonLoadingView from './CommonLoadingView';

/**
 * QMS 표준 DataGrid 컴포넌트
 * - rowHeight={54} 표준 준수
 * - 컬럼별 플로팅 필터 비활성화 (정렬, 리사이즈만 허용)
 * - 좌측 "전체 N건" 카운터 노출
 * - 하단 중앙 정렬 페이지네이션 바 내장
 * - 마우스 hover 시 bg-blue-50/50 및 cursor-pointer 적용을 위한 클래스 매핑
 */
const DataGrid = React.forwardRef(({
    rowData = [],
    columnDefs = [],
    onRowDoubleClicked,
    paginationPageSize: initialPageSize = 50,
    className = "",
    storageKey = null,
    gridKey = null,
    isActive = true,
    loading = false,
    loadingMessage = '데이터를 조회하고 정리하는 중입니다...',
    onColumnResized,
    onColumnMoved,
    onSortChanged,
    onColumnVisible,
    onColumnPinned,
    ...props
}, ref) => {
    const internalRef = useRef(null);
    const gridRef = ref || internalRef;
    const effectiveKey = storageKey || gridKey;

    useGridTabRecovery(gridRef, isActive, { rowData });
    const { saveColumnState } = useGridStatePersistence(gridRef, effectiveKey);
    const { processedColumnDefs } = useResponsiveGridColumns(columnDefs);

    const [currentPage, setCurrentPage] = useState(0);
    const [totalPages, setTotalPages] = useState(1);
    const [pageSize, setPageSize] = useState(initialPageSize);

    const onPaginationChanged = useCallback(() => {
        if (gridRef.current && gridRef.current.api) {
            setCurrentPage(gridRef.current.api.paginationGetCurrentPage());
            setTotalPages(gridRef.current.api.paginationGetTotalPages());
        }
    }, [gridRef]);

    const handlePageSizeChange = (e) => {
        const newSize = Number(e.target.value);
        setPageSize(newSize);
        if (gridRef.current && gridRef.current.api) {
            const api = gridRef.current.api;
            if (typeof api.setGridOption === 'function') {
                api.setGridOption('paginationPageSize', newSize);
            } else if (typeof api.paginationSetPageSize === 'function') {
                api.paginationSetPageSize(newSize);
            }
        }
    };

    // rowData 또는 pageSize 변경 시 페이징 상태 강제 업데이트
    useEffect(() => {
        if (gridRef.current && gridRef.current.api) {
            const api = gridRef.current.api;
            if (typeof api.setGridOption === 'function') {
                api.setGridOption('paginationPageSize', pageSize);
            } else if (typeof api.paginationSetPageSize === 'function') {
                api.paginationSetPageSize(pageSize);
            }
            if (typeof api.paginationGetCurrentPage === 'function') {
                setCurrentPage(api.paginationGetCurrentPage());
            }
            if (typeof api.paginationGetTotalPages === 'function') {
                setTotalPages(api.paginationGetTotalPages() || 1);
            }
        }
    }, [rowData, pageSize, gridRef]);

    const pageBtnStyle = (disabled) => ({
        padding: '6px 10px',
        borderRadius: '8px',
        border: '1px solid #e2e8f0',
        color: '#475569',
        backgroundColor: '#ffffff',
        cursor: disabled ? 'not-allowed' : 'pointer',
        opacity: disabled ? 0.4 : 1,
        fontSize: '12px'
    });

    return (
        <div className={className} style={{ display: 'flex', flexDirection: 'column', width: '100%', minWidth: 0, maxWidth: '100%', gap: '12px' }}>
            {/* 상단 툴바: 좌측 전체 건수 */}
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', padding: '0 4px' }}>
                <span style={{ fontSize: '13.5px', fontWeight: 600, color: '#374151' }}>
                    전체 <span style={{ color: '#2563eb', fontWeight: 700 }}>{rowData.length}</span>건
                </span>
            </div>

            {/* 그리드 컨테이너 */}
            <div
                className="ag-theme-alpine"
                style={{
                    position: 'relative',
                    width: '100%',
                    minWidth: 0,
                    maxWidth: '100%',
                    overflow: 'hidden',
                    borderRadius: '12px',
                    border: '1px solid #e5e7eb',
                    boxShadow: '0 1px 2px rgba(0,0,0,0.04)',
                    backgroundColor: '#ffffff',
                    height: '520px'
                }}
            >
                {loading && isActive && (
                    <CommonLoadingView variant="page" message={loadingMessage} />
                )}
                <AgGridReact
                    ref={gridRef}
                    theme="legacy"
                    domLayout="normal"
                    popupParent={typeof document !== 'undefined' ? document.body : undefined}
                    alwaysShowHorizontalScroll={false}
                    rowData={rowData}
                    columnDefs={processedColumnDefs}
                    rowHeight={54}
                    headerHeight={48}
                    pagination={true}
                    paginationPageSize={pageSize}
                    suppressPaginationPanel={true}
                    onPaginationChanged={onPaginationChanged}
                    onRowDoubleClicked={onRowDoubleClicked}
                    onColumnResized={(params) => {
                        if (effectiveKey) saveColumnState();
                        if (onColumnResized) onColumnResized(params);
                    }}
                    onColumnMoved={(params) => {
                        if (effectiveKey) saveColumnState();
                        if (onColumnMoved) onColumnMoved(params);
                    }}
                    onSortChanged={(params) => {
                        if (effectiveKey) saveColumnState();
                        if (onSortChanged) onSortChanged(params);
                    }}
                    onColumnVisible={(params) => {
                        if (effectiveKey) saveColumnState();
                        if (onColumnVisible) onColumnVisible(params);
                    }}
                    onColumnPinned={(params) => {
                        if (effectiveKey) saveColumnState();
                        if (onColumnPinned) onColumnPinned(params);
                    }}
                    defaultColDef={{
                        sortable: true,
                        resizable: true,
                        filter: false,
                        floatingFilter: false,
                        flex: 1
                    }}
                    {...props}
                />
            </div>

            {/* 하단 페이지네이션 바 */}
            <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: '12px', padding: '8px 4px 0', borderTop: '1px solid #f3f4f6' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <span style={{ fontSize: '12px', color: '#6b7280' }}>페이지 표시 개수:</span>
                    <select
                        value={pageSize}
                        onChange={handlePageSizeChange}
                        style={{
                            padding: '5px 8px',
                            borderRadius: '8px',
                            border: '1px solid #d1d5db',
                            fontSize: '12px',
                            backgroundColor: '#ffffff',
                            color: '#374151',
                            cursor: 'pointer',
                            outline: 'none'
                        }}
                    >
                        <option value={10}>10개씩 보기</option>
                        <option value={20}>20개씩 보기</option>
                        <option value={50}>50개씩 보기</option>
                        <option value={100}>100개씩 보기</option>
                    </select>
                </div>

                <div style={{ display: 'flex', alignItems: 'center', gap: '4px' }}>
                    <button
                        type="button"
                        disabled={currentPage === 0}
                        onClick={() => gridRef.current?.api?.paginationGoToFirstPage()}
                        style={pageBtnStyle(currentPage === 0)}
                        title="첫 페이지"
                    >
                        ⏮️
                    </button>
                    <button
                        type="button"
                        disabled={currentPage === 0}
                        onClick={() => gridRef.current?.api?.paginationGoToPreviousPage()}
                        style={pageBtnStyle(currentPage === 0)}
                        title="이전 페이지"
                    >
                        ◀️
                    </button>

                    <span style={{ padding: '0 14px', fontSize: '12px', fontWeight: 600, color: '#374151' }}>
                        {totalPages > 0 ? currentPage + 1 : 0} / {totalPages} 페이지
                    </span>

                    <button
                        type="button"
                        disabled={currentPage >= totalPages - 1}
                        onClick={() => gridRef.current?.api?.paginationGoToNextPage()}
                        style={pageBtnStyle(currentPage >= totalPages - 1)}
                        title="다음 페이지"
                    >
                        ▶️
                    </button>
                    <button
                        type="button"
                        disabled={currentPage >= totalPages - 1}
                        onClick={() => gridRef.current?.api?.paginationGoToLastPage()}
                        style={pageBtnStyle(currentPage >= totalPages - 1)}
                        title="마지막 페이지"
                    >
                        ⏭️
                    </button>
                </div>

                <div style={{ fontSize: '12px', color: '#6b7280', fontWeight: 500 }}>
                    (검색결과: 총 {rowData.length}건)
                </div>
            </div>
        </div>
    );
});

DataGrid.displayName = 'DataGrid';

export default DataGrid;
