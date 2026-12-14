/**
 * @fileoverview 제조사별 시험성적서(COA) 요청 이메일 일괄 발송 미리보기 모달
 * @description
 * - Props 계약: `isOpen`(boolean), `onClose`(Function), `previewData`(Array<Object>|null), `onSend`(Function, 제조사-이메일 매핑 전달), `startDate`(string), `endDate`(string)
 * - Portal / z-index 규칙: MUI `Dialog`가 내부적으로 `document.body` 포탈과 기본 `z-index`(1300)를 사용하여 최상위 레이어에 마운트됩니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 MUI sx + 인라인 style 전용)
 * - 주요 기능: 선택된 기간 내 COA 누락 품목을 제조사별로 그룹핑하여 수신 이메일 편집, 타사 도메인(Cross-Vendor) 경고 감지 차단, 발송 대상 체크박스 선택 및 이메일 본문 미리보기를 제공합니다.
 * @api GET /api/recipients/directory (`fetchRecipientDirectory`)
 * @related ../api.jsx, ./CoaRequestHistoryModal.jsx, ./common/ManufacturerRecipientAutocomplete.jsx
 */
import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { Dialog, CircularProgress, useMediaQuery } from '@mui/material';
import ManufacturerRecipientAutocomplete from './common/ManufacturerRecipientAutocomplete';
import { fetchRecipientDirectory } from '../api';

/**
 * 제조사별 시험성적서(COA) 요청 이메일 일괄 발송 미리보기 모달 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {boolean} props.isOpen 모달 열림 여부
 * @param {Function} props.onClose 모달 닫기 콜백
 * @param {Array<Object>|null} props.previewData 제조사별 누락 품목 및 기본 수신 이메일 목록
 * @param {Function} props.onSend 확정된 제조사-이메일 매핑 객체를 받아 발송을 실행하는 비동기 콜백
 * @param {string} props.startDate 조회 시작일 (`YYYY-MM-DD`)
 * @param {string} props.endDate 조회 종료일 (`YYYY-MM-DD`)
 * @returns {JSX.Element|null} 미리보기 다이얼로그 또는 `null`
 */
const CoaRequestPreviewModal = ({ isOpen, onClose, previewData, onSend, startDate, endDate }) => {
    // 반응형 모바일 뷰포트 판별 및 선택된 제조사 인덱스
    const isMobile = useMediaQuery('(max-width:768px)');
    const [selectedIdx, setSelectedIdx] = useState(0);
    // 제조사별 편집 이메일 맵, 발송 체크박스 맵, 타사 수신자 차단(Cross-Vendor) 맵
    const [editedEmails, setEditedEmails] = useState({});
    const [checkedMap, setCheckedMap] = useState({});
    const [crossVendorMap, setCrossVendorMap] = useState({});
    // 수신자 자동완성용 사내/제조사 디렉터리 목록, 발송 중 상태, 모바일 탭 전환 상태
    const [directoryRecipients, setDirectoryRecipients] = useState(null);
    const [isSending, setIsSending] = useState(false);
    const [mobileTab, setMobileTab] = useState('list'); // 'list' | 'preview'

    // 모달이 열리고 previewData가 전달되면 제조사별 초기 이메일·체크 상태·타사 차단 맵을 초기화하고 수신자 디렉터리를 조회합니다.
    useEffect(() => {
        if (isOpen && Array.isArray(previewData)) {
            const initialEmails = {};
            const initialChecked = {};
            previewData.forEach(mfr => {
                const email = (mfr.email || '').trim();
                initialEmails[mfr.manufacturerName] = email;
                initialChecked[mfr.manufacturerName] = email.length > 0;
            });
            setEditedEmails(initialEmails);
            setCheckedMap(initialChecked);
            setCrossVendorMap({});
            setSelectedIdx(0);
            setIsSending(false);
            setMobileTab('list');
            fetchRecipientDirectory().then((list) => {
                setDirectoryRecipients(Array.isArray(list) ? list : []);
            });
        }
    }, [previewData, isOpen]);

    // 전체 누락 품목(LOT) 합계 계산
    const totalMissingItems = useMemo(() => {
        if (!Array.isArray(previewData)) return 0;
        return previewData.reduce((sum, m) => sum + (m.items?.length || 0), 0);
    }, [previewData]);

    // 체크됨 + 이메일 존재 + 타사 도메인 차단 미발생 조건을 모두 만족하는 유효 발송 대상 제조사 목록
    const selectedValidManufacturers = useMemo(() => {
        if (!Array.isArray(previewData)) return [];
        return previewData.filter(m => {
            const email = (editedEmails[m.manufacturerName] || '').trim();
            return !!checkedMap[m.manufacturerName] && email.length > 0 && !crossVendorMap[m.manufacturerName];
        });
    }, [previewData, editedEmails, checkedMap, crossVendorMap]);

    /**
     * 제조사별 수신 이메일 입력 시 타사(Cross-Vendor) 도메인/수신자 혼입 여부를 격리·기록합니다.
     * @param {string} mfrName 제조사명
     * @param {boolean} hasCross 타사 수신자 감지 여부
     */
    const handleCrossVendorChange = useCallback((mfrName, hasCross) => {
        setCrossVendorMap(prev => {
            if (Boolean(prev[mfrName]) === Boolean(hasCross)) return prev;
            return { ...prev, [mfrName]: Boolean(hasCross) };
        });
    }, []);

    if (!isOpen || !previewData) return null;

    const currentMfr = previewData[selectedIdx] || previewData[0] || null;
    const allValidSelected =
        previewData.length > 0 &&
        previewData.every(m => {
            const email = (editedEmails[m.manufacturerName] || '').trim();
            return email.length === 0 || !!checkedMap[m.manufacturerName];
        }) &&
        selectedValidManufacturers.length > 0;

    /**
     * 이메일이 입력된 모든 제조사의 발송 체크박스를 일괄 선택/해제합니다.
     */
    const handleToggleAll = () => {
        const nextVal = !allValidSelected;
        const nextChecked = {};
        previewData.forEach(m => {
            const email = (editedEmails[m.manufacturerName] || '').trim();
            nextChecked[m.manufacturerName] = nextVal && email.length > 0;
        });
        setCheckedMap(nextChecked);
    };

    /**
     * 특정 제조사의 수신 이메일 변경을 반영하고 입력 여부에 따라 체크 상태를 자동 동기화합니다.
     * @param {string} mfrName 제조사명
     * @param {string} val 입력된 수신 이메일 문자열
     */
    const handleEmailChange = (mfrName, val) => {
        const trimmed = val.trim();
        setEditedEmails(prev => ({ ...prev, [mfrName]: val }));
        setCheckedMap(prev => ({
            ...prev,
            [mfrName]: trimmed.length > 0 ? (prev[mfrName] || true) : false
        }));
    };

    /**
     * 개별 제조사의 발송 대상 체크박스 선택 상태를 토글합니다. (이메일 미입력 시 무시)
     * @param {string} mfrName 제조사명
     */
    const handleToggleCheck = (mfrName) => {
        const email = (editedEmails[mfrName] || '').trim();
        if (!email) return;
        setCheckedMap(prev => ({ ...prev, [mfrName]: !prev[mfrName] }));
    };

    /**
     * 유효한 제조사-이메일 매핑 payload를 조립하여 부모의 COA 일괄 발송 콜백(`onSend`)을 실행합니다.
     * 타사 도메인 차단(`crossVendorMap`) 제조사는 발송 대상에서 빈 문자열로 격리 제외합니다.
     * @returns {Promise<void>}
     */
    const handleConfirmSend = async () => {
        // 1. 중복 발송 방지 및 유효 대상 존재 여부 확인
        if (isSending || selectedValidManufacturers.length === 0) return;
        setIsSending(true);
        try {
            // 2. 제조사별 수신 이메일 payload 구성 (체크 해제·미입력·타사 차단 건은 빈 문자열로 격리)
            const payload = {};
            previewData.forEach(m => {
                const email = (editedEmails[m.manufacturerName] || '').trim();
                const blocked = !!crossVendorMap[m.manufacturerName];
                payload[m.manufacturerName] = (checkedMap[m.manufacturerName] && email && !blocked) ? email : '';
            });
            // 3. 부모 컴포넌트의 실제 메일 일괄 발송 API 호출 대기
            await onSend(payload);
        } finally {
            // 4. 발송 진행 상태 해제
            setIsSending(false);
        }
    };

    const subjectText = `[QMS] 시험성적서(COA) 등록 요청의 건 (${startDate} ~ ${endDate})`;
    const excludedCount = previewData.length - selectedValidManufacturers.length;

    return (
        <Dialog
            open={isOpen}
            onClose={isSending ? undefined : onClose}
            maxWidth={false}
            PaperProps={{
                sx: {
                    width: isMobile ? '100vw' : 'min(1440px, 96vw)',
                    height: isMobile ? '100dvh' : '92vh',
                    maxWidth: 'none',
                    maxHeight: 'none',
                    borderRadius: isMobile ? 0 : '14px',
                    backgroundColor: '#ffffff',
                    display: 'flex',
                    flexDirection: 'column',
                    overflow: 'hidden',
                    margin: 0,
                    boxShadow: '0 25px 50px -12px rgba(15, 23, 42, 0.25)'
                }
            }}
        >
            {/* 상단 헤더 (고정) */}
            <div
                style={{
                    flexShrink: 0,
                    backgroundColor: '#ffffff',
                    padding: isMobile ? '12px 14px' : '14px 20px',
                    borderBottom: '1px solid #e2e8f0',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '12px'
                }}
            >
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0 }}>
                    <span
                        style={{
                            width: '32px',
                            height: '32px',
                            borderRadius: '8px',
                            backgroundColor: '#eff6ff',
                            border: '1px solid #bfdbfe',
                            display: 'inline-flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            fontSize: '16px',
                            flexShrink: 0
                        }}
                    >
                        📧
                    </span>
                    <div style={{ minWidth: 0 }}>
                        <h2
                            style={{
                                margin: 0,
                                fontSize: isMobile ? '15px' : '16px',
                                fontWeight: 800,
                                color: '#0f172a',
                                overflow: 'hidden',
                                textOverflow: 'ellipsis',
                                whiteSpace: 'nowrap'
                            }}
                        >
                            시험성적서(COA) 요청 메일 미리보기 및 일괄 발송
                        </h2>
                        <div style={{ fontSize: '12px', color: '#64748b', marginTop: '2px' }}>
                            제조사별 수신 이메일을 확인·수정한 뒤 일괄 발송할 수 있습니다.
                        </div>
                    </div>
                </div>
                <button
                    type="button"
                    onClick={onClose}
                    disabled={isSending}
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
                        display: 'inline-flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        cursor: isSending ? 'not-allowed' : 'pointer',
                        opacity: isSending ? 0.5 : 1,
                        flexShrink: 0
                    }}
                >
                    ×
                </button>
            </div>

            {/* 요약 배지 바 (고정) */}
            <div
                style={{
                    flexShrink: 0,
                    backgroundColor: '#f8fafc',
                    padding: isMobile ? '8px 14px' : '10px 20px',
                    borderBottom: '1px solid #e2e8f0',
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    gap: '10px',
                    fontSize: '12px'
                }}
            >
                <span style={{ padding: '4px 10px', borderRadius: '999px', backgroundColor: '#ffffff', border: '1px solid #cbd5e1', color: '#334155' }}>
                    📅 기간: <b>{startDate} ~ {endDate}</b>
                </span>
                <span style={{ padding: '4px 10px', borderRadius: '999px', backgroundColor: '#eff6ff', border: '1px solid #bfdbfe', color: '#1e40af' }}>
                    🏭 대상 제조사: <b>{previewData.length}개사</b>
                </span>
                <span style={{ padding: '4px 10px', borderRadius: '999px', backgroundColor: '#ecfdf5', border: '1px solid #a7f3d0', color: '#065f46' }}>
                    ✅ 발송 선택: <b>{selectedValidManufacturers.length}개사</b>
                </span>
                <span style={{ padding: '4px 10px', borderRadius: '999px', backgroundColor: '#fffbeb', border: '1px solid #fde68a', color: '#92400e' }}>
                    📦 미등록 품목(LOT): <b>{totalMissingItems}건</b>
                </span>
            </div>

            {/* 모바일 전용 탭 전환 바 */}
            {isMobile && previewData.length > 0 && (
                <div style={{ flexShrink: 0, display: 'flex', borderBottom: '1px solid #e2e8f0', backgroundColor: '#f8fafc' }}>
                    <button
                        type="button"
                        onClick={() => setMobileTab('list')}
                        style={{
                            flex: 1,
                            padding: '10px 8px',
                            border: 'none',
                            borderBottom: mobileTab === 'list' ? '2px solid #0284c7' : '2px solid transparent',
                            backgroundColor: mobileTab === 'list' ? '#ffffff' : 'transparent',
                            color: mobileTab === 'list' ? '#0f172a' : '#64748b',
                            fontSize: '12px',
                            fontWeight: 700,
                            cursor: 'pointer'
                        }}
                    >
                        제조사 선택 ({selectedValidManufacturers.length}/{previewData.length})
                    </button>
                    <button
                        type="button"
                        onClick={() => setMobileTab('preview')}
                        style={{
                            flex: 1,
                            padding: '10px 8px',
                            border: 'none',
                            borderBottom: mobileTab === 'preview' ? '2px solid #0284c7' : '2px solid transparent',
                            backgroundColor: mobileTab === 'preview' ? '#ffffff' : 'transparent',
                            color: mobileTab === 'preview' ? '#0f172a' : '#64748b',
                            fontSize: '12px',
                            fontWeight: 700,
                            cursor: 'pointer'
                        }}
                    >
                        메일 본문 미리보기
                    </button>
                </div>
            )}

            {/* 본문 2단 분할 */}
            <div
                style={{
                    flex: 1,
                    minHeight: 0,
                    display: 'flex',
                    flexDirection: isMobile ? 'column' : 'row',
                    backgroundColor: '#f1f5f9',
                    overflow: 'hidden'
                }}
            >
                {previewData.length === 0 ? (
                    <div style={{ flex: 1, display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '24px' }}>
                        <div style={{ backgroundColor: '#ffffff', border: '1px solid #e2e8f0', borderRadius: '12px', padding: '28px', textAlign: 'center', maxWidth: '420px' }}>
                            <div style={{ fontSize: '32px', marginBottom: '8px' }}>✅</div>
                            <div style={{ fontSize: '15px', fontWeight: 700, color: '#0f172a', marginBottom: '6px' }}>미등록 성적서 품목이 없습니다</div>
                            <div style={{ fontSize: '13px', color: '#64748b', lineHeight: 1.5 }}>
                                선택하신 기간({startDate} ~ {endDate}) 내 성적서 요청 대상 입고 건이 존재하지 않습니다.
                            </div>
                        </div>
                    </div>
                ) : (
                    <>
                        {/* 좌측 패널: 제조사 선택 및 이메일 관리 (32%) */}
                        {(!isMobile || mobileTab === 'list') && (
                            <div
                                style={{
                                    width: isMobile ? '100%' : '32%',
                                    minWidth: isMobile ? 'auto' : '340px',
                                    maxWidth: isMobile ? 'none' : '440px',
                                    flex: isMobile ? 1 : 'none',
                                    minHeight: 0,
                                    display: 'flex',
                                    flexDirection: 'column',
                                    backgroundColor: '#ffffff',
                                    borderRight: isMobile ? 'none' : '1px solid #e2e8f0'
                                }}
                            >
                                <div
                                    style={{
                                        flexShrink: 0,
                                        padding: '10px 14px',
                                        borderBottom: '1px solid #e2e8f0',
                                        backgroundColor: '#f8fafc',
                                        display: 'flex',
                                        alignItems: 'center',
                                        justifyContent: 'space-between',
                                        gap: '8px'
                                    }}
                                >
                                    <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '12px', fontWeight: 700, color: '#334155', cursor: 'pointer' }}>
                                        <input
                                            type="checkbox"
                                            checked={allValidSelected}
                                            onChange={handleToggleAll}
                                            style={{ width: '16px', height: '16px', cursor: 'pointer' }}
                                        />
                                        <span>전체 선택 / 해제</span>
                                    </label>
                                    <span style={{ fontSize: '11px', color: '#64748b' }}>이메일 미입력 시 자동 제외</span>
                                </div>

                                <div style={{ flex: 1, overflowY: 'auto', padding: '10px 12px', display: 'flex', flexDirection: 'column', gap: '10px' }}>
                                    {previewData.map((mfr, idx) => {
                                        const mfrName = mfr.manufacturerName;
                                        const emailVal = editedEmails[mfrName] ?? '';
                                        const hasEmail = emailVal.trim().length > 0;
                                        const isCrossBlocked = !!crossVendorMap[mfrName];
                                        const isChecked = !!checkedMap[mfrName] && hasEmail && !isCrossBlocked;
                                        const isSelected = idx === selectedIdx;

                                        return (
                                            <div
                                                key={mfrName}
                                                onClick={() => {
                                                    setSelectedIdx(idx);
                                                    if (isMobile) setMobileTab('preview');
                                                }}
                                                style={{
                                                    padding: '12px',
                                                    borderRadius: '10px',
                                                    border: isSelected ? '2px solid #0284c7' : '1px solid #e2e8f0',
                                                    backgroundColor: isSelected ? '#f0f9ff' : '#ffffff',
                                                    cursor: 'pointer',
                                                    display: 'flex',
                                                    flexDirection: 'column',
                                                    gap: '8px',
                                                    boxShadow: isSelected ? '0 2px 6px rgba(2, 132, 199, 0.12)' : 'none'
                                                }}
                                            >
                                                <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px' }}>
                                                    <label
                                                        onClick={e => e.stopPropagation()}
                                                        style={{ display: 'flex', alignItems: 'center', gap: '8px', minWidth: 0, cursor: 'pointer', flex: 1 }}
                                                    >
                                                        <input
                                                            type="checkbox"
                                                            checked={isChecked}
                                                            disabled={!hasEmail || isCrossBlocked}
                                                            onChange={() => handleToggleCheck(mfrName)}
                                                            style={{ width: '16px', height: '16px', flexShrink: 0, cursor: (hasEmail && !isCrossBlocked) ? 'pointer' : 'not-allowed' }}
                                                        />
                                                        <span style={{ fontSize: '13px', fontWeight: 700, color: '#0f172a', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                                                            {mfrName}
                                                        </span>
                                                    </label>
                                                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexShrink: 0 }}>
                                                        <span style={{ padding: '2px 7px', borderRadius: '999px', backgroundColor: '#f1f5f9', color: '#334155', fontSize: '11px', fontWeight: 700 }}>
                                                            {mfr.items?.length || 0}건
                                                        </span>
                                                        {isCrossBlocked && (
                                                            <span style={{ padding: '2px 7px', borderRadius: '999px', backgroundColor: '#fef2f2', color: '#b91c1c', border: '1px solid #fecaca', fontSize: '11px', fontWeight: 700 }}>
                                                                타사 차단
                                                            </span>
                                                        )}
                                                        {!hasEmail && (
                                                            <span style={{ padding: '2px 7px', borderRadius: '999px', backgroundColor: '#fef3c7', color: '#b45309', border: '1px solid #fcd34d', fontSize: '11px', fontWeight: 700 }}>
                                                                이메일 미입력
                                                            </span>
                                                        )}
                                                    </div>
                                                </div>
                                                <ManufacturerRecipientAutocomplete
                                                    manufacturerName={mfrName}
                                                    value={emailVal}
                                                    onChange={(val) => handleEmailChange(mfrName, val)}
                                                    recipients={directoryRecipients}
                                                    allowInternal={true}
                                                    placeholder="담당자 이름 또는 이메일 입력 (콤마로 다중 지정)"
                                                    onCrossVendorChange={(hasCross) => handleCrossVendorChange(mfrName, hasCross)}
                                                />
                                            </div>
                                        );
                                    })}
                                </div>
                            </div>
                        )}

                        {/* 우측 패널: 선택 제조사 메일 본문 미리보기 (68%) */}
                        {(!isMobile || mobileTab === 'preview') && (
                            <div
                                style={{
                                    flex: 1,
                                    minWidth: 0,
                                    minHeight: 0,
                                    overflowY: 'auto',
                                    padding: isMobile ? '12px' : '18px 24px',
                                    display: 'flex',
                                    flexDirection: 'column',
                                    gap: '12px'
                                }}
                            >
                                {currentMfr && (
                                    <div
                                        style={{
                                            backgroundColor: '#ffffff',
                                            border: '1px solid #e2e8f0',
                                            borderRadius: '12px',
                                            boxShadow: '0 1px 3px rgba(15, 23, 42, 0.06)',
                                            overflow: 'hidden',
                                            display: 'flex',
                                            flexDirection: 'column'
                                        }}
                                    >
                                        {/* 메타 정보 카드 */}
                                        <div
                                            style={{
                                                padding: '14px 16px',
                                                backgroundColor: '#f8fafc',
                                                borderBottom: '1px solid #e2e8f0',
                                                display: 'flex',
                                                flexDirection: 'column',
                                                gap: '8px',
                                                fontSize: '12.5px'
                                            }}
                                        >
                                            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                                                <span style={{ fontWeight: 700, color: '#64748b', minWidth: '64px' }}>받는 사람</span>
                                                {(editedEmails[currentMfr.manufacturerName] || '').trim() ? (
                                                    <span style={{ fontWeight: 700, color: '#0f172a', wordBreak: 'break-all' }}>
                                                        {editedEmails[currentMfr.manufacturerName]}
                                                    </span>
                                                ) : (
                                                    <span style={{ padding: '2px 8px', borderRadius: '6px', backgroundColor: '#fef3c7', color: '#b45309', fontWeight: 700, fontSize: '11.5px' }}>
                                                        이메일 미입력 (발송 제외됨)
                                                    </span>
                                                )}
                                                {currentMfr.emailSource && (
                                                    <span style={{ padding: '2px 8px', borderRadius: '6px', backgroundColor: '#e2e8f0', color: '#475569', fontSize: '11px', fontWeight: 600 }}>
                                                        출처: {currentMfr.emailSource}
                                                    </span>
                                                )}
                                            </div>
                                            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                                                <span style={{ fontWeight: 700, color: '#64748b', minWidth: '64px' }}>메일 제목</span>
                                                <span style={{ fontWeight: 700, color: '#0f172a' }}>{subjectText}</span>
                                            </div>
                                        </div>

                                        {/* HTML 메일 본문 및 품목 테이블 */}
                                        <div style={{ padding: '18px 20px', fontSize: '13px', color: '#334155', lineHeight: 1.6, display: 'flex', flexDirection: 'column', gap: '12px' }}>
                                            <h3 style={{ margin: 0, fontSize: '16px', fontWeight: 800, color: '#0f172a', borderBottom: '2px solid #cbd5e1', paddingBottom: '8px' }}>
                                                시험성적서(COA) 제출 요청 공문
                                            </h3>
                                            <p style={{ margin: 0 }}>
                                                안녕하세요, <b>{currentMfr.manufacturerName}</b> 품질관리 담당자님.
                                            </p>
                                            <p style={{ margin: 0 }}>
                                                통합 품질 관리 시스템(QMS) 확인 결과, 아래 입고 제품들의 <b>시험성적서(COA)가 등록되지 않았습니다.</b><br />
                                                확인 후 QMS 시스템에 접속하시어 빠른 시일 내에 성적서 PDF 파일을 업로드해 주시기 바랍니다.
                                            </p>

                                            <div style={{ border: '1px solid #cbd5e1', borderRadius: '8px', overflow: 'hidden' }}>
                                                <div style={{ overflowX: 'auto' }}>
                                                    <table style={{ width: '100%', tableLayout: 'auto', borderCollapse: 'collapse', fontSize: '12.5px' }}>
                                                        <thead>
                                                            <tr style={{ backgroundColor: '#f1f5f9', borderBottom: '2px solid #cbd5e1', color: '#1e293b' }}>
                                                                <th style={{ padding: '10px 12px', textAlign: 'left', fontWeight: 700, whiteSpace: 'nowrap' }}>입고일자</th>
                                                                <th style={{ padding: '10px 12px', textAlign: 'left', fontWeight: 700, whiteSpace: 'nowrap' }}>입고번호</th>
                                                                <th style={{ padding: '10px 12px', textAlign: 'left', fontWeight: 700, whiteSpace: 'nowrap' }}>품목코드</th>
                                                                <th style={{ padding: '10px 12px', textAlign: 'left', fontWeight: 700, minWidth: '180px' }}>제품명</th>
                                                                <th style={{ padding: '10px 12px', textAlign: 'left', fontWeight: 700, whiteSpace: 'nowrap' }}>LOT 번호</th>
                                                                <th style={{ padding: '10px 12px', textAlign: 'right', fontWeight: 700, whiteSpace: 'nowrap' }}>입고수량</th>
                                                            </tr>
                                                        </thead>
                                                        <tbody>
                                                            {currentMfr.items?.map((item, idx) => (
                                                                <tr
                                                                    key={idx}
                                                                    style={{
                                                                        backgroundColor: idx % 2 === 1 ? '#f8fafc' : '#ffffff',
                                                                        borderBottom: '1px solid #e2e8f0'
                                                                    }}
                                                                >
                                                                    <td style={{ padding: '10px 12px', whiteSpace: 'nowrap' }}>{item.inboundDate || '-'}</td>
                                                                    <td style={{ padding: '10px 12px', whiteSpace: 'nowrap', fontFamily: 'monospace' }}>{item.grnNumber || '-'}</td>
                                                                    <td style={{ padding: '10px 12px', whiteSpace: 'nowrap', fontFamily: 'monospace', fontWeight: 600 }}>{item.itemCode}</td>
                                                                    <td style={{ padding: '10px 12px', wordBreak: 'keep-all' }}>{item.productName}</td>
                                                                    <td style={{ padding: '10px 12px', whiteSpace: 'nowrap' }}>{item.lotNumber || '-'}</td>
                                                                    <td style={{ padding: '10px 12px', textAlign: 'right', whiteSpace: 'nowrap', fontWeight: 700 }}>
                                                                        {Number(item.quantity || 0).toLocaleString()}
                                                                    </td>
                                                                </tr>
                                                            ))}
                                                        </tbody>
                                                    </table>
                                                </div>
                                            </div>

                                            <p style={{ margin: 0, fontSize: '11.5px', color: '#94a3b8' }}>
                                                ※ 본 안내는 QMS 시스템에서 자동 추출되어 발송됩니다.
                                            </p>
                                        </div>
                                    </div>
                                )}
                            </div>
                        )}
                    </>
                )}
            </div>

            {/* 하단 푸터 (고정) */}
            <div
                style={{
                    flexShrink: 0,
                    backgroundColor: '#ffffff',
                    borderTop: '1px solid #e2e8f0',
                    padding: isMobile ? '10px 14px' : '12px 20px',
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '10px'
                }}
            >
                <div style={{ fontSize: '12.5px', color: '#475569' }}>
                    발송 대상: <b style={{ color: '#0f172a' }}>{selectedValidManufacturers.length}개사</b>
                    {excludedCount > 0 && (
                        <span style={{ marginLeft: '6px', color: '#b45309', fontWeight: 600 }}>
                            (제외 {excludedCount}개사)
                        </span>
                    )}
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <button
                        type="button"
                        onClick={onClose}
                        disabled={isSending}
                        style={{
                            padding: '8px 16px',
                            borderRadius: '8px',
                            border: '1px solid #cbd5e1',
                            backgroundColor: '#ffffff',
                            color: '#334155',
                            fontSize: '13px',
                            fontWeight: 700,
                            cursor: isSending ? 'not-allowed' : 'pointer',
                            opacity: isSending ? 0.5 : 1,
                            whiteSpace: 'nowrap'
                        }}
                    >
                        취소
                    </button>
                    {previewData.length > 0 && (
                        <button
                            type="button"
                            onClick={handleConfirmSend}
                            disabled={isSending || selectedValidManufacturers.length === 0}
                            style={{
                                padding: '8px 18px',
                                borderRadius: '8px',
                                border: 'none',
                                backgroundColor: (isSending || selectedValidManufacturers.length === 0) ? '#94a3b8' : '#0f172a',
                                color: '#ffffff',
                                fontSize: '13px',
                                fontWeight: 700,
                                cursor: (isSending || selectedValidManufacturers.length === 0) ? 'not-allowed' : 'pointer',
                                display: 'inline-flex',
                                alignItems: 'center',
                                gap: '6px',
                                whiteSpace: 'nowrap'
                            }}
                        >
                            {isSending && <CircularProgress size={14} color="inherit" />}
                            <span>
                                {isSending
                                    ? '발송 중...'
                                    : `선택 제조사 일괄 발송 (${selectedValidManufacturers.length}개사)`}
                            </span>
                        </button>
                    )}
                </div>
            </div>
        </Dialog>
    );
};

export default CoaRequestPreviewModal;
