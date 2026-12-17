/**
 * @fileoverview [기능 정의] 사용자 로그인·로그아웃 및 메뉴 접근 이력을 기간별로 조회하는 시스템 보안 감사 페이지입니다.
 * @description
 * - 주요 역할: 사용자 접속 이력(LOGIN, LOGOUT, PAGE_MOVE)을 AG Grid로 조회하고, 접속 기간·액션 유형·통합 키워드 필터링을 제공합니다.
 * - 날짜 범위 정책: `useDateRangePreset` 훅을 통해 기본 3개월(`DEFAULT_RANGE_MONTHS`) 기간 프리셋을 적용합니다.
 * - 권한: 관리자(`ROLE_ADMIN`) 보안 감사 모니터링 용도로 사용됩니다.
 * - 스타일링: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용).
 * @api `api.getAccessLogs` (`GET /api/logs/access`)
 * @related `useDateRangePreset`, `AgGridReact`, `LogManagementPage.jsx`
 */
import React, { useState, useEffect, useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import * as api from './api';
import { toast } from 'react-toastify';
import useDateRangePreset, { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';
import SearchActionButtons from './components/common/SearchActionButtons';

const AccessLogPage = () => {
    // 그리드 데이터, 통합 빠른 검색어 및 기본 3개월 접속 기간 상태
    const [rowData, setRowData] = useState([]);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [dateRange, setDateRange] = useState(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS));
    const { renderPresetButtons } = useDateRangePreset(
        (start) => setDateRange(prev => ({ ...prev, startDate: start })),
        (end) => setDateRange(prev => ({ ...prev, endDate: end }))
    );

    /**
     * 선택된 기간 범위(`overrideRange` 또는 `dateRange`) 기준으로 사용자 접근 로그를 서버에서 조회합니다.
     * @param {{startDate?: string, endDate?: string}|null} [overrideRange=null] - 초기화 시 즉시 적용할 날짜 범위
     */
    const fetchLogs = async (overrideRange = null) => {
        // 1. 오버라이드 범위 우선 적용
        const range = overrideRange || dateRange;
        try {
            // 2. 접근 로그 API 호출 및 그리드 상태 반영
            const data = await api.getAccessLogs({
                startDate: range?.startDate,
                endDate: range?.endDate
            });
            setRowData(data);
        } catch (error) {
            // 3. 조회 실패 시 사용자 알림
            toast.error("접근 로그를 불러오는데 실패했습니다.");
        }
    };

    // 접속 기간(startDate/endDate) 변경 시 접근 로그 자동 재조회
    useEffect(() => {
        fetchLogs();
    }, [dateRange.startDate, dateRange.endDate]);

    const columnDefs = useMemo(() => [
        { field: "id", headerName: "ID", width: 80, sort: 'desc' },
        {
            field: "createdAt", headerName: "일시", width: 180,
            valueFormatter: (params) => params.value ? new Date(params.value).toLocaleString() : ''
        },
        { field: "username", headerName: "ID", width: 120, filter: true },
        { field: "name", headerName: "사용자명", width: 120, filter: true },
        {
            field: "action",
            headerName: "액션",
            width: 120,
            filter: true,
            cellRenderer: (params) => {
                const colors = {
                    'LOGIN': '#27ae60',
                    'LOGOUT': '#e67e22',
                    'PAGE_MOVE': '#3498db'
                };
                return (
                    <span style={{
                        color: colors[params.value] || '#7f8c8d',
                        fontWeight: 'bold',
                        backgroundColor: (colors[params.value] || '#7f8c8d') + '15',
                        padding: '4px 8px',
                        borderRadius: '4px'
                    }}>
                        {params.value}
                    </span>
                );
            }
        },
        { field: "pageName", headerName: "화면명", width: 180, filter: true },
        { field: "pageUrl", headerName: "페이지 Key", width: 150 },
        { field: "ipAddress", headerName: "IP 주소", width: 140 },
        { field: "userAgent", headerName: "브라우저 정보", flex: 1, tooltipField: 'userAgent' }
    ], []);

    return (
        <div style={{ padding: '20px', height: '100%', width: '100%', minWidth: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>
            
            {/* 3단계 표준 헤더 레이아웃 */}
            <div className="page-header-standard" style={{ 
                marginBottom: '20px', 
                flexDirection: 'column', 
                alignItems: 'flex-start', 
                gap: '12px',
                padding: '24px',
                backgroundColor: '#fff',
                borderRadius: '16px',
                boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.1), 0 2px 4px -1px rgba(0, 0, 0, 0.06)',
                border: '1px solid #f1f5f9'
            }}>
                {/* 1단계: 생성 및 연동 (최상단) */}
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            🕒 사용자 접근 로그
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button 
                            onClick={() => fetchLogs()} 
                            className="secondary" 
                            style={{ padding: '8px 16px', fontSize: '13px', fontWeight: 'bold' }}
                        >
                            🔄 로그 새로고침
                        </button>
                    </div>
                </div>

                {/* 2단계: 핵심 제어 (중단) */}
                <div style={{ 
                    display: 'flex', 
                    justifyContent: 'space-between', 
                    width: '100%', 
                    alignItems: 'center', 
                    gap: '12px',
                    flexWrap: 'wrap',
                    padding: '12px 0', 
                    borderTop: '1px solid #f1f5f9',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div className="qms-action-bar" style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button 
                            className="outline" 
                            onClick={() => alert("접근 로그 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '13.5px', padding: '8px 16px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                    </div>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        사용자의 로그인, 로그아웃 및 페이지 이동 이력을 모니터링합니다.
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', margin: 0 }}>🗓️ 접속 기간</label>
                            {renderPresetButtons()}
                        </div>
                        <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
                            <input
                                type="date"
                                value={dateRange.startDate}
                                onChange={(e) => setDateRange(prev => ({ ...prev, startDate: e.target.value }))}
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                            <span style={{ color: '#94a3b8' }}>~</span>
                            <input
                                type="date"
                                value={dateRange.endDate}
                                onChange={(e) => setDateRange(prev => ({ ...prev, endDate: e.target.value }))}
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                        </div>
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📋 로그 액션 유형</label>
                        <select
                            value={quickFilterText}
                            onChange={(e) => setQuickFilterText(e.target.value)}
                            style={{ width: '100%', padding: '10px 12px', border: '1px solid #d1d5db', borderRadius: '8px', fontSize: '14px', backgroundColor: '#fff' }}
                        >
                            <option value="">전체 로그 보기</option>
                            <option value="PAGE_VIEW">👁️ 페이지 열람 (PAGE_VIEW)</option>
                            <option value="LOGIN">🔑 로그인 (LOGIN)</option>
                            <option value="LOGOUT">🚪 로그아웃 (LOGOUT)</option>
                        </select>
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔍 직접 통합 키워드 검색</label>
                        <div style={{ position: 'relative' }}>
                            <input
                                type="text"
                                placeholder="ID, 사용자명, 화면명 등 입력..."
                                value={quickFilterText}
                                onChange={(e) => setQuickFilterText(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && fetchLogs()}
                                style={{ width: '100%', padding: '8px 36px 8px 12px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', height: '38px' }}
                            />
                            <span style={{ position: 'absolute', right: '10px', top: '50%', transform: 'translateY(-50%)', color: '#94a3b8', fontSize: '14px' }}>🔍</span>
                        </div>
                    </div>
                </div>
                <SearchActionButtons
                    onSearch={() => fetchLogs()}
                    onReset={() => {
                        const nextRange = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
                        setQuickFilterText('');
                        setDateRange(nextRange);
                        fetchLogs(nextRange);
                    }}
                />
            </div>

            {/* 데이터 카드 */}
            <div className="card" style={{ padding: '24px', borderRadius: '16px', flex: 1, minHeight: 0, minWidth: 0, width: '100%', overflow: 'hidden', display: 'flex', flexDirection: 'column', background: 'white', border: '1px solid #e2e8f0' }}>
                <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', minWidth: 0, minHeight: 0, overflow: 'hidden' }}>
                    <AgGridReact
                        theme="legacy"
                        rowHeight={54}
                        rowData={rowData}
                        columnDefs={columnDefs}
                        pagination={true}
                        paginationPageSize={100}
                        quickFilterText={quickFilterText}
                        enableBrowserTooltips={true}
                        onRowDoubleClicked={(e) => {
                            if (e?.data) {
                                toast.info(`[${e.data.action}] ${e.data.name} (${e.data.username}) - ${e.data.pageName || e.data.pageUrl} (${e.data.ipAddress})`);
                            }
                        }}
                    />
                </div>
            </div>
        </div>
    );
};

export default AccessLogPage;
