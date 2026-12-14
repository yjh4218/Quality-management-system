/**
 * @fileoverview 시험성적서(COA) 요청 이력 조회 및 미회신 리마인드 일괄 발송 모달
 * @description
 * - Props 계약: `isOpen`(boolean, 모달 열림 여부), `onClose`(Function, 닫기 콜백)
 * - Portal / z-index 규칙: `ModalPortal`을 통해 `document.body` 직하위에 포탈 렌더링하며, 백드롭 오버레이는 `zIndex: 1300`을 사용합니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 순수 인라인 style 전용)
 * - 주요 기능: 제조사·상태·기간 필터 기반 COA 요청 이력 및 KPI 요약(총 요청/회신완료/미회신/평균 리드타임)을 표시하고, 미회신 건 선택 시 리마인드 이메일을 일괄 발송합니다.
 * @api GET /api/quality/inbound/coa-history (`getCoaRequestHistory`), POST /api/quality/inbound/coa-reminders (`sendCoaReminders`)
 * @related ../api.jsx, ./CoaRequestPreviewModal.jsx, ./common/ModalPortal.jsx
 */
import React, { useState, useEffect } from 'react';
import { toast } from 'react-toastify';
import { getCoaRequestHistory, sendCoaReminders } from '../api';
import CommonLoadingView from './common/CommonLoadingView';
import ModalPortal from './common/ModalPortal';
import { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from '../hooks/useDateRangePreset';

/**
 * COA 요청 이력 목록과 요약 KPI를 조회하고 미회신 리마인드 발송을 지원하는 모달 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {boolean} props.isOpen 모달 열림 여부
 * @param {Function} props.onClose 모달 닫기 콜백
 * @returns {JSX.Element|null} COA 요청 이력 모달 또는 `null`
 */
export default function CoaRequestHistoryModal({ isOpen, onClose }) {
    // 목록 조회 로딩 상태 및 리마인드 메일 발송 진행 상태
    const [loading, setLoading] = useState(false);
    const [reminding, setReminding] = useState(false);
    // 상단 KPI 요약 카드 데이터 (총 요청, 회신 완료, 미회신, 리마인드, 회신율, 평균 리드타임)
    const [summary, setSummary] = useState({
        totalRequested: 0,
        fulfilledCount: 0,
        pendingCount: 0,
        remindedCount: 0,
        fulfillmentRate: 0,
        avgLeadTimeHours: 0
    });
    // 요청 이력 목록 및 리마인드 일괄 발송용 선택 ID 배열
    const [logs, setLogs] = useState([]);
    const [selectedIds, setSelectedIds] = useState([]);

    // 기본 조회 기간 프리셋(최근 N개월) 및 필터 상태 (제조사명, 진행 상태, 시작일, 종료일)
    const initialRange = React.useMemo(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS), []);
    const [manufacturerFilter, setManufacturerFilter] = useState('');
    const [statusFilter, setStatusFilter] = useState('');
    const [startDate, setStartDate] = useState(initialRange.startDate);
    const [endDate, setEndDate] = useState(initialRange.endDate);

    // 모달이 열릴 때마다 최신 이력을 재조회하고 기존 체크박스 선택 상태를 초기화합니다.
    useEffect(() => {
        if (isOpen) {
            fetchHistory();
            setSelectedIds([]);
        }
    }, [isOpen]);

    /**
     * 현재 필터 조건(제조사, 상태, 기간)으로 COA 요청 이력 및 요약 KPI를 서버에서 조회합니다.
     * @returns {Promise<void>}
     */
    const fetchHistory = async () => {
        // 1. 로딩 상태 활성화
        setLoading(true);
        try {
            // 2. 필터 파라미터를 담아 COA 요청 이력 API 호출
            const res = await getCoaRequestHistory({
                manufacturer: manufacturerFilter,
                status: statusFilter,
                startDate,
                endDate
            });
            // 3. 응답 데이터에서 요약 KPI 및 이력 목록 상태 반영
            if (res.data) {
                setSummary(res.data.summary || {});
                setLogs(res.data.logs || []);
            }
        } catch (err) {
            // 4. 조회 실패 시 사용자 알림 토스트 출력
            toast.error('성적서 요청 이력을 불러오는 중 오류가 발생했습니다.');
            console.error(err);
        } finally {
            // 5. 로딩 상태 해제
            setLoading(false);
        }
    };

    /**
     * 미회신(`FULFILLED`가 아닌) 이력 건을 일괄 선택하거나 전체 해제합니다.
     * @param {React.ChangeEvent<HTMLInputElement>} e 전체 선택 체크박스 변경 이벤트
     */
    const handleSelectAllPending = (e) => {
        if (e.target.checked) {
            setSelectedIds(logs.filter(l => l.status !== 'FULFILLED').map(l => l.id));
        } else {
            setSelectedIds([]);
        }
    };

    /**
     * 개별 이력 행의 체크박스 선택 상태를 토글합니다.
     * @param {number|string} id 이력 레코드 ID
     */
    const handleToggleSelect = (id) => {
        setSelectedIds(prev => (prev.includes(id) ? prev.filter(item => item !== id) : [...prev, id]));
    };

    /**
     * 선택된 미회신 건에 대해 제조사 담당자 리마인드 이메일을 일괄 발송합니다.
     * @returns {Promise<void>}
     */
    const handleSendReminders = async () => {
        // 1. 선택된 대상 존재 여부 검증
        if (selectedIds.length === 0) {
            toast.warning('리마인드를 발송할 대상을 먼저 선택해주세요.');
            return;
        }
        // 2. 일괄 메일 발송 전 사용자 확인 다이얼로그 표시
        if (!window.confirm(`선택한 ${selectedIds.length}건에 대해 제조사 담당자에게 시험성적서 제출 리마인드 이메일을 발송하시겠습니까?`)) {
            return;
        }

        // 3. 발송 진행 상태 및 로딩 토스트 시작
        setReminding(true);
        const toastId = toast.loading('🔔 리마인드 이메일을 발송 중입니다...');
        try {
            // 4. 선택 ID 목록으로 리마인드 일괄 발송 API 요청
            const res = await sendCoaReminders(selectedIds);
            const { successCount, failureCount } = res.data;
            // 5. 성공/실패 건수를 반영해 토스트 업데이트 후 선택 초기화 및 이력 재조회
            toast.update(toastId, {
                render: `성공적으로 ${successCount}건의 리마인드 메일을 발송했습니다.${failureCount > 0 ? ` (실패 ${failureCount}건)` : ''}`,
                type: 'success',
                isLoading: false,
                autoClose: 3500
            });
            setSelectedIds([]);
            fetchHistory();
        } catch (err) {
            // 6. 오류 발생 시 로딩 토스트를 에러 메시지로 전환
            toast.update(toastId, {
                render: '리마인드 메일 발송 중 오류가 발생했습니다.',
                type: 'error',
                isLoading: false,
                autoClose: 3500
            });
            console.error(err);
        } finally {
            // 7. 발송 진행 상태 해제
            setReminding(false);
        }
    };

    /**
     * 이력 건의 회신 상태에 따라 소요시간 또는 미회신 경과시간 배지 문구를 포맷팅합니다.
     * @param {Object} log COA 요청 이력 단건 객체
     * @returns {string} 포맷팅된 리드타임/경과시간 문자열
     */
    const formatLeadTime = (log) => {
        if (log.status === 'FULFILLED') {
            if (log.leadTimeHours == null) return '회신완료';
            if (log.leadTimeHours < 24) return `⚡ ${log.leadTimeHours}시간`;
            return `⏱️ ${(log.leadTimeHours / 24).toFixed(1)}일 (${log.leadTimeHours}h)`;
        }
        if (!log.requestedAt) return '미회신';
        const elapsedHours = Math.max(0, Math.round((new Date() - new Date(log.requestedAt)) / (1000 * 60 * 60)));
        if (elapsedHours < 24) return `⏳ ${elapsedHours}시간째 미회신`;
        return `🚨 ${Math.floor(elapsedHours / 24)}일째 미회신`;
    };

    if (!isOpen) return null;

    const pendingLogsCount = logs.filter(l => l.status !== 'FULFILLED').length;
    const isAllPendingSelected = pendingLogsCount > 0 && selectedIds.length === pendingLogsCount;

    const inputStyle = {
        padding: '6px 10px',
        fontSize: '12px',
        border: '1px solid #cbd5e1',
        borderRadius: '7px',
        backgroundColor: '#ffffff',
        color: '#0f172a',
        outline: 'none'
    };

    const thStyle = {
        padding: '10px',
        fontSize: '12px',
        fontWeight: 700,
        color: '#475569',
        backgroundColor: '#f8fafc',
        borderBottom: '1px solid #e2e8f0',
        whiteSpace: 'nowrap'
    };

    const tdStyle = {
        padding: '9px 10px',
        fontSize: '12px',
        borderBottom: '1px solid #f1f5f9'
    };

    return (
        <ModalPortal>
        <div
            style={{
                position: 'fixed',
                inset: 0,
                zIndex: 1300,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                backgroundColor: 'rgba(15, 23, 42, 0.55)',
                backdropFilter: 'blur(2px)',
                padding: '16px'
            }}
        >
            <div
                style={{
                    backgroundColor: '#ffffff',
                    borderRadius: '14px',
                    boxShadow: '0 25px 50px -12px rgba(15, 23, 42, 0.25)',
                    width: 'min(1152px, calc(100vw - 32px))',
                    maxWidth: 'min(1320px, calc(100vw - 32px))',
                    maxHeight: 'calc(100vh - 32px)',
                    display: 'flex',
                    flexDirection: 'column',
                    overflow: 'hidden',
                    border: '1px solid #e2e8f0'
                }}
            >
                {/* 헤더 */}
                <div
                    style={{
                        padding: '14px 20px',
                        backgroundColor: '#ffffff',
                        borderBottom: '1px solid #e2e8f0',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '12px',
                        flexShrink: 0
                    }}
                >
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <span
                            style={{
                                width: '34px',
                                height: '34px',
                                borderRadius: '8px',
                                backgroundColor: '#eef2ff',
                                border: '1px solid #c7d2fe',
                                display: 'inline-flex',
                                alignItems: 'center',
                                justifyContent: 'center',
                                fontSize: '18px'
                            }}
                        >
                            📜
                        </span>
                        <div>
                            <h2 style={{ margin: 0, fontSize: '16px', fontWeight: 800, color: '#0f172a' }}>
                                제조사 성적서(COA) 발송 이력 및 리드타임 추적
                            </h2>
                            <p style={{ margin: '2px 0 0', fontSize: '12px', color: '#64748b' }}>
                                제조사 성적서 요청 발송 내역, 회신 소요시간 모니터링 및 미회신 건 리마인드 발송
                            </p>
                        </div>
                    </div>
                    <button
                        type="button"
                        onClick={onClose}
                        aria-label="닫기"
                        style={{
                            width: '32px',
                            height: '32px',
                            borderRadius: '50%',
                            border: '1px solid #e2e8f0',
                            backgroundColor: '#f8fafc',
                            color: '#475569',
                            fontSize: '16px',
                            fontWeight: 700,
                            cursor: 'pointer'
                        }}
                    >
                        ×
                    </button>
                </div>

                {/* 상단 KPI 요약 카드 */}
                <div
                    style={{
                        display: 'grid',
                        gridTemplateColumns: 'repeat(4, minmax(0, 1fr))',
                        gap: '12px',
                        padding: '14px 20px',
                        backgroundColor: '#f8fafc',
                        borderBottom: '1px solid #e2e8f0',
                        flexShrink: 0
                    }}
                >
                    <div style={{ backgroundColor: '#ffffff', padding: '12px 14px', borderRadius: '10px', border: '1px solid #e2e8f0', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                        <div>
                            <div style={{ fontSize: '11px', fontWeight: 700, color: '#64748b' }}>총 성적서 요청</div>
                            <div style={{ fontSize: '20px', fontWeight: 900, color: '#0f172a', marginTop: '2px' }}>
                                {summary.totalRequested || 0}<span style={{ fontSize: '12px', fontWeight: 500, color: '#64748b', marginLeft: '3px' }}>건</span>
                            </div>
                        </div>
                        <span style={{ fontSize: '24px' }}>📨</span>
                    </div>
                    <div style={{ backgroundColor: '#ffffff', padding: '12px 14px', borderRadius: '10px', border: '1px solid #a7f3d0', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                        <div>
                            <div style={{ fontSize: '11px', fontWeight: 700, color: '#059669' }}>회신 완료 (회신율)</div>
                            <div style={{ fontSize: '20px', fontWeight: 900, color: '#059669', marginTop: '2px' }}>
                                {summary.fulfilledCount || 0}
                                <span style={{ fontSize: '12px', fontWeight: 600, color: '#10b981', marginLeft: '6px' }}>({summary.fulfillmentRate || 0}%)</span>
                            </div>
                        </div>
                        <span style={{ fontSize: '24px' }}>✅</span>
                    </div>
                    <div style={{ backgroundColor: '#ffffff', padding: '12px 14px', borderRadius: '10px', border: '1px solid #fde68a', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                        <div>
                            <div style={{ fontSize: '11px', fontWeight: 700, color: '#b45309' }}>미회신 지연 건수</div>
                            <div style={{ fontSize: '20px', fontWeight: 900, color: '#b45309', marginTop: '2px' }}>
                                {summary.pendingCount || 0}<span style={{ fontSize: '12px', fontWeight: 500, color: '#d97706', marginLeft: '3px' }}>건</span>
                            </div>
                        </div>
                        <span style={{ fontSize: '24px' }}>⏳</span>
                    </div>
                    <div style={{ backgroundColor: '#ffffff', padding: '12px 14px', borderRadius: '10px', border: '1px solid #c7d2fe', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                        <div>
                            <div style={{ fontSize: '11px', fontWeight: 700, color: '#4f46e5' }}>평균 회신 리드타임</div>
                            <div style={{ fontSize: '20px', fontWeight: 900, color: '#4338ca', marginTop: '2px' }}>
                                {summary.avgLeadTimeHours
                                    ? (summary.avgLeadTimeHours < 24
                                        ? `${summary.avgLeadTimeHours}시간`
                                        : `${(summary.avgLeadTimeHours / 24).toFixed(1)}일`)
                                    : '-'}
                            </div>
                        </div>
                        <span style={{ fontSize: '24px' }}>⏱️</span>
                    </div>
                </div>

                {/* 필터 툴바 */}
                <div
                    style={{
                        padding: '10px 20px',
                        backgroundColor: '#ffffff',
                        borderBottom: '1px solid #e2e8f0',
                        display: 'flex',
                        flexWrap: 'wrap',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '10px',
                        flexShrink: 0
                    }}
                >
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <input
                            type="text"
                            placeholder="제조사명 검색"
                            value={manufacturerFilter}
                            onChange={(e) => setManufacturerFilter(e.target.value)}
                            style={{ ...inputStyle, width: '140px' }}
                        />
                        <select
                            value={statusFilter}
                            onChange={(e) => setStatusFilter(e.target.value)}
                            style={inputStyle}
                        >
                            <option value="">상태 전체</option>
                            <option value="REQUESTED">요청됨 (미회신)</option>
                            <option value="REMINDED">리마인드됨 (재요청)</option>
                            <option value="FULFILLED">회신 완료</option>
                        </select>
                        <input
                            type="date"
                            value={startDate}
                            onChange={(e) => setStartDate(e.target.value)}
                            style={inputStyle}
                        />
                        <span style={{ color: '#94a3b8', fontSize: '12px' }}>~</span>
                        <input
                            type="date"
                            value={endDate}
                            onChange={(e) => setEndDate(e.target.value)}
                            style={inputStyle}
                        />
                        <button
                            type="button"
                            onClick={fetchHistory}
                            disabled={loading}
                            style={{
                                padding: '6px 14px',
                                fontSize: '12px',
                                fontWeight: 700,
                                backgroundColor: '#0f172a',
                                color: '#ffffff',
                                border: 'none',
                                borderRadius: '7px',
                                cursor: loading ? 'not-allowed' : 'pointer',
                                whiteSpace: 'nowrap'
                            }}
                        >
                            🔍 조회
                        </button>
                    </div>

                    <button
                        type="button"
                        onClick={handleSendReminders}
                        disabled={reminding || selectedIds.length === 0}
                        style={{
                            padding: '7px 14px',
                            fontSize: '12px',
                            fontWeight: 700,
                            borderRadius: '8px',
                            border: (selectedIds.length > 0 && !reminding) ? 'none' : '1px solid #e2e8f0',
                            backgroundColor: (selectedIds.length > 0 && !reminding) ? '#dc2626' : '#f1f5f9',
                            color: (selectedIds.length > 0 && !reminding) ? '#ffffff' : '#94a3b8',
                            cursor: (reminding || selectedIds.length === 0) ? 'not-allowed' : 'pointer',
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '6px',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        <span>🔔</span>
                        <span>선택 건 리마인드 메일 발송 ({selectedIds.length}건)</span>
                    </button>
                </div>

                {/* 이력 테이블 */}
                <div style={{ flex: 1, overflow: 'auto', backgroundColor: '#ffffff', padding: '12px 20px', minHeight: '260px' }}>
                    {loading ? (
                        <CommonLoadingView
                            variant="inline"
                            message="성적서 요청 이력을 불러오는 중입니다..."
                            minHeight="240px"
                        />
                    ) : logs.length === 0 ? (
                        <div style={{ height: '240px', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', color: '#94a3b8', gap: '8px' }}>
                            <span style={{ fontSize: '30px' }}>📭</span>
                            <span style={{ fontSize: '13.5px', fontWeight: 600 }}>조회된 성적서 발송 이력이 없습니다.</span>
                        </div>
                    ) : (
                        <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
                            <thead style={{ position: 'sticky', top: 0, zIndex: 1 }}>
                                <tr>
                                    <th style={{ ...thStyle, textAlign: 'center', width: '38px' }}>
                                        <input
                                            type="checkbox"
                                            checked={isAllPendingSelected}
                                            onChange={handleSelectAllPending}
                                            title="미회신 건 전체 선택"
                                        />
                                    </th>
                                    <th style={thStyle}>요청일시</th>
                                    <th style={thStyle}>입고번호</th>
                                    <th style={thStyle}>품목코드</th>
                                    <th style={thStyle}>제품명</th>
                                    <th style={thStyle}>LOT 번호</th>
                                    <th style={thStyle}>제조사</th>
                                    <th style={thStyle}>수신 이메일</th>
                                    <th style={{ ...thStyle, textAlign: 'center' }}>리마인드</th>
                                    <th style={{ ...thStyle, textAlign: 'center' }}>회신 소요시간 / 상태</th>
                                    <th style={{ ...thStyle, textAlign: 'center' }}>진행 상태</th>
                                </tr>
                            </thead>
                            <tbody>
                                {logs.map((log) => {
                                    const isPending = log.status !== 'FULFILLED';
                                    const isSelected = selectedIds.includes(log.id);
                                    const badge = log.status === 'FULFILLED'
                                        ? { text: '회신완료', bg: '#ecfdf5', color: '#047857', border: '#a7f3d0' }
                                        : log.status === 'REMINDED'
                                            ? { text: '리마인드됨', bg: '#fff1f2', color: '#be123c', border: '#fecdd3' }
                                            : { text: '요청됨', bg: '#fffbeb', color: '#b45309', border: '#fde68a' };

                                    return (
                                        <tr
                                            key={log.id}
                                            style={{ backgroundColor: isSelected ? '#eef2ff' : '#ffffff' }}
                                        >
                                            <td style={{ ...tdStyle, textAlign: 'center' }}>
                                                {isPending ? (
                                                    <input
                                                        type="checkbox"
                                                        checked={isSelected}
                                                        onChange={() => handleToggleSelect(log.id)}
                                                    />
                                                ) : (
                                                    <span style={{ color: '#cbd5e1', fontSize: '11px' }}>-</span>
                                                )}
                                            </td>
                                            <td style={{ ...tdStyle, color: '#475569', whiteSpace: 'nowrap' }}>
                                                {log.requestedAt ? log.requestedAt.replace('T', ' ').substring(0, 16) : '-'}
                                            </td>
                                            <td style={{ ...tdStyle, fontFamily: 'monospace', color: '#334155' }}>{log.grnNumber || '-'}</td>
                                            <td style={{ ...tdStyle, fontFamily: 'monospace', fontWeight: 700, color: '#0f172a' }}>{log.itemCode}</td>
                                            <td style={{ ...tdStyle, maxWidth: '180px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', color: '#0f172a' }} title={log.productName}>
                                                {log.productName}
                                            </td>
                                            <td style={{ ...tdStyle, fontFamily: 'monospace', color: '#334155' }}>{log.lotNumber || '-'}</td>
                                            <td style={{ ...tdStyle, fontWeight: 600, color: '#334155' }}>{log.manufacturer}</td>
                                            <td style={{ ...tdStyle, color: '#64748b', fontFamily: 'monospace', fontSize: '11px', maxWidth: '150px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={log.recipientEmail}>
                                                {log.recipientEmail || '-'}
                                            </td>
                                            <td style={{ ...tdStyle, textAlign: 'center' }}>
                                                {log.reminderCount > 0 ? (
                                                    <span style={{ padding: '2px 8px', borderRadius: '999px', fontSize: '11px', fontWeight: 700, backgroundColor: '#fef3c7', color: '#b45309', border: '1px solid #fde68a' }}>
                                                        {log.reminderCount}회
                                                    </span>
                                                ) : (
                                                    <span style={{ color: '#94a3b8' }}>0</span>
                                                )}
                                            </td>
                                            <td style={{ ...tdStyle, textAlign: 'center', whiteSpace: 'nowrap', fontWeight: 600, color: log.status === 'FULFILLED' ? '#047857' : '#b45309' }}>
                                                {formatLeadTime(log)}
                                            </td>
                                            <td style={{ ...tdStyle, textAlign: 'center', whiteSpace: 'nowrap' }}>
                                                <span style={{ padding: '3px 8px', borderRadius: '999px', fontSize: '11px', fontWeight: 700, backgroundColor: badge.bg, color: badge.color, border: `1px solid ${badge.border}` }}>
                                                    {badge.text}
                                                </span>
                                            </td>
                                        </tr>
                                    );
                                })}
                            </tbody>
                        </table>
                    )}
                </div>

                {/* 푸터 */}
                <div
                    style={{
                        padding: '12px 20px',
                        backgroundColor: '#f8fafc',
                        borderTop: '1px solid #e2e8f0',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '12px',
                        fontSize: '12px',
                        color: '#64748b',
                        flexShrink: 0
                    }}
                >
                    <span>미회신 항목을 체크박스로 선택하여 제조사 담당자에게 즉시 리마인드 이메일을 발송할 수 있습니다.</span>
                    <button
                        type="button"
                        onClick={onClose}
                        style={{
                            padding: '7px 16px',
                            backgroundColor: '#ffffff',
                            border: '1px solid #cbd5e1',
                            borderRadius: '8px',
                            color: '#334155',
                            fontSize: '12.5px',
                            fontWeight: 700,
                            cursor: 'pointer',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        닫기
                    </button>
                </div>
            </div>
        </div>
        </ModalPortal>
    );
}
