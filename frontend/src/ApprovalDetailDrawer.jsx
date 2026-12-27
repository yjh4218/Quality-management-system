/**
 * @fileoverview 전자결재 문서 상세 조회 및 승인/반려/회수/추가결재자 지정 드로어
 * @description
 * - Props 계약: `{ documentId, onClose, onActionCompleted, showAlert, showConfirm }`
 *   - `documentId`: 조회할 결재 문서 ID (미지정 시 null 반환)
 *   - `onClose`: 드로어 닫기 콜백
 *   - `onActionCompleted`: 승인/반려/회수/결재선 추가 완료 후 부모 목록 동기화 콜백
 *   - `showAlert` / `showConfirm`: 전역 알림 및 확인 모달 콜백
 * - 부모 페이지와의 데이터 동기화 및 미저장 이탈 경고 흐름:
 *   - 마운트/documentId 변경 시 단건 상세 API를 재조회하며, 결재 액션 성공 시 `loadDetail()`로 내부 상태를 갱신하고 `onActionCompleted?.()`를 호출해 부모 목록과 동기화합니다.
 *   - 읽기 전용 문서 조회 + 모달 기반 의견 입력 구조이므로 별도의 미저장 이탈 경고는 두지 않고, 회수 등 비가역 액션만 `showConfirm`으로 확인합니다.
 * - 스타일링: Tailwind CSS 미사용 (`index.css`의 `.drawer-overlay`, `.drawer` 클래스 및 인라인 `style` 전용)
 * @api
 * - `fetchApprovalDocumentDetail(documentId)`: 결재 문서 상세 및 결재선/이력 조회
 * - `approveApprovalDocument(documentId, comment)`: 결재 승인 처리
 * - `rejectApprovalDocument(documentId, comment)`: 결재 반려 처리
 * - `recallApprovalDocument(documentId)`: 상신 문서 회수 처리
 * - `addAdhocApprover(documentId, userId, stepType)`: 진행 중 문서에 추가 결재자/참조자 편입
 * - `fetchCompanyUsersForApproval(kw, companyName)`: 동일 법인 내 추가 결재 대상 사용자 검색
 * - `getFileUrl(path)`: 생산감리 첨부 이미지 미리보기 URL 생성
 * @related
 * - `ApprovalBoxPage.jsx` / `ApprovalManagementPage.jsx` (결재함 목록 및 드로어 호출)
 * - `utils/approvalDeepLink.js` (`hasApprovalReference`, `openApprovalReferenceDocument` 원본 문서 딥링크 이동)
 * - `components/common/CommonLoadingView.jsx` (상세 로딩 뷰)
 */
import React, { useState, useEffect, useCallback } from 'react';
import CommonLoadingView from './components/common/CommonLoadingView';
import {
    fetchApprovalDocumentDetail,
    approveApprovalDocument,
    rejectApprovalDocument,
    recallApprovalDocument,
    addAdhocApprover,
    fetchCompanyUsersForApproval,
    getFileUrl
} from './api';
import { hasApprovalReference, openApprovalReferenceDocument } from './utils/approvalDeepLink';

const ApprovalDetailDrawer = ({ documentId, onClose, onActionCompleted, showAlert, showConfirm }) => {
// 결재 문서 상세 데이터 및 로딩 상태
    const [detail, setDetail] = useState(null);
    const [loading, setLoading] = useState(true);

    // 승인/반려 의견 입력 모달 상태 및 Ad-hoc 결재자 추가 모달/검색 상태
    const [commentModal, setCommentModal] = useState({ open: false, type: 'APPROVE', comment: '' });
    const [adhocModal, setAdhocModal] = useState(false);
    const [adhocForm, setAdhocForm] = useState({ userId: '', stepType: 'APPROVAL' });
    const [userSearchText, setUserSearchText] = useState('');
    const [companyUsers, setCompanyUsers] = useState([]);

    /**
     * 결재 문서 상세 정보 조회
     */
    const loadDetail = useCallback(async () => {
        // 1. documentId 유효성 확인
        if (!documentId) return;
        try {
            // 2. 로딩 활성화 후 상세 API 호출 및 상태 반영
            setLoading(true);
            const res = await fetchApprovalDocumentDetail(documentId);
            setDetail(res.data);
        } catch (err) {
            // 3. 조회 실패 시 알림 후 드로어 닫기
            showAlert?.("결재 문서 상세 정보를 불러오지 못했습니다.");
            onClose();
        } finally {
            // 4. 로딩 상태 해제
            setLoading(false);
        }
    }, [documentId, onClose, showAlert]);

    // documentId 변경 시 결재 문서 상세 재조회
    useEffect(() => {
        loadDetail();
    }, [loadDetail]);

    // 회사 사용자 검색 (Ad-hoc 용)
    const searchUsers = useCallback(async (kw) => {
        if (!detail?.submittedByCompanyName) return;
        try {
            const res = await fetchCompanyUsersForApproval(kw, detail.submittedByCompanyName);
            setCompanyUsers(res.data || []);
        } catch (err) {
            console.error("Failed to search users", err);
        }
    }, [detail]);

    // Ad-hoc 추가 모달 열림 또는 검색어 변경 시 대상자 목록 재조회
    useEffect(() => {
        if (adhocModal) {
            searchUsers(userSearchText);
        }
    }, [adhocModal, userSearchText, searchUsers]);

    /**
     * 결재 승인 처리 핸들러
     */
    const handleApprove = async () => {
        try {
            // 1. 승인 API 호출 (선택적 의견 포함)
            await approveApprovalDocument(documentId, commentModal.comment);
            // 2. 완료 알림 및 의견 모달 초기화
            showAlert?.("결재가 승인되었습니다.");
            setCommentModal({ open: false, type: 'APPROVE', comment: '' });
            // 3. 상세 재조회 및 부모 목록 동기화
            loadDetail();
            onActionCompleted?.();
        } catch (err) {
            showAlert?.(err.response?.data?.message || "승인 처리에 실패했습니다.");
        }
    };

    /**
     * 결재 반려 처리 핸들러
     */
    const handleReject = async () => {
        // 1. 반려 사유 필수 입력 검증
        if (!commentModal.comment?.trim()) {
            showAlert?.("반려 사유를 필수로 입력해야 합니다.");
            return;
        }
        try {
            // 2. 반려 API 호출
            await rejectApprovalDocument(documentId, commentModal.comment);
            // 3. 완료 알림 및 의견 모달 초기화
            showAlert?.("결재가 반려되었습니다.");
            setCommentModal({ open: false, type: 'REJECT', comment: '' });
            // 4. 상세 재조회 및 부모 목록 동기화
            loadDetail();
            onActionCompleted?.();
        } catch (err) {
            showAlert?.(err.response?.data?.message || "반려 처리에 실패했습니다.");
        }
    };

    /**
     * 상신 결재 문서 회수 처리 핸들러
     */
    const handleRecall = () => {
        // 1. 사용자 확인 모달 표시
        showConfirm?.("상신한 결재 문서를 회수하시겠습니까?", async () => {
            try {
                // 2. 회수 API 호출 및 완료 알림
                await recallApprovalDocument(documentId);
                showAlert?.("결재 문서가 회수되었습니다.");
                // 3. 상세 재조회 및 부모 목록 동기화
                loadDetail();
                onActionCompleted?.();
            } catch (err) {
                showAlert?.(err.response?.data?.message || "회수 처리에 실패했습니다.");
            }
        });
    };

    /**
     * 진행 중 결재 문서에 추가 결재자/참조자 편입 핸들러
     */
    const handleAddAdhoc = async (e) => {
        // 1. 폼 기본 제출 방지 및 대상 사용자 선택 검증
        e.preventDefault();
        if (!adhocForm.userId) {
            showAlert?.("추가할 사용자를 선택해 주세요.");
            return;
        }
        try {
            // 2. Ad-hoc 결재자 추가 API 호출
            await addAdhocApprover(documentId, Number(adhocForm.userId), adhocForm.stepType);
            // 3. 성공 알림 및 모달/폼 초기화
            showAlert?.("결재선에 추가되었습니다.");
            setAdhocModal(false);
            setAdhocForm({ userId: '', stepType: 'APPROVAL' });
            // 4. 상세 재조회 및 부모 목록 동기화
            loadDetail();
            onActionCompleted?.();
        } catch (err) {
            showAlert?.(err.response?.data?.message || "결재자 추가에 실패했습니다.");
        }
    };

    if (!documentId) return null;

    const statusBadge = (status) => {
        const config = {
            'PENDING': { bg: '#e0f2fe', color: '#0369a1', text: '진행중' },
            'APPROVED': { bg: '#dcfce7', color: '#15803d', text: '승인완료' },
            'REJECTED': { bg: '#fee2e2', color: '#b91c1c', text: '반려됨' },
            'RECALLED': { bg: '#f1f5f9', color: '#64748b', text: '회수됨' }
        }[status] || { bg: '#f1f5f9', color: '#64748b', text: status };

        return (
            <span style={{ backgroundColor: config.bg, color: config.color, padding: '3px 10px', borderRadius: '12px', fontSize: '12px', fontWeight: 'bold' }}>
                {config.text}
            </span>
        );
    };

    const stepStatusBadge = (status) => {
        const config = {
            'PENDING': { bg: '#fef3c7', color: '#92400e', text: '대기' },
            'APPROVED': { bg: '#dcfce7', color: '#15803d', text: '승인' },
            'REJECTED': { bg: '#fee2e2', color: '#b91c1c', text: '반려' },
            'SKIPPED': { bg: '#f1f5f9', color: '#94a3b8', text: '취소' }
        }[status] || { bg: '#f1f5f9', color: '#64748b', text: status };

        return (
            <span style={{ backgroundColor: config.bg, color: config.color, padding: '2px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 'bold' }}>
                {config.text}
            </span>
        );
    };

    return (
        <div
            className="drawer-overlay"
            style={{ zIndex: 5500 }}
            onClick={(e) => e.target === e.currentTarget && onClose()}
        >
            <div className="drawer" onClick={(e) => e.stopPropagation()}>
            {/* Header */}
            <div style={{ padding: '20px 24px', borderBottom: '1px solid #e2e8f0', display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '6px' }}>
                        <span style={{ fontSize: '12px', fontWeight: 'bold', color: '#2563eb' }}>
                            [{detail?.docTypeName || '문서'}]
                        </span>
                        {detail && statusBadge(detail.status)}
                    </div>
                    <h2 style={{ fontSize: '18px', fontWeight: 'bold', color: '#0f172a', margin: 0 }}>
                        {detail?.title || '결재 문서 상세'}
                    </h2>
                    <div style={{ fontSize: '12px', color: '#64748b', marginTop: '6px' }}>
                        상신자: <b>{detail?.submittedByName}</b> ({detail?.submittedByDepartment || '부서미지정'}) · 상신일시: {detail?.submittedAt ? new Date(detail.submittedAt).toLocaleString() : '-'}
                    </div>
                </div>
                <button onClick={onClose} style={{ background: 'none', border: 'none', cursor: 'pointer', fontSize: '20px', color: '#94a3b8' }}>✕</button>
            </div>

            {/* Body */}
            <div style={{ flex: 1, overflowY: 'auto', padding: '20px 24px', display: 'flex', flexDirection: 'column', gap: '20px' }}>
                {loading ? (
                    <CommonLoadingView variant="inline" message="결재 상세 정보를 불러오는 중입니다..." minHeight="220px" />
                ) : detail && (
                    <>
                        {/* 결재선 타임라인 */}
                        <div>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                                <h3 style={{ fontSize: '14px', fontWeight: 'bold', color: '#1e293b', margin: 0 }}>
                                    📋 결재 진행 현황
                                </h3>
                                {detail.status === 'PENDING' && (
                                    <button
                                        onClick={() => {
                                            setUserSearchText('');
                                            setAdhocModal(true);
                                        }}
                                        style={{ padding: '4px 10px', fontSize: '11px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '4px', cursor: 'pointer', fontWeight: 'bold' }}
                                    >
                                        ➕ 결재자/참조 추가
                                    </button>
                                )}
                            </div>

                            <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                                {detail.steps?.map((st, idx) => (
                                    <div key={st.id || idx} style={{
                                        padding: '12px 14px', borderRadius: '8px', border: '1px solid #e2e8f0',
                                        backgroundColor: st.status === 'APPROVED' ? '#f0fdf4' : st.status === 'REJECTED' ? '#fef2f2' : '#ffffff'
                                    }}>
                                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                                            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                                <span style={{
                                                    fontSize: '11px', padding: '2px 6px', borderRadius: '4px', fontWeight: 'bold',
                                                    backgroundColor: st.stepType === 'REFERENCE' ? '#e2e8f0' : '#dbeafe',
                                                    color: st.stepType === 'REFERENCE' ? '#475569' : '#1e40af'
                                                }}>
                                                    {st.stepType === 'REFERENCE' ? '참조' : `${st.stepOrder}단계`}
                                                </span>
                                                <span style={{ fontWeight: 'bold', fontSize: '13px', color: '#0f172a' }}>
                                                    {st.assigneeUserName}
                                                </span>
                                                <span style={{ fontSize: '11px', color: '#64748b' }}>
                                                    ({st.assigneeDepartment || '-'} / {st.assigneePosition || '-'})
                                                </span>
                                                {st.isAdhoc && (
                                                    <span style={{ fontSize: '10px', color: '#ea580c', backgroundColor: '#fff7ed', padding: '1px 5px', borderRadius: '3px' }}>
                                                        추가결재
                                                    </span>
                                                )}
                                            </div>
                                            {stepStatusBadge(st.status)}
                                        </div>

                                        {st.comment && (
                                            <div style={{ marginTop: '8px', padding: '8px', backgroundColor: '#f8fafc', borderRadius: '4px', fontSize: '12px', color: '#334155', borderLeft: '3px solid #cbd5e1' }}>
                                                💬 {st.comment}
                                            </div>
                                        )}

                                        <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: '6px', fontSize: '11px', color: '#94a3b8' }}>
                                            <span>확인: {st.readAt ? new Date(st.readAt).toLocaleString() : '미확인'}</span>
                                            <span>처리: {st.processedAt ? new Date(st.processedAt).toLocaleString() : '-'}</span>
                                        </div>
                                    </div>
                                ))}
                            </div>
                        </div>

                        {/* 생산감리 첨부 사진 미리보기 (sourceMetadata) */}
                        {detail.sourceMetadata && (
                            <div style={{ padding: '12px 14px', borderRadius: '8px', border: '1px solid #cbd5e1', backgroundColor: '#f8fafc' }}>
                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                                    <span style={{ fontSize: '13px', fontWeight: 'bold', color: '#0f172a' }}>
                                        📸 생산감리 첨부 사진 미리보기 ({detail.sourceMetadata.itemCode || '-'})
                                    </span>
                                    {hasApprovalReference(detail) && (
                                        <button
                                            type="button"
                                            onClick={() => {
                                                onClose();
                                                openApprovalReferenceDocument(detail);
                                            }}
                                            style={{ padding: '4px 10px', fontSize: '11.5px', fontWeight: 'bold', color: '#1d4ed8', backgroundColor: '#eff6ff', border: '1px solid #93c5fd', borderRadius: '6px', cursor: 'pointer' }}
                                        >
                                            🔗 원본 문서 열기
                                        </button>
                                    )}
                                </div>
                                <div style={{ display: 'flex', gap: '8px', overflowX: 'auto', paddingBottom: '4px' }}>
                                    {[
                                        ...(String(detail.sourceMetadata.containerImages || '').split(',').filter(Boolean)),
                                        ...(String(detail.sourceMetadata.boxImages || '').split(',').filter(Boolean)),
                                        ...(String(detail.sourceMetadata.inboxImages || '').split(',').filter(Boolean)),
                                        ...(String(detail.sourceMetadata.outboxImages || '').split(',').filter(Boolean)),
                                        ...(String(detail.sourceMetadata.palletImages || '').split(',').filter(Boolean)),
                                        ...(String(detail.sourceMetadata.loadImages || '').split(',').filter(Boolean))
                                    ].slice(0, 8).map((imgPath, i) => (
                                        <a key={i} href={getFileUrl(imgPath.trim())} target="_blank" rel="noreferrer" style={{ flexShrink: 0 }}>
                                            <img
                                                src={getFileUrl(imgPath.trim())}
                                                alt={`생산감리 사진 ${i + 1}`}
                                                style={{ width: '72px', height: '72px', objectFit: 'cover', borderRadius: '6px', border: '1px solid #cbd5e1' }}
                                            />
                                        </a>
                                    ))}
                                </div>
                            </div>
                        )}

                        {/* 결재 이력 감사 로그 (Audit Trail) */}
                        <div>
                            <h3 style={{ fontSize: '14px', fontWeight: 'bold', color: '#1e293b', marginBottom: '10px' }}>
                                📜 결재 이력 (감사 추적)
                            </h3>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', maxHeight: '180px', overflowY: 'auto' }}>
                                {detail.historyLogs?.map((log) => (
                                    <div key={log.id} style={{ fontSize: '12px', padding: '8px 12px', backgroundColor: '#f8fafc', borderRadius: '6px', border: '1px solid #e2e8f0' }}>
                                        <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                                            <span style={{ fontWeight: 'bold', color: '#0f172a' }}>
                                                {log.actorUserName} [{log.action === 'PREVIOUS_LINE' ? '이전 결재선' : log.action}]
                                            </span>
                                            <span style={{ color: '#94a3b8', fontSize: '11px' }}>
                                                {log.createdAt ? new Date(log.createdAt).toLocaleString() : ''}
                                            </span>
                                        </div>
                                        {log.detailJson && (
                                            <div style={{ color: '#475569', marginTop: '4px' }}>{log.detailJson}</div>
                                        )}
                                    </div>
                                ))}
                            </div>
                        </div>
                    </>
                )}
            </div>

            {/* Footer 액션 바 */}
            <div style={{ padding: '16px 24px', borderTop: '1px solid #e2e8f0', backgroundColor: '#f8fafc', display: 'flex', justifyContent: 'flex-end', gap: '10px', flexWrap: 'wrap' }}>
                {hasApprovalReference(detail) && (
                    <button
                        type="button"
                        onClick={() => {
                            onClose();
                            openApprovalReferenceDocument(detail);
                        }}
                        style={{ padding: '10px 16px', backgroundColor: '#eff6ff', color: '#1d4ed8', border: '1px solid #93c5fd', borderRadius: '6px', fontWeight: 'bold', fontSize: '13px', cursor: 'pointer', marginRight: 'auto' }}
                    >
                        🔗 원본 문서 열기
                    </button>
                )}
                {detail?.canRecall && (
                    <button
                        onClick={handleRecall}
                        style={{ padding: '10px 16px', backgroundColor: '#64748b', color: '#fff', border: 'none', borderRadius: '6px', fontWeight: 'bold', fontSize: '13px', cursor: 'pointer' }}
                    >
                        ↩️ 결재 회수
                    </button>
                )}
                {detail?.canReject && (
                    <button
                        onClick={() => setCommentModal({ open: true, type: 'REJECT', comment: '' })}
                        style={{ padding: '10px 18px', backgroundColor: '#ef4444', color: '#fff', border: 'none', borderRadius: '6px', fontWeight: 'bold', fontSize: '13px', cursor: 'pointer' }}
                    >
                        🚫 반려하기
                    </button>
                )}
                {detail?.canApprove && (
                    <button
                        onClick={() => setCommentModal({ open: true, type: 'APPROVE', comment: '' })}
                        style={{ padding: '10px 24px', backgroundColor: '#16a34a', color: '#fff', border: 'none', borderRadius: '6px', fontWeight: 'bold', fontSize: '13px', cursor: 'pointer' }}
                    >
                        ✅ 승인하기
                    </button>
                )}
                <button
                    onClick={onClose}
                    style={{ padding: '10px 18px', backgroundColor: '#e2e8f0', color: '#334155', border: 'none', borderRadius: '6px', fontSize: '13px', cursor: 'pointer' }}
                >
                    닫기
                </button>
            </div>

            {/* 승인/반려 의견 모달 */}
            {commentModal.open && (
                <div style={{ position: 'fixed', top: 0, left: 0, right: 0, bottom: 0, backgroundColor: 'rgba(0,0,0,0.5)', display: 'flex', justifyContent: 'center', alignItems: 'center', zIndex: 1300 }}>
                    <div style={{ backgroundColor: '#fff', borderRadius: '10px', width: '400px', padding: '24px', boxShadow: '0 20px 25px -5px rgba(0,0,0,0.2)' }}>
                        <h3 style={{ fontSize: '16px', fontWeight: 'bold', marginBottom: '12px', color: commentModal.type === 'REJECT' ? '#b91c1c' : '#15803d' }}>
                            {commentModal.type === 'REJECT' ? '결재 반려' : '결재 승인'}
                        </h3>
                        <p style={{ fontSize: '12px', color: '#64748b', marginBottom: '12px' }}>
                            {commentModal.type === 'REJECT' ? '반려 사유를 필수로 입력해 주십시오.' : '승인 의견을 입력해 주십시오 (선택사항).'}
                        </p>
                        <textarea
                            value={commentModal.comment}
                            onChange={(e) => setCommentModal({ ...commentModal, comment: e.target.value })}
                            rows={4}
                            placeholder={commentModal.type === 'REJECT' ? '반려 사유 입력...' : '승인 의견 입력 (선택)...'}
                            style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', resize: 'vertical' }}
                            required={commentModal.type === 'REJECT'}
                        />
                        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '16px' }}>
                            <button
                                type="button"
                                onClick={() => setCommentModal({ open: false, type: 'APPROVE', comment: '' })}
                                style={{ padding: '8px 16px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', cursor: 'pointer' }}
                            >
                                취소
                            </button>
                            <button
                                type="button"
                                onClick={commentModal.type === 'REJECT' ? handleReject : handleApprove}
                                style={{
                                    padding: '8px 18px', color: '#fff', border: 'none', borderRadius: '6px', fontSize: '13px', fontWeight: 'bold', cursor: 'pointer',
                                    backgroundColor: commentModal.type === 'REJECT' ? '#ef4444' : '#16a34a'
                                }}
                            >
                                {commentModal.type === 'REJECT' ? '반려 확정' : '승인 확정'}
                            </button>
                        </div>
                    </div>
                </div>
            )}

            {/* Ad-hoc 결재자 추가 모달 */}
            {adhocModal && (
                <div style={{ position: 'fixed', top: 0, left: 0, right: 0, bottom: 0, backgroundColor: 'rgba(0,0,0,0.5)', display: 'flex', justifyContent: 'center', alignItems: 'center', zIndex: 1300 }}>
                    <div style={{ backgroundColor: '#fff', borderRadius: '10px', width: '420px', padding: '24px', boxShadow: '0 20px 25px -5px rgba(0,0,0,0.2)' }}>
                        <h3 style={{ fontSize: '16px', fontWeight: 'bold', marginBottom: '12px', color: '#0f172a' }}>
                            결재자 / 참조자 추가
                        </h3>
                        <form onSubmit={handleAddAdhoc} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>구분</label>
                                <select
                                    value={adhocForm.stepType}
                                    onChange={(e) => setAdhocForm({ ...adhocForm, stepType: e.target.value })}
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                >
                                    <option value="APPROVAL">추가 결재자 (마지막 단계로 추가)</option>
                                    <option value="REFERENCE">추가 참조자 (참조 목록에 추가)</option>
                                </select>
                            </div>
                            <div>
                                <label style={{ display: 'block', fontSize: '12px', fontWeight: 'bold', color: '#475569', marginBottom: '4px' }}>
                                    사용자 검색 ({detail?.submittedByCompanyName})
                                </label>
                                <input
                                    type="text"
                                    value={userSearchText}
                                    onChange={(e) => setUserSearchText(e.target.value)}
                                    placeholder="이름 또는 아이디..."
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', marginBottom: '8px' }}
                                />
                                <select
                                    value={adhocForm.userId}
                                    onChange={(e) => setAdhocForm({ ...adhocForm, userId: e.target.value })}
                                    style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px' }}
                                    required
                                >
                                    <option value="">-- 사용자를 선택해 주세요 --</option>
                                    {companyUsers.map(u => (
                                        <option key={u.id} value={u.id}>
                                            {u.name} ({u.username}) - {u.department || '부서미지정'}
                                        </option>
                                    ))}
                                </select>
                            </div>
                            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '12px' }}>
                                <button
                                    type="button"
                                    onClick={() => setAdhocModal(false)}
                                    style={{ padding: '8px 16px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', cursor: 'pointer' }}
                                >
                                    취소
                                </button>
                                <button
                                    type="submit"
                                    style={{ padding: '8px 16px', backgroundColor: '#2563eb', color: '#fff', border: 'none', borderRadius: '6px', fontSize: '13px', fontWeight: 'bold', cursor: 'pointer' }}
                                >
                                    추가하기
                                </button>
                            </div>
                        </form>
                    </div>
                </div>
            )}
            </div>
        </div>
    );
};

export default ApprovalDetailDrawer;
