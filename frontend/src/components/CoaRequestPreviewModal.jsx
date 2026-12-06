import React, { useState, useEffect, useMemo } from 'react';
import { Dialog, CircularProgress } from '@mui/material';

const CoaRequestPreviewModal = ({ isOpen, onClose, previewData, onSend, startDate, endDate }) => {
    const [selectedIdx, setSelectedIdx] = useState(0);
    const [editedEmails, setEditedEmails] = useState({});
    const [checkedMap, setCheckedMap] = useState({});
    const [isSending, setIsSending] = useState(false);
    const [mobileTab, setMobileTab] = useState('list'); // 'list' | 'preview'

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
            setSelectedIdx(0);
            setIsSending(false);
            setMobileTab('list');
        }
    }, [previewData, isOpen]);

    const totalMissingItems = useMemo(() => {
        if (!Array.isArray(previewData)) return 0;
        return previewData.reduce((sum, m) => sum + (m.items?.length || 0), 0);
    }, [previewData]);

    const selectedValidManufacturers = useMemo(() => {
        if (!Array.isArray(previewData)) return [];
        return previewData.filter(m => {
            const email = (editedEmails[m.manufacturerName] || '').trim();
            return !!checkedMap[m.manufacturerName] && email.length > 0;
        });
    }, [previewData, editedEmails, checkedMap]);

    if (!isOpen || !previewData) return null;

    const currentMfr = previewData[selectedIdx] || previewData[0] || null;
    const allValidSelected =
        previewData.length > 0 &&
        previewData.every(m => {
            const email = (editedEmails[m.manufacturerName] || '').trim();
            return email.length === 0 || !!checkedMap[m.manufacturerName];
        }) &&
        selectedValidManufacturers.length > 0;

    const handleToggleAll = () => {
        const nextVal = !allValidSelected;
        const nextChecked = {};
        previewData.forEach(m => {
            const email = (editedEmails[m.manufacturerName] || '').trim();
            nextChecked[m.manufacturerName] = nextVal && email.length > 0;
        });
        setCheckedMap(nextChecked);
    };

    const handleEmailChange = (mfrName, val) => {
        const trimmed = val.trim();
        setEditedEmails(prev => ({ ...prev, [mfrName]: val }));
        setCheckedMap(prev => ({
            ...prev,
            [mfrName]: trimmed.length > 0 ? (prev[mfrName] || true) : false
        }));
    };

    const handleToggleCheck = (mfrName) => {
        const email = (editedEmails[mfrName] || '').trim();
        if (!email) return;
        setCheckedMap(prev => ({ ...prev, [mfrName]: !prev[mfrName] }));
    };

    const handleConfirmSend = async () => {
        if (isSending || selectedValidManufacturers.length === 0) return;
        setIsSending(true);
        try {
            const payload = {};
            previewData.forEach(m => {
                const email = (editedEmails[m.manufacturerName] || '').trim();
                payload[m.manufacturerName] = (checkedMap[m.manufacturerName] && email) ? email : '';
            });
            await onSend(payload);
        } finally {
            setIsSending(false);
        }
    };

    const subjectText = `[QMS] 시험성적서(COA) 등록 요청의 건 (${startDate} ~ ${endDate})`;

    return (
        <Dialog
            open={isOpen}
            onClose={isSending ? undefined : onClose}
            maxWidth={false}
            PaperProps={{
                className: 'w-full h-[100dvh] rounded-none md:max-w-5xl md:w-[94vw] md:h-[86vh] md:rounded-xl flex flex-col overflow-hidden m-0 shadow-2xl'
            }}
        >
            {/* 상단 고정 헤더 + 요약 배지 바 */}
            <div className="shrink-0 bg-slate-900 text-white px-4 py-3 flex flex-col gap-2 border-b border-slate-700">
                <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2 min-w-0">
                        <span className="text-lg">📧</span>
                        <h2 className="text-sm md:text-base font-bold truncate m-0">
                            시험성적서(COA) 요청 메일 미리보기 및 일괄 발송
                        </h2>
                    </div>
                    <button
                        type="button"
                        onClick={onClose}
                        disabled={isSending}
                        className="text-slate-300 hover:text-white text-lg leading-none px-2 py-1 rounded hover:bg-slate-800 disabled:opacity-50"
                        aria-label="닫기"
                    >
                        ✕
                    </button>
                </div>
                <div className="flex flex-wrap items-center gap-2 text-xs">
                    <span className="px-2.5 py-0.5 rounded-full bg-slate-800 border border-slate-700 text-slate-200">
                        📅 기간: <b>{startDate} ~ {endDate}</b>
                    </span>
                    <span className="px-2.5 py-0.5 rounded-full bg-blue-900/60 border border-blue-700 text-blue-100">
                        🏭 대상 제조사: <b>{previewData.length}개사</b>
                    </span>
                    <span className="px-2.5 py-0.5 rounded-full bg-emerald-900/60 border border-emerald-700 text-emerald-100">
                        ✅ 발송 선택: <b>{selectedValidManufacturers.length}개사</b>
                    </span>
                    <span className="px-2.5 py-0.5 rounded-full bg-amber-900/60 border border-amber-700 text-amber-100">
                        📦 미등록 품목(LOT): <b>{totalMissingItems}건</b>
                    </span>
                </div>
            </div>

            {/* 모바일 전용 탭 전환 바 */}
            {previewData.length > 0 && (
                <div className="shrink-0 flex md:hidden border-b border-slate-200 bg-slate-50">
                    <button
                        type="button"
                        onClick={() => setMobileTab('list')}
                        className={`flex-1 py-2 text-xs font-bold ${mobileTab === 'list' ? 'bg-white text-slate-900 border-b-2 border-slate-900' : 'text-slate-500'}`}
                    >
                        제조사 선택 ({selectedValidManufacturers.length}/{previewData.length})
                    </button>
                    <button
                        type="button"
                        onClick={() => setMobileTab('preview')}
                        className={`flex-1 py-2 text-xs font-bold ${mobileTab === 'preview' ? 'bg-white text-slate-900 border-b-2 border-slate-900' : 'text-slate-500'}`}
                    >
                        메일 본문 미리보기
                    </button>
                </div>
            )}

            {/* 본문 2단 분할 영역 */}
            <div className="flex-1 min-h-0 flex flex-col md:flex-row bg-slate-50 overflow-hidden">
                {previewData.length === 0 ? (
                    <div className="flex-1 flex items-center justify-center p-6">
                        <div className="bg-white border border-slate-200 rounded-xl p-6 text-center max-w-md shadow-sm">
                            <div className="text-3xl mb-2">✅</div>
                            <div className="text-sm font-bold text-slate-800 mb-1">미등록 성적서 품목이 없습니다</div>
                            <div className="text-xs text-slate-500">
                                선택하신 기간({startDate} ~ {endDate}) 내 성적서 요청 대상 입고 건이 존재하지 않습니다.
                            </div>
                        </div>
                    </div>
                ) : (
                    <>
                        {/* 좌측 패널: 제조사 선택 및 이메일 관리 (~36%) */}
                        <div className={`${mobileTab === 'list' ? 'flex' : 'hidden'} md:flex flex-col w-full md:w-[36%] border-r border-slate-200 bg-white min-h-0`}>
                            <div className="shrink-0 px-3 py-2.5 border-b border-slate-200 bg-slate-50 flex items-center justify-between">
                                <label className="flex items-center gap-2 text-xs font-bold text-slate-700 cursor-pointer select-none">
                                    <input
                                        type="checkbox"
                                        checked={allValidSelected}
                                        onChange={handleToggleAll}
                                        className="w-4 h-4 rounded border-slate-300 text-slate-900"
                                    />
                                    <span>전체 선택 / 해제</span>
                                </label>
                                <span className="text-[11px] text-slate-500">
                                    이메일 미입력 시 자동 제외
                                </span>
                            </div>

                            <div className="flex-1 overflow-y-auto p-2.5 flex flex-col gap-2">
                                {previewData.map((mfr, idx) => {
                                    const mfrName = mfr.manufacturerName;
                                    const emailVal = editedEmails[mfrName] ?? '';
                                    const hasEmail = emailVal.trim().length > 0;
                                    const isChecked = !!checkedMap[mfrName] && hasEmail;
                                    const isSelected = idx === selectedIdx;

                                    return (
                                        <div
                                            key={mfrName}
                                            onClick={() => {
                                                setSelectedIdx(idx);
                                                if (window.innerWidth < 768) setMobileTab('preview');
                                            }}
                                            className={`p-2.5 rounded-lg border transition-colors cursor-pointer ${
                                                isSelected
                                                    ? 'border-slate-900 bg-slate-50 shadow-sm'
                                                    : 'border-slate-200 bg-white hover:border-slate-300'
                                            }`}
                                        >
                                            <div className="flex items-center justify-between gap-2 mb-1.5">
                                                <label
                                                    className="flex items-center gap-2 min-w-0 cursor-pointer"
                                                    onClick={e => e.stopPropagation()}
                                                >
                                                    <input
                                                        type="checkbox"
                                                        checked={isChecked}
                                                        disabled={!hasEmail}
                                                        onChange={() => handleToggleCheck(mfrName)}
                                                        className="w-4 h-4 rounded border-slate-300 text-slate-900 disabled:opacity-40"
                                                    />
                                                    <span className="text-xs font-bold text-slate-900 truncate">
                                                        {mfrName}
                                                    </span>
                                                </label>
                                                <div className="flex items-center gap-1 shrink-0">
                                                    <span className="px-1.5 py-0.5 rounded bg-slate-100 text-slate-700 text-[11px] font-semibold">
                                                        {mfr.items?.length || 0}건
                                                    </span>
                                                    {!hasEmail && (
                                                        <span className="px-1.5 py-0.5 rounded bg-amber-100 text-amber-800 border border-amber-300 text-[10px] font-bold">
                                                            이메일 미입력
                                                        </span>
                                                    )}
                                                </div>
                                            </div>
                                            <input
                                                type="text"
                                                value={emailVal}
                                                onClick={e => e.stopPropagation()}
                                                onChange={e => handleEmailChange(mfrName, e.target.value)}
                                                placeholder="수신 이메일 입력 (콤마로 다중 지정 가능)"
                                                className={`w-full px-2.5 py-1.5 text-xs rounded border outline-none transition-colors ${
                                                    hasEmail
                                                        ? 'border-slate-300 bg-white focus:border-slate-900'
                                                        : 'border-amber-400 bg-amber-50/60 focus:border-amber-600'
                                                }`}
                                            />
                                        </div>
                                    );
                                })}
                            </div>
                        </div>

                        {/* 우측 패널: 선택 제조사 메일 본문 미리보기 (~64%) */}
                        <div className={`${mobileTab === 'preview' ? 'flex' : 'hidden'} md:flex flex-col w-full md:w-[64%] min-h-0 overflow-y-auto p-3 md:p-4`}>
                            {currentMfr && (
                                <div className="bg-white border border-slate-200 rounded-xl shadow-sm flex flex-col min-h-0">
                                    {/* 메일 메타 헤더 */}
                                    <div className="p-3.5 border-b border-slate-200 bg-slate-50/70 rounded-t-xl flex flex-col gap-1.5 text-xs">
                                        <div className="flex items-start gap-2">
                                            <span className="font-bold text-slate-500 w-16 shrink-0">받는 사람</span>
                                            <div className="flex flex-wrap items-center gap-1.5 min-w-0">
                                                {(editedEmails[currentMfr.manufacturerName] || '').trim() ? (
                                                    <span className="font-semibold text-slate-900 break-all">
                                                        {editedEmails[currentMfr.manufacturerName]}
                                                    </span>
                                                ) : (
                                                    <span className="px-2 py-0.5 rounded bg-amber-100 text-amber-800 font-bold">
                                                        이메일 미입력 (발송 제외됨)
                                                    </span>
                                                )}
                                                {currentMfr.emailSource && (
                                                    <span className="px-1.5 py-0.5 rounded bg-slate-200 text-slate-600 text-[10px]">
                                                        출처: {currentMfr.emailSource}
                                                    </span>
                                                )}
                                            </div>
                                        </div>
                                        <div className="flex items-start gap-2">
                                            <span className="font-bold text-slate-500 w-16 shrink-0">메일 제목</span>
                                            <span className="font-bold text-slate-900">{subjectText}</span>
                                        </div>
                                    </div>

                                    {/* 실제 HTML 메일 본문 카드 */}
                                    <div className="p-4 text-xs md:text-sm text-slate-700 leading-relaxed flex flex-col gap-3">
                                        <h3 className="text-base font-bold text-slate-900 border-b-2 border-slate-200 pb-2 m-0">
                                            시험성적서(COA) 제출 요청 공문
                                        </h3>
                                        <p className="m-0">
                                            안녕하세요, <b>{currentMfr.manufacturerName}</b> 품질관리 담당자님.
                                        </p>
                                        <p className="m-0">
                                            통합 품질 관리 시스템(QMS) 확인 결과, 아래 입고 제품들의 <b>시험성적서(COA)가 등록되지 않았습니다.</b><br />
                                            확인 후 QMS 시스템에 접속하시어 빠른 시일 내에 성적서 PDF 파일을 업로드해 주시기 바랍니다.
                                        </p>

                                        <div className="border border-slate-200 rounded-lg overflow-hidden">
                                            <div className="max-h-[260px] overflow-y-auto">
                                                <table className="w-full border-collapse text-xs">
                                                    <thead className="bg-slate-100 sticky top-0 z-10">
                                                        <tr className="border-b border-slate-300 text-slate-700">
                                                            <th className="p-2 text-left font-bold">입고일자</th>
                                                            <th className="p-2 text-left font-bold">입고번호</th>
                                                            <th className="p-2 text-left font-bold">품목코드</th>
                                                            <th className="p-2 text-left font-bold">제품명</th>
                                                            <th className="p-2 text-left font-bold">LOT 번호</th>
                                                            <th className="p-2 text-right font-bold">입고수량</th>
                                                        </tr>
                                                    </thead>
                                                    <tbody className="divide-y divide-slate-200">
                                                        {currentMfr.items?.map((item, idx) => (
                                                            <tr key={idx} className="hover:bg-slate-50">
                                                                <td className="p-2 whitespace-nowrap">{item.inboundDate || '-'}</td>
                                                                <td className="p-2 whitespace-nowrap font-mono text-[11px]">{item.grnNumber || '-'}</td>
                                                                <td className="p-2 whitespace-nowrap font-mono text-[11px]">{item.itemCode}</td>
                                                                <td className="p-2">{item.productName}</td>
                                                                <td className="p-2 whitespace-nowrap">{item.lotNumber || '-'}</td>
                                                                <td className="p-2 text-right whitespace-nowrap font-medium">
                                                                    {Number(item.quantity || 0).toLocaleString()}
                                                                </td>
                                                            </tr>
                                                        ))}
                                                    </tbody>
                                                </table>
                                            </div>
                                        </div>

                                        <p className="text-[11px] text-slate-400 m-0">
                                            ※ 본 안내는 QMS 시스템에서 자동 추출되어 발송됩니다.
                                        </p>
                                    </div>
                                </div>
                            )}
                        </div>
                    </>
                )}
            </div>

            {/* 하단 고정 액션 푸터 */}
            <div className="shrink-0 bg-white border-t border-slate-200 px-4 py-2.5 flex flex-wrap items-center justify-between gap-2">
                <div className="text-xs text-slate-600">
                    발송 대상: <b className="text-slate-900">{selectedValidManufacturers.length}개사</b>
                    {previewData.length - selectedValidManufacturers.length > 0 && (
                        <span className="ml-1.5 text-amber-700">
                            (제외 {previewData.length - selectedValidManufacturers.length}개사)
                        </span>
                    )}
                </div>
                <div className="flex items-center gap-2">
                    <button
                        type="button"
                        onClick={onClose}
                        disabled={isSending}
                        className="px-3.5 py-1.5 rounded-lg border border-slate-300 bg-white text-slate-700 text-xs font-bold hover:bg-slate-50 disabled:opacity-50"
                    >
                        취소
                    </button>
                    {previewData.length > 0 && (
                        <button
                            type="button"
                            onClick={handleConfirmSend}
                            disabled={isSending || selectedValidManufacturers.length === 0}
                            className="px-4 py-1.5 rounded-lg bg-slate-900 text-white text-xs font-bold hover:bg-slate-800 disabled:opacity-40 flex items-center gap-1.5"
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
