/**
 * @fileoverview 성적서(COA) 요청 및 회신 이력 관리 페이지 컴포넌트
 * @description 제조사별 성적서 요청 요약 KPI, 기간/상태/제조사 필터 검색,
 * 미회신(PENDING) 건 일괄 선택 및 독촉 메일 발송 기능을 제공합니다.
 * MDI 환경에서 `tabStateStore('coaHistory')`를 통해 탭 전환 시 필터, 요약, 이력 목록, 페이지를 유지합니다.
 * 스타일은 Tailwind 미사용 정책에 따라 인라인 스타일을 사용합니다.
 * @api getCoaRequestHistory, sendCoaReminders
 * @related tabStateStore, CommonLoadingView, useDateRangePreset
 */

import React, { useState, useEffect, useCallback } from 'react';
import CommonLoadingView from './components/common/CommonLoadingView';
import { finishLoadingAfterPaint } from './hooks/useDataLoading';
import { getCoaRequestHistory, sendCoaReminders } from './api';
import { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';
import { getTabState, setTabState } from './utils/tabStateStore';

const PAGE_SIZE = 20;

/**
 * 성적서(COA) 요청 이력 관리 페이지 컴포넌트
 * @param {Object} props
 * @param {Object} props.currentUser - 현재 로그인한 사용자 정보 (제조사 계정 여부 판별)
 * @returns {JSX.Element} 성적서 요청 요약 카드, 필터, 이력 테이블 및 페이지네이션 UI
 */
const CoaRequestHistoryPage = ({ currentUser }) => {
    // MDI 탭 전환 복귀용 저장 상태 로드 및 로딩/독촉/요약/이력/선택 상태
    const savedHistoryState = React.useMemo(() => getTabState('coaHistory'), []);
    const [loading, setLoading] = useState(false);
    const [reminding, setReminding] = useState(false);
    const [summary, setSummary] = useState(() => savedHistoryState?.summary || {
        totalRequested: 0,
        fulfilledCount: 0,
        pendingCount: 0,
        remindedCount: 0,
        fulfillmentRate: 0,
        avgLeadTimeHours: 0
    });
    const [logs, setLogs] = useState(() => savedHistoryState?.rowData || []);
    const [selectedIds, setSelectedIds] = useState([]);
    const [errorMessage, setErrorMessage] = useState('');
    const [feedbackMessage, setFeedbackMessage] = useState('');

    const initialRange = React.useMemo(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS), []);

    // 검색 필터 (기본 3개월)
    const [manufacturerFilter, setManufacturerFilter] = useState(() => savedHistoryState?.filters?.manufacturer ?? '');
    const [statusFilter, setStatusFilter] = useState(() => savedHistoryState?.filters?.status ?? '');
    const [startDate, setStartDate] = useState(() => savedHistoryState?.filters?.startDate ?? initialRange.startDate);
    const [endDate, setEndDate] = useState(() => savedHistoryState?.filters?.endDate ?? initialRange.endDate);

    // 페이지네이션
    const [currentPage, setCurrentPage] = useState(() => savedHistoryState?.page ?? 1);

    const isManufacturer = currentUser?.role?.includes('MANUFACTURER');

    /**
     * 필터 조건으로 성적서 요청 이력 및 요약 통계를 조회하고 `tabStateStore('coaHistory')`에 저장합니다.
     * @param {Object|null} [overrideParams=null] - 필터 초기화 등 즉시 적용할 조회 파라미터
     */
    const fetchHistory = useCallback(async (overrideParams = null) => {
        // 1. 로딩 시작 및 이전 오류 메시지 초기화
        setLoading(true);
        setErrorMessage('');
        try {
            // 2. 조회 파라미터 조합 후 성적서 요청 이력 API 호출
            const params = overrideParams || {
                manufacturer: manufacturerFilter,
                status: statusFilter,
                startDate,
                endDate
            };
            const res = await getCoaRequestHistory(params);
            const data = res?.data || {};
            const nextSummary = data.summary || {
                totalRequested: 0,
                fulfilledCount: 0,
                pendingCount: 0,
                remindedCount: 0,
                fulfillmentRate: 0,
                avgLeadTimeHours: 0
            };
            const nextLogs = Array.isArray(data.logs) ? data.logs : [];
            // 3. 요약 KPI·목록 갱신 및 선택/페이지 초기화
            setSummary(nextSummary);
            setLogs(nextLogs);
            setSelectedIds([]);
            setCurrentPage(1);
            // 4. MDI 탭 복귀 시 데이터 증발 방지를 위해 tabStateStore에 스냅샷 저장
            setTabState('coaHistory', {
                filters: params,
                summary: nextSummary,
                rowData: nextLogs,
                page: 1,
                totalCount: nextLogs.length,
                hasSearched: true
            });
        } catch (err) {
            console.error('Failed to fetch COA request history:', err);
            const msg = err?.response?.data?.message || '성적서 요청 이력을 불러오지 못했습니다.';
            setErrorMessage(msg);
            setLogs([]);
        } finally {
            // 5. 2-프레임 페인트 완료 후 로딩 해제
            finishLoadingAfterPaint(setLoading);
        }
    }, [manufacturerFilter, statusFilter, startDate, endDate]);

    const hasFetchedInitialRef = React.useRef(false);
    useEffect(() => {
        if (hasFetchedInitialRef.current) return;
        hasFetchedInitialRef.current = true;
        if (!savedHistoryState?.hasSearched) {
            fetchHistory();
        }
    }, [fetchHistory, savedHistoryState]);

    /**
     * 검색 필터를 기본 기간(최근 3개월)으로 초기화하고 재조회합니다.
     */
    const handleResetFilters = () => {
        const nextRange = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
        setManufacturerFilter('');
        setStatusFilter('');
        setStartDate(nextRange.startDate);
        setEndDate(nextRange.endDate);
        fetchHistory({ manufacturer: '', status: '', startDate: nextRange.startDate, endDate: nextRange.endDate });
    };

    const pendingLogs = logs.filter((l) => l.status !== 'FULFILLED');
    const isAllPendingSelected = pendingLogs.length > 0 && selectedIds.length === pendingLogs.length;

    const handleToggleSelect = (id) => {
        setSelectedIds((prev) =>
            prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
        );
    };

    const handleSelectAllPending = () => {
        if (isAllPendingSelected) {
            setSelectedIds([]);
        } else {
            setSelectedIds(pendingLogs.map((l) => l.id));
        }
    };

    /**
     * 선택된 미회신 요청 건들에 대해 제조사 독촉 메일을 일괄 발송합니다.
     */
    const handleSendReminders = async () => {
        if (selectedIds.length === 0) return;
        setReminding(true);
        setFeedbackMessage('');
        setErrorMessage('');
        try {
            const res = await sendCoaReminders(selectedIds);
            const data = res?.data || {};
            setFeedbackMessage(
                `독촉 메일 발송 완료: 성공 ${data.successCount || 0}건, 실패 ${data.failureCount || 0}건`
            );
            await fetchHistory();
        } catch (err) {
            console.error('Failed to send COA reminders:', err);
            setErrorMessage(err?.response?.data?.message || '독촉 메일 발송 중 오류가 발생했습니다.');
        } finally {
            setReminding(false);
        }
    };

    const formatLeadTime = (log) => {
        if (log.status === 'FULFILLED') {
            if (log.leadTimeHours === null || log.leadTimeHours === undefined) return '완료';
            if (log.leadTimeHours < 1) return `${Math.round(log.leadTimeHours * 60)}분`;
            if (log.leadTimeHours < 24) return `${log.leadTimeHours.toFixed(1)}시간`;
            return `${(log.leadTimeHours / 24).toFixed(1)}일`;
        }
        if (!log.requestedAt) return '-';
        const reqTime = new Date(log.requestedAt).getTime();
        if (Number.isNaN(reqTime)) return '-';
        const diffHours = Math.max(0, (Date.now() - reqTime) / (1000 * 60 * 60));
        if (diffHours < 24) return `경과 ${diffHours.toFixed(0)}시간`;
        return `경과 ${(diffHours / 24).toFixed(1)}일`;
    };

    const totalPages = Math.max(1, Math.ceil(logs.length / PAGE_SIZE));
    const pagedLogs = logs.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);

    return (
        <div style={{ padding: '10px 14px', width: '100%', boxSizing: 'border-box', display: 'flex', flexDirection: 'column', gap: '10px' }}>
            {/* 상단 화이트 슬림 헤더 카드 */}
            <div style={{
                background: '#ffffff',
                borderRadius: '10px',
                border: '1px solid #e2e8f0',
                padding: '10px 16px',
                color: '#0f172a',
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '12px',
                boxShadow: '0 1px 2px rgba(15, 23, 42, 0.04)'
            }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                    <div style={{
                        width: '34px',
                        height: '34px',
                        borderRadius: '8px',
                        background: '#eef2ff',
                        border: '1px solid #c7d2fe',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        fontSize: '18px',
                        flexShrink: 0
                    }}>
                        📜
                    </div>
                    <div>
                        <h2 style={{ margin: 0, fontSize: '17px', fontWeight: 800, color: '#0f172a', letterSpacing: '-0.02em' }}>
                            성적서 요청 이력
                        </h2>
                        <p style={{ margin: '2px 0 0 0', fontSize: '12px', color: '#64748b' }}>
                            제조사 성적서(COA) 요청 발송 내역, 회신 리드타임 추적 및 미회신 건 독촉 메일 발송
                        </p>
                    </div>
                </div>

                {!isManufacturer && (
                    <button
                        type="button"
                        onClick={handleSendReminders}
                        disabled={reminding || selectedIds.length === 0}
                        style={{
                            padding: '8px 14px',
                            borderRadius: '8px',
                            border: selectedIds.length > 0 && !reminding ? 'none' : '1px solid #e2e8f0',
                            fontSize: '12.5px',
                            fontWeight: 700,
                            cursor: selectedIds.length > 0 && !reminding ? 'pointer' : 'not-allowed',
                            background: selectedIds.length > 0 && !reminding
                                ? 'linear-gradient(135deg, #dc2626 0%, #d97706 100%)'
                                : '#f1f5f9',
                            color: selectedIds.length > 0 && !reminding ? '#ffffff' : '#94a3b8',
                            display: 'flex',
                            alignItems: 'center',
                            gap: '6px',
                            whiteSpace: 'nowrap',
                            boxShadow: selectedIds.length > 0 ? '0 2px 6px rgba(220, 38, 38, 0.25)' : 'none'
                        }}
                    >
                        <span>📩</span>
                        <span>{reminding ? '발송 중...' : `선택 건 독촉 메일 발송 (${selectedIds.length}건)`}</span>
                    </button>
                )}
            </div>

            {/* KPI 요약 카드 4개 (데스크톱 1줄 4열, 모바일 2x2) */}
            <div className="coa-kpi-grid">
                <div style={{ background: '#ffffff', padding: '16px 18px', borderRadius: '12px', border: '1px solid #e2e8f0', display: 'flex', alignItems: 'center', justifyContent: 'space-between', boxShadow: '0 1px 3px rgba(0,0,0,0.04)' }}>
                    <div>
                        <div style={{ fontSize: '11.5px', fontWeight: 700, color: '#64748b' }}>총 요청 건수</div>
                        <div style={{ fontSize: '24px', fontWeight: 900, color: '#0f172a', marginTop: '4px' }}>
                            {summary.totalRequested || 0}
                            <span style={{ fontSize: '12px', fontWeight: 500, color: '#64748b', marginLeft: '4px' }}>건</span>
                        </div>
                    </div>
                    <span style={{ fontSize: '26px' }}>📨</span>
                </div>

                <div style={{ background: '#ffffff', padding: '16px 18px', borderRadius: '12px', border: '1px solid #a7f3d0', display: 'flex', alignItems: 'center', justifyContent: 'space-between', boxShadow: '0 1px 3px rgba(0,0,0,0.04)' }}>
                    <div>
                        <div style={{ fontSize: '11.5px', fontWeight: 700, color: '#059669' }}>회신 완료율</div>
                        <div style={{ fontSize: '24px', fontWeight: 900, color: '#059669', marginTop: '4px' }}>
                            {summary.fulfillmentRate || 0}%
                            <span style={{ fontSize: '12px', fontWeight: 600, color: '#10b981', marginLeft: '6px' }}>
                                ({summary.fulfilledCount || 0}건)
                            </span>
                        </div>
                    </div>
                    <span style={{ fontSize: '26px' }}>✅</span>
                </div>

                <div style={{ background: '#ffffff', padding: '16px 18px', borderRadius: '12px', border: '1px solid #fde68a', display: 'flex', alignItems: 'center', justifyContent: 'space-between', boxShadow: '0 1px 3px rgba(0,0,0,0.04)' }}>
                    <div>
                        <div style={{ fontSize: '11.5px', fontWeight: 700, color: '#b45309' }}>미회신(대기) 건수</div>
                        <div style={{ fontSize: '24px', fontWeight: 900, color: '#b45309', marginTop: '4px' }}>
                            {summary.pendingCount || 0}
                            <span style={{ fontSize: '12px', fontWeight: 500, color: '#d97706', marginLeft: '4px' }}>건</span>
                        </div>
                    </div>
                    <span style={{ fontSize: '26px' }}>⏳</span>
                </div>

                <div style={{ background: '#ffffff', padding: '16px 18px', borderRadius: '12px', border: '1px solid #c7d2fe', display: 'flex', alignItems: 'center', justifyContent: 'space-between', boxShadow: '0 1px 3px rgba(0,0,0,0.04)' }}>
                    <div>
                        <div style={{ fontSize: '11.5px', fontWeight: 700, color: '#4f46e5' }}>평균 리드타임</div>
                        <div style={{ fontSize: '24px', fontWeight: 900, color: '#4338ca', marginTop: '4px' }}>
                            {summary.avgLeadTimeHours
                                ? summary.avgLeadTimeHours < 24
                                    ? `${summary.avgLeadTimeHours}시간`
                                    : `${(summary.avgLeadTimeHours / 24).toFixed(1)}일`
                                : '-'}
                        </div>
                    </div>
                    <span style={{ fontSize: '26px' }}>⏱️</span>
                </div>
            </div>

            {/* 알림 배너 */}
            {errorMessage && (
                <div style={{
                    padding: '12px 16px',
                    borderRadius: '10px',
                    background: '#fef2f2',
                    border: '1px solid #fecaca',
                    color: '#b91c1c',
                    fontSize: '13px',
                    fontWeight: 600
                }}>
                    ⚠️ {errorMessage}
                </div>
            )}
            {feedbackMessage && (
                <div style={{
                    padding: '12px 16px',
                    borderRadius: '10px',
                    background: '#ecfdf5',
                    border: '1px solid #a7f3d0',
                    color: '#047857',
                    fontSize: '13px',
                    fontWeight: 600
                }}>
                    ✅ {feedbackMessage}
                </div>
            )}

            {/* 통합 검색 필터 바 */}
            <div style={{
                background: '#ffffff',
                borderRadius: '10px',
                border: '1px solid #e2e8f0',
                padding: '8px 14px',
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '10px',
                boxShadow: '0 1px 2px rgba(0,0,0,0.03)'
            }}>
                <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '10px' }}>
                    {!isManufacturer && (
                        <input
                            type="text"
                            placeholder="제조사명 검색"
                            value={manufacturerFilter}
                            onChange={(e) => setManufacturerFilter(e.target.value)}
                            onKeyDown={(e) => e.key === 'Enter' && fetchHistory()}
                            style={{
                                padding: '7px 12px',
                                fontSize: '13px',
                                border: '1px solid #cbd5e1',
                                borderRadius: '8px',
                                width: '170px',
                                outline: 'none'
                            }}
                        />
                    )}
                    <select
                        value={statusFilter}
                        onChange={(e) => setStatusFilter(e.target.value)}
                        style={{
                            padding: '7px 12px',
                            fontSize: '13px',
                            border: '1px solid #cbd5e1',
                            borderRadius: '8px',
                            background: '#ffffff',
                            outline: 'none'
                        }}
                    >
                        <option value="">상태 전체</option>
                        <option value="REQUESTED">요청됨 (미회신)</option>
                        <option value="REMINDED">독촉됨 (재요청)</option>
                        <option value="FULFILLED">회신완료</option>
                    </select>
                    <input
                        type="date"
                        value={startDate}
                        onChange={(e) => setStartDate(e.target.value)}
                        style={{ padding: '6px 10px', fontSize: '13px', border: '1px solid #cbd5e1', borderRadius: '8px' }}
                    />
                    <span style={{ color: '#94a3b8', fontSize: '13px' }}>~</span>
                    <input
                        type="date"
                        value={endDate}
                        onChange={(e) => setEndDate(e.target.value)}
                        style={{ padding: '6px 10px', fontSize: '13px', border: '1px solid #cbd5e1', borderRadius: '8px' }}
                    />
                    <button
                        type="button"
                        onClick={() => fetchHistory()}
                        disabled={loading}
                        style={{
                            padding: '7px 14px',
                            fontSize: '13px',
                            fontWeight: 700,
                            borderRadius: '8px',
                            border: 'none',
                            background: '#1e293b',
                            color: '#ffffff',
                            cursor: loading ? 'wait' : 'pointer'
                        }}
                    >
                        🔍 조회
                    </button>
                    <button
                        type="button"
                        onClick={handleResetFilters}
                        disabled={loading}
                        style={{
                            padding: '7px 12px',
                            fontSize: '13px',
                            fontWeight: 600,
                            borderRadius: '8px',
                            border: '1px solid #cbd5e1',
                            background: '#f8fafc',
                            color: '#475569',
                            cursor: 'pointer'
                        }}
                    >
                        초기화
                    </button>
                </div>

                <div style={{ fontSize: '12.5px', color: '#64748b', fontWeight: 600 }}>
                    조회 결과: <strong style={{ color: '#0f172a' }}>{logs.length}</strong>건
                </div>
            </div>

            {/* 이력 테이블 카드 */}
            <div style={{
                background: '#ffffff',
                borderRadius: '12px',
                border: '1px solid #e2e8f0',
                overflow: 'hidden',
                boxShadow: '0 1px 4px rgba(0,0,0,0.04)'
            }}>
                <div style={{ overflowX: 'auto', flex: 1, minHeight: '500px', overflowY: 'auto' }}>
                    {loading ? (
                        <CommonLoadingView variant="inline" message="성적서 요청 이력을 불러오는 중입니다..." minHeight="320px" />
                    ) : (
                        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12.5px', textAlign: 'left' }}>
                            <thead style={{ background: '#f8fafc', position: 'sticky', top: 0, zIndex: 1, borderBottom: '2px solid #e2e8f0' }}>
                                <tr>
                                    {!isManufacturer && (
                                        <th style={{ padding: '11px 12px', textAlign: 'center', width: '40px' }}>
                                            <input
                                                type="checkbox"
                                                checked={isAllPendingSelected}
                                                onChange={handleSelectAllPending}
                                                title="미회신 건 전체 선택"
                                            />
                                        </th>
                                    )}
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, whiteSpace: 'nowrap' }}>요청일시</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, whiteSpace: 'nowrap' }}>입고번호</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, whiteSpace: 'nowrap' }}>품목코드</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700 }}>제품명</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, whiteSpace: 'nowrap' }}>LOT 번호</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, whiteSpace: 'nowrap' }}>제조사</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, whiteSpace: 'nowrap' }}>수신 이메일</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, textAlign: 'center', whiteSpace: 'nowrap' }}>독촉</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, textAlign: 'center', whiteSpace: 'nowrap' }}>소요시간 / 경과</th>
                                    <th style={{ padding: '11px 12px', color: '#475569', fontWeight: 700, textAlign: 'center', whiteSpace: 'nowrap' }}>상태</th>
                                </tr>
                            </thead>
                            <tbody>
                                {pagedLogs.length === 0 ? (
                                    <tr>
                                        <td colSpan={isManufacturer ? 10 : 11} style={{ padding: '72px 20px', textAlign: 'center', color: '#94a3b8', fontSize: '13.5px' }}>
                                            📭 조회된 성적서 요청 이력이 없습니다.
                                        </td>
                                    </tr>
                                ) : pagedLogs.map((logItem) => {
                                    const isPending = logItem.status !== 'FULFILLED';
                                    const isSelected = selectedIds.includes(logItem.id);
                                    return (
                                        <tr
                                            key={logItem.id}
                                            style={{
                                                borderBottom: '1px solid #f1f5f9',
                                                background: isSelected ? '#eef2ff' : '#ffffff'
                                            }}
                                        >
                                            {!isManufacturer && (
                                                <td style={{ padding: '10px 12px', textAlign: 'center' }}>
                                                    {isPending ? (
                                                        <input
                                                            type="checkbox"
                                                            checked={isSelected}
                                                            onChange={() => handleToggleSelect(logItem.id)}
                                                        />
                                                    ) : (
                                                        <span style={{ color: '#cbd5e1' }}>-</span>
                                                    )}
                                                </td>
                                            )}
                                            <td style={{ padding: '10px 12px', color: '#475569', whiteSpace: 'nowrap' }}>
                                                {logItem.requestedAt ? logItem.requestedAt.replace('T', ' ').substring(0, 16) : '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', fontFamily: 'monospace', color: '#334155', whiteSpace: 'nowrap' }}>
                                                {logItem.grnNumber || '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', fontFamily: 'monospace', fontWeight: 700, color: '#0f172a', whiteSpace: 'nowrap' }}>
                                                {logItem.itemCode || '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', color: '#1e293b', maxWidth: '240px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={logItem.productName}>
                                                {logItem.productName || '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', fontFamily: 'monospace', color: '#334155', whiteSpace: 'nowrap' }}>
                                                {logItem.lotNumber || '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', fontWeight: 600, color: '#334155', whiteSpace: 'nowrap' }}>
                                                {logItem.manufacturer || '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', fontFamily: 'monospace', fontSize: '11.5px', color: '#64748b', maxWidth: '180px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={logItem.recipientEmail}>
                                                {logItem.recipientEmail || '-'}
                                            </td>
                                            <td style={{ padding: '10px 12px', textAlign: 'center', whiteSpace: 'nowrap' }}>
                                                {logItem.reminderCount > 0 ? (
                                                    <span style={{ padding: '2px 8px', borderRadius: '9999px', fontSize: '11px', fontWeight: 700, background: '#fef3c7', color: '#b45309', border: '1px solid #fde68a' }}>
                                                        {logItem.reminderCount}회
                                                    </span>
                                                ) : (
                                                    <span style={{ color: '#94a3b8' }}>0</span>
                                                )}
                                            </td>
                                            <td style={{ padding: '10px 12px', textAlign: 'center', fontWeight: 600, color: logItem.status === 'FULFILLED' ? '#047857' : '#b45309', whiteSpace: 'nowrap' }}>
                                                {formatLeadTime(logItem)}
                                            </td>
                                            <td style={{ padding: '10px 12px', textAlign: 'center', whiteSpace: 'nowrap' }}>
                                                {logItem.status === 'FULFILLED' ? (
                                                    <span style={{ padding: '3px 9px', borderRadius: '9999px', fontSize: '11px', fontWeight: 700, background: '#ecfdf5', color: '#047857', border: '1px solid #a7f3d0' }}>
                                                        회신완료
                                                    </span>
                                                ) : logItem.status === 'REMINDED' ? (
                                                    <span style={{ padding: '3px 9px', borderRadius: '9999px', fontSize: '11px', fontWeight: 700, background: '#fff1f2', color: '#be123c', border: '1px solid #fecdd3' }}>
                                                        독촉됨
                                                    </span>
                                                ) : (
                                                    <span style={{ padding: '3px 9px', borderRadius: '9999px', fontSize: '11px', fontWeight: 700, background: '#fffbeb', color: '#b45309', border: '1px solid #fde68a' }}>
                                                        요청됨
                                                    </span>
                                                )}
                                            </td>
                                        </tr>
                                    );
                                })}
                            </tbody>
                        </table>
                    )}
                </div>

                {/* 페이지네이션 푸터 */}
                {logs.length > 0 && (
                    <div style={{
                        padding: '12px 18px',
                        background: '#f8fafc',
                        borderTop: '1px solid #e2e8f0',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        fontSize: '12.5px',
                        color: '#64748b'
                    }}>
                        <span>
                            총 {logs.length}건 중 {(currentPage - 1) * PAGE_SIZE + 1}~{Math.min(currentPage * PAGE_SIZE, logs.length)}건 표시
                        </span>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <button
                                type="button"
                                disabled={currentPage <= 1}
                                onClick={() => setCurrentPage((p) => Math.max(1, p - 1))}
                                style={{
                                    padding: '5px 10px',
                                    borderRadius: '6px',
                                    border: '1px solid #cbd5e1',
                                    background: currentPage <= 1 ? '#f1f5f9' : '#ffffff',
                                    color: currentPage <= 1 ? '#94a3b8' : '#334155',
                                    cursor: currentPage <= 1 ? 'not-allowed' : 'pointer',
                                    fontWeight: 600
                                }}
                            >
                                이전
                            </button>
                            <span style={{ fontWeight: 700, color: '#0f172a' }}>
                                {currentPage} / {totalPages}
                            </span>
                            <button
                                type="button"
                                disabled={currentPage >= totalPages}
                                onClick={() => setCurrentPage((p) => Math.min(totalPages, p + 1))}
                                style={{
                                    padding: '5px 10px',
                                    borderRadius: '6px',
                                    border: '1px solid #cbd5e1',
                                    background: currentPage >= totalPages ? '#f1f5f9' : '#ffffff',
                                    color: currentPage >= totalPages ? '#94a3b8' : '#334155',
                                    cursor: currentPage >= totalPages ? 'not-allowed' : 'pointer',
                                    fontWeight: 600
                                }}
                            >
                                다음
                            </button>
                        </div>
                    </div>
                )}
            </div>
        </div>
    );
};

export default CoaRequestHistoryPage;
