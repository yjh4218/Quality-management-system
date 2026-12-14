/**
 * @fileoverview 사용자 수신 알림 확인 및 딥링크 이동 페이지 컴포넌트
 * @description
 * - 기능: 전체/미확인/확인완료 탭 필터, 다중 키워드 AND 검색, 개별/선택 일괄/전체 읽음 처리, 개별/선택 일괄 삭제 및 알림 클릭 시 관련 업무 화면 딥링크 이동을 제공합니다.
 * - 날짜 범위 정책: `useDateRangePreset` 훅을 사용하여 기본 `DEFAULT_RANGE_MONTHS` 개월 날짜 범위로 초기 조회하며, 시작일/종료일 모두 비어있을 경우 전체(`all: true`) 조회합니다.
 * - 권한: 별도의 리소스 권한 체크 없이 로그인한 `user` 본인의 알림 목록을 조회/관리합니다.
 * - MDI 탭 연동: 메인 MDI 탭 시스템 내 독립 페이지로 렌더링되며 알림 클릭 시 `onNavigate` 콜백을 통해 `claims`, `qualityPhotoAudit`, `users`, `announcements` 등 연관 탭으로 이동합니다.
 * - 스타일링: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용) — 본 컴포넌트는 `index.css` 클래스 및 인라인 `style` 속성 전용.
 * @api
 * - `getMyNotifications({ startDate, endDate, all })` (GET): 내 알림 목록 조회
 * - `readNotification(id)` (POST/PUT): 단일 알림 읽음 처리
 * - `readBatchNotifications(ids)` (POST/PUT): 선택 알림 일괄 읽음 처리
 * - `readAllNotifications()` (POST/PUT): 전체 알림 읽음 처리
 * - `deleteNotification(id)` (DELETE): 단일 알림 삭제
 * - `deleteBatchNotifications(ids)` (DELETE): 선택 알림 일괄 삭제
 * - `getClaimById(claimId, false)` (GET): 클레임 딥링크 이동용 상세 데이터 조회
 * @related
 * - `./api.js`: 알림 및 클레임 조회 API 함수
 * - `./hooks/useDateRangePreset.jsx`: 날짜 범위 프리셋 훅
 * - `./utils/searchUtils.js`: 다중 키워드 AND 검색 유틸
 * - `./ApprovalNotificationRulesPage.jsx`: 결재 알림 발송 규칙 설정 페이지
 */
import React, { useState, useEffect, useMemo } from 'react';
import { 
    getMyNotifications, 
    readNotification, 
    readAllNotifications, 
    readBatchNotifications, 
    deleteNotification, 
    deleteBatchNotifications, 
    getClaimById 
} from './api';
import { toast } from 'react-toastify';
import { matchesMultiFieldTokens } from './utils/searchUtils';
import useDateRangePreset, { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';

/**
 * 🔔 알림 확인 페이지
 * [디자인 표준] QMS 표준 둥근 모서리 및 HSL 컬러, 로딩 스피너 및 토스트 피드백 적용
 * [기능] 전체/미확인/확인완료 필터, 개별/전체 읽음 처리, 일괄 선택 읽음/삭제 처리, 업무 화면 이동(Deep Link) 지원
 */
const NotificationListPage = ({ user, onNavigate }) => {
    // 알림 목록, 탭/검색어/선택 ID 및 기본 3개월 날짜 범위 상태
    const [notifications, setNotifications] = useState([]);
    const [filter, setFilter] = useState('ALL'); // ALL, UNREAD, READ
    const [searchQuery, setSearchQuery] = useState('');
    const [isLoading, setIsLoading] = useState(false);
    const [selectedIds, setSelectedIds] = useState(new Set());
    const [dateRange, setDateRange] = useState(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS));
    const { renderPresetButtons } = useDateRangePreset(
        (start) => setDateRange(prev => ({ ...prev, startDate: start })),
        (end) => setDateRange(prev => ({ ...prev, endDate: end }))
    );

    /**
     * 선택된 날짜 범위 기준으로 현재 로그인 사용자의 알림 목록을 조회합니다.
     */
    const fetchNotifications = async () => {
        // 1. 로딩 상태 활성화
        setIsLoading(true);
        try {
            // 2. 시작일/종료일 모두 비어있으면 전체 조회(all: true) 파라미터 전달
            const res = await getMyNotifications({
                startDate: dateRange.startDate,
                endDate: dateRange.endDate,
                all: !dateRange.startDate && !dateRange.endDate
            });
            // 3. 응답 데이터 알림 목록 상태 반영
            if (res && res.data) {
                setNotifications(res.data);
            }
        } catch (err) {
            console.error("Failed to load notifications", err);
            toast.error("알림 목록을 불러오지 못했습니다.");
        } finally {
            setIsLoading(false);
        }
    };

    /**
     * 날짜 범위(`dateRange.startDate`, `dateRange.endDate`) 변경 시 내 알림 목록을 재조회합니다.
     */
    useEffect(() => {
        fetchNotifications();
    }, [dateRange.startDate, dateRange.endDate]);

    // 필터링된 알림 목록 (탭 필터 + 다중 키워드 AND 검색)
    const filteredNotifications = useMemo(() => {
        return notifications.filter(n => {
            if (filter === 'UNREAD' && n.read) return false;
            if (filter === 'READ' && !n.read) return false;

            if (searchQuery.trim()) {
                const combinedFields = [n.title, n.message, n.type];
                if (!matchesMultiFieldTokens(combinedFields, searchQuery)) {
                    return false;
                }
            }

            return true;
        });
    }, [notifications, filter, searchQuery]);

    // 체크박스 선택 토글
    const handleToggleSelect = (id) => {
        setSelectedIds(prev => {
            const next = new Set(prev);
            if (next.has(id)) {
                next.delete(id);
            } else {
                next.add(id);
            }
            return next;
        });
    };

    // 현재 필터된 목록 전체 선택 / 해제
    const handleToggleSelectAll = () => {
        if (selectedIds.size === filteredNotifications.length && filteredNotifications.length > 0) {
            setSelectedIds(new Set());
        } else {
            setSelectedIds(new Set(filteredNotifications.map(n => n.id)));
        }
    };

    // 선택 항목 일괄 읽음 처리
    /**
     * 체크박스로 선택된 알림들을 일괄 읽음 처리하고 목록을 갱신합니다.
     */
    const handleReadSelected = async () => {
        const ids = Array.from(selectedIds);
        if (ids.length === 0) return;

        try {
            await readBatchNotifications(ids);
            fetchNotifications();
            setSelectedIds(new Set());
            toast.success(`선택한 ${ids.length}건의 알림을 확인 처리했습니다.`);
        } catch (err) {
            console.error("Failed to batch read notifications", err);
            toast.error("선택 알림 읽음 처리에 실패했습니다.");
        }
    };

    // 선택 항목 일괄 삭제
    /**
     * 확인창 이후 체크박스로 선택된 알림들을 일괄 삭제하고 목록을 갱신합니다.
     */
    const handleDeleteSelected = async () => {
        const ids = Array.from(selectedIds);
        if (ids.length === 0) return;
        if (!window.confirm(`선택한 ${ids.length}건의 알림을 삭제하시겠습니까?`)) return;

        try {
            await deleteBatchNotifications(ids);
            fetchNotifications();
            setSelectedIds(new Set());
            toast.success(`선택한 ${ids.length}건의 알림이 삭제되었습니다.`);
        } catch (err) {
            console.error("Failed to batch delete notifications", err);
            toast.error("선택 알림 삭제에 실패했습니다.");
        }
    };

    /**
     * 단일 알림을 읽음 처리하고 `linkUrl`이 포함된 경우 연관 업무 화면(클레임, 생산감리, 사용자관리 등)으로 딥링크 이동합니다.
     * @param {number} id - 알림 ID
     * @param {string} [linkUrl] - 이동할 대상 URL 경로 및 쿼리 파라미터
     */
    const handleRead = async (id, linkUrl) => {
        try {
            // 1. 알림 읽음 처리 API 호출 및 목록 갱신
            await readNotification(id);
            fetchNotifications();
            toast.success("알림을 확인 처리했습니다.");

            // 2. 딥링크 URL이 존재하면 쿼리/경로에 따라 연관 업무 탭으로 이동
            if (linkUrl && onNavigate) {
                const url = new URL(linkUrl, window.location.origin);
                const searchParams = url.searchParams;
                const claimId = searchParams.get('claimId');
                const auditId = searchParams.get('auditId');
                const itemCode = searchParams.get('itemCode');

                // 3. 클레임/생산감리/고정 경로 매핑 분기 처리
                if (claimId) {
                    getClaimById(claimId, false).then(res => {
                        if (res && res.data) {
                            onNavigate('claims', res.data);
                        }
                    });
                } else if (itemCode) {
                    onNavigate('qualityPhotoAudit', { auditId, itemCode });
                } else {
                    const pathMap = {
                        '/user-management': 'users',
                        '/claims': 'claims',
                        '/production-audits': 'qualityPhotoAudit',
                        '/announcements': 'announcements'
                    };
                    const pageKey = pathMap[url.pathname];
                    if (pageKey) onNavigate(pageKey);
                }
            }
        } catch (err) {
            console.error("Failed to read notification", err);
            toast.error("알림 확인 처리에 실패했습니다.");
        }
    };

    /**
     * 확인창 이후 단일 알림을 삭제하고 목록을 갱신합니다.
     * @param {number} id - 삭제할 알림 ID
     */
    const handleDelete = async (id) => {
        if (!window.confirm("이 알림을 삭제하시겠습니까?")) return;
        try {
            await deleteNotification(id);
            fetchNotifications();
            toast.success("알림이 삭제되었습니다.");
        } catch (err) {
            console.error("Failed to delete notification", err);
            toast.error("알림 삭제에 실패했습니다.");
        }
    };

    /**
     * 현재 목록 내 모든 미확인 알림을 일괄 읽음 처리합니다.
     */
    const handleReadAll = async () => {
        const hasUnread = notifications.some(n => !n.read);
        if (!hasUnread) {
            toast.info("확인할 미확인 알림이 없습니다.");
            return;
        }

        try {
            await readAllNotifications();
            fetchNotifications();
            setSelectedIds(new Set());
            toast.success("모든 알림을 확인 처리했습니다.");
        } catch (err) {
            console.error("Failed to read all notifications", err);
            toast.error("전체 읽음 처리에 실패했습니다.");
        }
    };

    const getTypeBadgeClass = (type) => {
        switch (type) {
            case 'CLAIM': return 'notification-type-badge claim';
            case 'PRODUCTION_AUDIT': return 'notification-type-badge audit';
            case 'USER_APPROVAL': return 'notification-type-badge approval';
            default: return 'notification-type-badge announcement';
        }
    };

    const getTypeName = (type) => {
        switch (type) {
            case 'CLAIM': return '클레임';
            case 'PRODUCTION_AUDIT': return '생산감리';
            case 'USER_APPROVAL': return '사용자승인';
            default: return '공지';
        }
    };

    return (
        <div className="page-container-inner" style={{ padding: '30px', backgroundColor: '#f8fafc', minHeight: 'calc(100vh - 120px)' }}>
            {/* 페이지 헤더 */}
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '24px', flexWrap: 'wrap', gap: '12px' }}>
                <div>
                    <h2 style={{ fontSize: '22px', fontWeight: 'bold', color: '#0f172a', margin: 0 }}>🔔 수신 알림 확인</h2>
                    <p style={{ fontSize: '13px', color: '#64748b', marginTop: '6px' }}>QMS 내에서 발생한 최근 변경사항 및 검토 요청 이력입니다.</p>
                </div>
                <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                    {selectedIds.size > 0 && (
                        <>
                            <button 
                                onClick={handleReadSelected}
                                className="primary"
                                style={{ padding: '8px 16px', fontSize: '13px', display: 'flex', alignItems: 'center', gap: '6px', backgroundColor: '#2563eb' }}
                            >
                                ✓ 선택 알림 ({selectedIds.size}건) 읽음 처리
                            </button>
                            <button 
                                onClick={handleDeleteSelected}
                                style={{ 
                                    padding: '8px 16px', 
                                    fontSize: '13px', 
                                    display: 'flex', 
                                    alignItems: 'center', 
                                    gap: '6px',
                                    backgroundColor: '#fee2e2',
                                    color: '#b91c1c',
                                    border: '1px solid #fca5a5',
                                    borderRadius: '8px',
                                    fontWeight: 'bold',
                                    cursor: 'pointer'
                                }}
                            >
                                🗑️ 선택 삭제 ({selectedIds.size}건)
                            </button>
                        </>
                    )}
                    <button 
                        onClick={handleReadAll} 
                        className="secondary"
                        style={{ padding: '8px 16px', fontSize: '13px', display: 'flex', alignItems: 'center', gap: '6px' }}
                    >
                        ✓ 모든 알림 일괄 읽음
                    </button>
                </div>
            </div>

            {/* 필터 탭 바 및 기간·다중 키워드 검색창 (기본 3개월) */}
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px', borderBottom: '1px solid #e2e8f0', paddingBottom: '12px', flexWrap: 'wrap', gap: '10px' }}>
                <div style={{ display: 'flex', gap: '8px' }}>
                    {[
                        { key: 'ALL', label: '전체 알림' },
                        { key: 'UNREAD', label: `미확인 (${notifications.filter(n => !n.read).length})` },
                        { key: 'READ', label: '확인 완료' }
                    ].map(tab => (
                        <button
                            key={tab.key}
                            onClick={() => {
                                setFilter(tab.key);
                                setSelectedIds(new Set());
                            }}
                            style={{
                                padding: '8px 16px',
                                borderRadius: '8px',
                                border: 'none',
                                fontSize: '13.5px',
                                fontWeight: '600',
                                cursor: 'pointer',
                                backgroundColor: filter === tab.key ? '#e2e8f0' : 'transparent',
                                color: filter === tab.key ? '#0f172a' : '#64748b',
                                transition: 'all 0.2s'
                            }}
                        >
                            {tab.label}
                        </button>
                    ))}
                </div>

                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <span style={{ fontSize: '12px', fontWeight: 700, color: '#475569' }}>🗓️ 기간</span>
                    <input
                        type="date"
                        value={dateRange.startDate}
                        onChange={(e) => setDateRange(prev => ({ ...prev, startDate: e.target.value }))}
                        style={{ padding: '6px 8px', fontSize: '12.5px', borderRadius: '6px', border: '1px solid #cbd5e1', backgroundColor: '#fff' }}
                    />
                    <span style={{ color: '#94a3b8' }}>~</span>
                    <input
                        type="date"
                        value={dateRange.endDate}
                        onChange={(e) => setDateRange(prev => ({ ...prev, endDate: e.target.value }))}
                        style={{ padding: '6px 8px', fontSize: '12.5px', borderRadius: '6px', border: '1px solid #cbd5e1', backgroundColor: '#fff' }}
                    />
                    {renderPresetButtons()}
                    <div style={{ minWidth: '240px' }}>
                        <input
                            type="text"
                            value={searchQuery}
                            onChange={e => setSearchQuery(e.target.value)}
                            placeholder="🔍 알림 내용/제목 다중 검색 (예: 클레임, 토너)"
                            style={{ width: '100%', padding: '8px 12px', fontSize: '13px', borderRadius: '8px', border: '1px solid #cbd5e1', backgroundColor: '#fff' }}
                        />
                    </div>
                </div>
            </div>

            {/* 일괄 선택 툴바 */}
            {filteredNotifications.length > 0 && (
                <div style={{ 
                    display: 'flex', 
                    alignItems: 'center', 
                    justifyContent: 'space-between', 
                    padding: '10px 16px', 
                    marginBottom: '14px', 
                    backgroundColor: '#ffffff', 
                    border: '1px solid #e2e8f0', 
                    borderRadius: '10px',
                    fontSize: '13px'
                }}>
                    <label style={{ display: 'flex', alignItems: 'center', gap: '8px', cursor: 'pointer', fontWeight: '600', color: '#334155' }}>
                        <input 
                            type="checkbox"
                            checked={filteredNotifications.length > 0 && selectedIds.size === filteredNotifications.length}
                            onChange={handleToggleSelectAll}
                            style={{ width: '16px', height: '16px', cursor: 'pointer', accentColor: '#2563eb' }}
                        />
                        <span>목록 전체 선택 ({selectedIds.size} / {filteredNotifications.length}건 선택됨)</span>
                    </label>
                    {selectedIds.size > 0 && (
                        <button 
                            onClick={() => setSelectedIds(new Set())}
                            style={{ border: 'none', background: 'none', color: '#64748b', textDecoration: 'underline', cursor: 'pointer', fontSize: '12px' }}
                        >
                            선택 해제
                        </button>
                    )}
                </div>
            )}

            {/* 알림 리스트 영역 */}
            {isLoading ? (
                <div style={{ display: 'flex', justifyContent: 'center', padding: '100px 0' }}>
                    <div className="spinner-ring"></div>
                </div>
            ) : filteredNotifications.length === 0 ? (
                <div style={{
                    padding: '80px 20px',
                    textAlign: 'center',
                    background: '#ffffff',
                    borderRadius: '16px',
                    border: '1px solid #e2e8f0',
                    color: '#94a3b8',
                    display: 'flex',
                    flexDirection: 'column',
                    alignItems: 'center',
                    gap: '12px'
                }}>
                    <span style={{ fontSize: '48px' }}>🔔</span>
                    <p style={{ fontSize: '14px', margin: 0 }}>해당 조건에 해당하는 알림 사항이 없습니다.</p>
                </div>
            ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                    {filteredNotifications.map(n => {
                        const isChecked = selectedIds.has(n.id);
                        return (
                            <div 
                                key={n.id} 
                                style={{
                                    background: isChecked ? '#f0f7ff' : '#ffffff',
                                    border: isChecked ? '1.5px solid #3b82f6' : '1px solid #e2e8f0',
                                    borderRadius: '16px',
                                    padding: '18px 20px',
                                    display: 'flex',
                                    justifyContent: 'space-between',
                                    alignItems: 'center',
                                    gap: '16px',
                                    boxShadow: n.read ? 'none' : '0 4px 6px -1px rgba(0,0,0,0.02), 0 2px 4px -1px rgba(0,0,0,0.01)',
                                    borderLeft: n.read ? (isChecked ? '4px solid #3b82f6' : '1px solid #e2e8f0') : '4px solid #2563eb',
                                    transition: 'all 0.15s'
                                }}
                            >
                                {/* 체크박스 */}
                                <div style={{ display: 'flex', alignItems: 'center' }} onClick={e => e.stopPropagation()}>
                                    <input 
                                        type="checkbox"
                                        checked={isChecked}
                                        onChange={() => handleToggleSelect(n.id)}
                                        style={{ width: '18px', height: '18px', cursor: 'pointer', accentColor: '#2563eb' }}
                                    />
                                </div>

                                <div style={{ display: 'flex', flexDirection: 'column', gap: '6px', flex: 1 }}>
                                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                                        <span className={getTypeBadgeClass(n.type)}>
                                            {getTypeName(n.type)}
                                        </span>
                                        <span style={{ fontSize: '15px', fontWeight: n.read ? '600' : '700', color: '#1e293b' }}>
                                            {n.title}
                                        </span>
                                    </div>
                                    <p style={{ fontSize: '13.5px', color: '#475569', margin: '4px 0 0 0', lineHeight: '1.5', wordBreak: 'break-all' }}>
                                        {n.message}
                                    </p>
                                    <div style={{ fontSize: '11px', color: '#94a3b8', marginTop: '4px' }}>
                                        수신일시: {n.createdAt ? new Date(n.createdAt).toLocaleString('ko-KR') : '-'}
                                    </div>
                                </div>

                                {/* 액션 버튼 그룹 */}
                                <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexShrink: 0 }}>
                                    {n.linkUrl && (
                                        <button 
                                            className="secondary"
                                            onClick={() => handleRead(n.id, n.linkUrl)}
                                            style={{ padding: '8px 14px', fontSize: '12.5px', fontWeight: 'bold' }}
                                        >
                                            🔍 상세 이동
                                        </button>
                                    )}
                                    {!n.read && (
                                        <button 
                                            className="secondary"
                                            onClick={async () => {
                                                try {
                                                    await readNotification(n.id);
                                                    fetchNotifications();
                                                    toast.success("알림을 확인 처리했습니다.");
                                                } catch (err) {
                                                    console.error("Failed to read notification", err);
                                                    toast.error("알림 확인 처리에 실패했습니다.");
                                                }
                                            }}
                                            style={{ padding: '8px 14px', fontSize: '12.5px' }}
                                        >
                                            확인
                                        </button>
                                    )}
                                    <button 
                                        className="secondary"
                                        onClick={() => handleDelete(n.id)}
                                        style={{
                                            padding: '8px 12px',
                                            fontSize: '12.5px',
                                            color: '#ef4444',
                                            backgroundColor: '#fee2e2',
                                            border: '1px solid #fca5a5'
                                        }}
                                    >
                                        삭제
                                    </button>
                                </div>
                            </div>
                        );
                    })}
                </div>
            )}
        </div>
    );
};

export default NotificationListPage;
