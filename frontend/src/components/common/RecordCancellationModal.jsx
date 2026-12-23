import { useCallback, useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { toast } from 'react-toastify';

const STATUS_LABEL = {
    PENDING: { label: '승인 대기', color: '#b45309', bg: '#fef3c7' },
    APPROVED: { label: '취소 승인', color: '#475569', bg: '#e2e8f0' },
    REJECTED: { label: '반려', color: '#b91c1c', bg: '#fee2e2' },
    ITEM_CANCELLED: { label: '조치 항목 취소', color: '#6b21a8', bg: '#f3e8ff' }
};

const formatTime = (value) => (value ? value.replace('T', ' ').substring(0, 16) : '-');

const inputStyle = { width: '100%', padding: '10px', borderRadius: '8px', border: '1px solid #cbd5e1', fontSize: '13px', boxSizing: 'border-box' };
const outlineButton = { padding: '10px 18px', backgroundColor: '#ffffff', color: '#475569', border: '1px solid #cbd5e1', borderRadius: '8px', fontWeight: 600, fontSize: '13px', cursor: 'pointer' };
const primaryButton = { padding: '10px 18px', backgroundColor: '#b91c1c', color: '#ffffff', border: 'none', borderRadius: '8px', fontWeight: 700, fontSize: '13px', cursor: 'pointer' };

/**
 * NCR·CAPA 취소 요청, 승인·반려, 이력 모달.
 * 직무 분리와 권한은 서버가 판정하며, 거부 사유를 그대로 알림으로 보여 준다.
 */
export default function RecordCancellationModal({ title, recordId, closed, currentUsername, createdBy, items, api, onClose, onChanged }) {
    const [history, setHistory] = useState([]);
    const [reason, setReason] = useState('');
    const [comments, setComments] = useState({}); // 요청 id 별 의견
    const [busy, setBusy] = useState(false);

    const load = useCallback(async () => {
        try {
            setHistory(await api.history(recordId));
        } catch (err) {
            toast.error(err.response?.data?.message || '취소 이력을 불러오지 못했습니다.');
        }
    }, [api, recordId]);

    useEffect(() => { load(); }, [load]);

    const pendings = history.filter((h) => h.status === 'PENDING');
    const isAuthor = createdBy && createdBy === currentUsername;
    const itemLabel = (itemId) => {
        const item = (items || []).find((i) => i.id === itemId);
        return `조치과제 ${item?.title || item?.description || `#${itemId}`}`;
    };

    const run = async (action, message) => {
        setBusy(true);
        try {
            await action();
            toast.success(message);
            setReason('');
            setComments({});
            await load();
            onChanged();
        } catch (err) {
            toast.error(err.response?.data?.message || '처리에 실패했습니다.');
        } finally {
            setBusy(false);
        }
    };

    const submitRequest = () => {
        if (!reason.trim()) return toast.warning('취소 사유를 입력하세요.');
        return run(() => api.request(recordId, reason.trim()), '취소 요청을 등록했습니다. 다른 담당자의 승인이 필요합니다.');
    };

    const commentOf = (requestId) => (comments[requestId] || '').trim();

    const submitReject = (requestId) => {
        if (!commentOf(requestId)) return toast.warning('반려 의견을 입력하세요.');
        return run(() => api.reject(recordId, requestId, commentOf(requestId)), '취소 요청을 반려했습니다.');
    };

    return createPortal(
        <div className="modal-overlay" style={{ zIndex: 5200 }}>
            <div role="dialog" aria-label={title} style={{ width: '96vw', maxWidth: '1680px', height: '92vh', maxHeight: '94vh', backgroundColor: '#ffffff', borderRadius: '12px', display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
                <div style={{ padding: '16px 24px', borderBottom: '1px solid #e2e8f0', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <h2 style={{ margin: 0, fontSize: '17px', color: '#0f172a' }}>{title}</h2>
                    <button type="button" onClick={onClose} aria-label="닫기" style={{ background: 'none', border: 'none', fontSize: '20px', cursor: 'pointer', color: '#64748b' }}>✕</button>
                </div>

                <div style={{ flex: 1, overflowY: 'auto', padding: '20px 24px', display: 'flex', flexDirection: 'column', gap: '18px' }}>
                    <div style={{ fontSize: '12px', color: '#475569', backgroundColor: '#f8fafc', border: '1px solid #e2e8f0', borderRadius: '8px', padding: '12px' }}>
                        기록은 삭제되지 않고 취소 상태로 보존됩니다. 요청자와 작성자는 승인할 수 없으며, 승인·반려는 요청자 부서의 파트장·팀장·본부장이 합니다.
                    </div>

                    {!closed && pendings.length === 0 && (
                        <div>
                            <label style={{ display: 'block', fontWeight: 700, fontSize: '13px', marginBottom: '6px' }}>취소 사유 *</label>
                            <textarea rows={3} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} style={inputStyle} placeholder="예: 동일 LOT 중복 접수" />
                        </div>
                    )}

                    {!closed && pendings.map((pending) => {
                        const isRequester = pending.requestedBy === currentUsername;
                        const blocked = isRequester || isAuthor;
                        return (
                            <div key={pending.id} style={{ border: '1px solid #fcd34d', backgroundColor: '#fffbeb', borderRadius: '8px', padding: '14px' }}>
                                <div style={{ fontWeight: 700, fontSize: '13px' }}>
                                    {pending.itemId ? itemLabel(pending.itemId) : '전체 취소'} · 승인 대기 중: {pending.requestedBy} ({formatTime(pending.requestedAt)})
                                </div>
                                <div style={{ fontSize: '13px', margin: '6px 0 10px' }}>{pending.reason}</div>
                                {blocked && (
                                    <div style={{ fontSize: '12px', color: '#b91c1c', marginBottom: '8px' }}>
                                        {isRequester ? '요청자 본인은 승인할 수 없습니다. 반려하면 요청이 철회됩니다.' : '작성자 본인은 승인할 수 없습니다.'}
                                    </div>
                                )}
                                <label style={{ display: 'block', fontWeight: 700, fontSize: '13px', marginBottom: '6px' }}>승인·반려 의견 (반려 시 필수)</label>
                                <textarea rows={2} maxLength={1000} value={comments[pending.id] || ''} onChange={(e) => setComments((prev) => ({ ...prev, [pending.id]: e.target.value }))} style={inputStyle} />
                                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '8px' }}>
                                    <button type="button" disabled={busy} onClick={() => submitReject(pending.id)} style={outlineButton}>반려</button>
                                    <button type="button" disabled={busy || blocked}
                                        onClick={() => run(() => api.approve(recordId, pending.id, commentOf(pending.id)), '취소를 승인했습니다.')}
                                        style={{ ...primaryButton, opacity: blocked ? 0.5 : 1 }}>취소 승인</button>
                                </div>
                            </div>
                        );
                    })}

                    <div>
                        <div style={{ fontWeight: 700, fontSize: '13px', marginBottom: '8px' }}>이력 ({history.length})</div>
                        {history.length === 0 && <div style={{ fontSize: '13px', color: '#94a3b8' }}>이력이 없습니다.</div>}
                        {history.map((h) => {
                            const status = STATUS_LABEL[h.status] || { label: h.status, color: '#475569', bg: '#f1f5f9' };
                            return (
                                <div key={h.id} style={{ border: '1px solid #e2e8f0', borderRadius: '8px', padding: '12px', marginBottom: '8px', fontSize: '13px' }}>
                                    <span style={{ padding: '2px 8px', borderRadius: '4px', fontSize: '11px', fontWeight: 700, color: status.color, backgroundColor: status.bg }}>{status.label}</span>
                                    {h.itemId && <span style={{ marginLeft: '8px', fontWeight: 700 }}>{itemLabel(h.itemId)}</span>}
                                    <span style={{ marginLeft: '8px', color: '#64748b' }}>
                                        {h.status === 'ITEM_CANCELLED' ? '처리' : '요청'} {h.requestedBy} {formatTime(h.requestedAt)}
                                        {h.decidedBy && ` · 결정 ${h.decidedBy} ${formatTime(h.decidedAt)}`}
                                    </span>
                                    <div style={{ marginTop: '6px' }}>사유: {h.reason}</div>
                                    {h.decisionComment && <div style={{ color: '#475569' }}>의견: {h.decisionComment}</div>}
                                </div>
                            );
                        })}
                    </div>
                </div>

                <div style={{ padding: '14px 24px', borderTop: '1px solid #e2e8f0', display: 'flex', justifyContent: 'space-between', backgroundColor: '#f8fafc' }}>
                    <button type="button" onClick={onClose} style={outlineButton}>닫기</button>
                    <div style={{ display: 'flex', gap: '8px' }}>
                        {!closed && pendings.length === 0 && <button type="button" disabled={busy} onClick={submitRequest} style={primaryButton}>취소 요청</button>}
                    </div>
                </div>
            </div>
        </div>,
        document.body
    );
}
