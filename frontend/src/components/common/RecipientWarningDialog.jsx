import React, { useEffect, useState } from 'react';
import { setRecipientDialog } from '../../utils/recipientConfirm';

const buttonStyle = { padding: '10px 20px', borderRadius: '8px', fontWeight: 700, fontSize: '13px', cursor: 'pointer' };

/** 등록 담당자가 아닌 주소로 보낼 때의 경고창. 앱에 한 번만 둔다. */
const RecipientWarningDialog = () => {
    const [request, setRequest] = useState(null);
    const [reason, setReason] = useState('');

    useEffect(() => {
        setRecipientDialog((emails) => new Promise((resolve) => {
            setReason('');
            setRequest({ emails, resolve });
        }));
        return () => setRecipientDialog(null);
    }, []);

    if (!request) return null;

    const close = (value) => {
        request.resolve(value);
        setRequest(null);
    };
    const ready = reason.trim().length > 0;

    return (
        <div role="alertdialog" aria-modal="true" aria-label="수신자 확인"
            style={{ position: 'fixed', inset: 0, zIndex: 20000, background: 'rgba(15,23,42,0.55)', display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '16px' }}>
            <div style={{ background: '#fff', borderRadius: '12px', width: '460px', maxWidth: '100%', maxHeight: '90vh', overflowY: 'auto', padding: '22px', boxSizing: 'border-box' }}>
                <h3 style={{ margin: '0 0 8px', fontSize: '16px', color: '#c2410c' }}>⚠️ 등록된 담당자가 아닙니다</h3>
                <ul style={{ margin: '0 0 14px', padding: '10px 10px 10px 28px', background: '#fff7ed', border: '1px solid #fdba74', borderRadius: '8px', fontSize: '13px', color: '#9a3412', wordBreak: 'break-all' }}>
                    {request.emails.map((email) => <li key={email}>{email}</li>)}
                </ul>
                <label style={{ display: 'block', fontSize: '12.5px', fontWeight: 700, marginBottom: '6px' }}>
                    발송 사유 (필수)
                    <textarea value={reason} onChange={(e) => setReason(e.target.value)} rows={3} maxLength={500}
                        style={{ display: 'block', width: '100%', boxSizing: 'border-box', marginTop: '6px', padding: '8px', borderRadius: '8px', border: '1px solid #cbd5e1', fontSize: '13px', fontWeight: 400, resize: 'vertical' }} />
                </label>
                <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: '14px' }}>
                    <button type="button" onClick={() => close(null)} style={{ ...buttonStyle, background: '#fff', border: '1px solid #cbd5e1', color: '#334155' }}>취소</button>
                    <button type="button" disabled={!ready} onClick={() => close(reason.trim())}
                        style={{ ...buttonStyle, background: '#ea580c', border: 'none', color: '#fff', opacity: ready ? 1 : 0.5 }}>확인 후 발송</button>
                </div>
            </div>
        </div>
    );
};

export default RecipientWarningDialog;
