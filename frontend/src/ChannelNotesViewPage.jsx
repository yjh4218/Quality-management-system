/**
 * @fileoverview 채널별 특이사항 조회(읽기 전용) — 제조사 계정용
 * @api GET /api/sales-channels/names, GET /api/sales-channels/{id}/special-notes
 */
import React, { useEffect, useState } from 'react';
import api, { getFileUrl } from './api';

const card = { border: '1px solid #e2e8f0', borderRadius: '10px', padding: '14px 16px', background: '#fff' };

const ChannelNotesViewPage = () => {
    const [channels, setChannels] = useState([]);
    const [channelId, setChannelId] = useState('');
    const [data, setData] = useState(null);
    const [error, setError] = useState('');

    useEffect(() => {
        api.get('/api/sales-channels/names')
            .then((res) => setChannels(res.data || []))
            .catch(() => setError('채널 목록을 불러오지 못했습니다.'));
    }, []);

    useEffect(() => {
        setData(null);
        if (!channelId) return undefined;
        let stale = false;
        setError('');
        api.get(`/api/sales-channels/${channelId}/special-notes`)
            .then((res) => { if (!stale) setData(res.data); })
            .catch(() => { if (!stale) setError('특이사항을 불러오지 못했습니다.'); });
        return () => { stale = true; };
    }, [channelId]);

    const notes = (data?.notes || []).filter((n) => n.noteContent || n.fileUrl || n.expiryOption);

    return (
        <div style={{ padding: '20px', maxWidth: '900px' }}>
            <h2 style={{ marginTop: 0 }}>📌 채널별 특이사항</h2>
            <label style={{ display: 'block', marginBottom: '16px' }}>
                유통 채널{' '}
                <select value={channelId} onChange={(e) => setChannelId(e.target.value)} style={{ padding: '8px 12px', minWidth: '240px' }}>
                    <option value="">채널을 선택하세요</option>
                    {channels.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
            </label>
            {error && <p role="alert" style={{ color: '#b91c1c' }}>{error}</p>}
            {data && !data.legacySpecialNotes && notes.length === 0 && <p>등록된 특이사항이 없습니다.</p>}
            <div style={{ display: 'grid', gap: '10px' }}>
                {data?.legacySpecialNotes && (
                    <section style={card}>
                        <strong>기본 특이사항</strong>
                        <div style={{ whiteSpace: 'pre-wrap', marginTop: '6px' }}>{data.legacySpecialNotes}</div>
                    </section>
                )}
                {notes.map((n) => (
                    <section key={n.categoryId} style={card}>
                        <strong>{n.categoryLabel}</strong>
                        {n.noteContent && <div style={{ whiteSpace: 'pre-wrap', marginTop: '6px' }}>{n.noteContent}</div>}
                        {n.expiryOption && (
                            <div style={{ marginTop: '6px', color: '#475569' }}>
                                사용기한 표시: {n.customExpiryFormat || n.expiryOption}
                            </div>
                        )}
                        {n.fileUrl && (
                            <a href={getFileUrl(n.fileUrl)} target="_blank" rel="noopener noreferrer" style={{ display: 'inline-block', marginTop: '6px' }}>
                                첨부 파일 보기
                            </a>
                        )}
                    </section>
                ))}
            </div>
        </div>
    );
};

export default ChannelNotesViewPage;
