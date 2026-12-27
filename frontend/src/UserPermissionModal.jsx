import React, { useEffect, useState } from 'react';
import { toast } from 'react-toastify';
import { getUserPermissions, saveUserPermissions } from './api';
import { MENU_REGISTRY } from './config/menuRegistry';
import { FUNCTIONAL_PERMISSIONS } from './RoleManagementPage';

const ACTIONS = [
    ['VIEW', '조회'], ['CREATE', '등록'], ['EDIT', '수정'], ['DELETE', '삭제'],
    ['APPROVE', '승인'], ['SEND_MAIL', '메일 발송'], ['EXPORT', '내보내기'], ['SIGN', '전자서명']
];
const FEATURE = 'MANAGE';
const border = '1px solid #e2e8f0';
const cellStyle = /** @type {import('react').CSSProperties} */ ({ border, padding: '6px', textAlign: 'center', fontSize: '12px' });

const parse = (value, fallback) => {
    try {
        return value ? JSON.parse(value) : fallback;
    } catch {
        return fallback;
    }
};

/** 계정별 권한: 칸마다 역할 기본 / 추가 / 차단을 고른다. */
const UserPermissionModal = ({ user, onClose }) => {
    const [data, setData] = useState(null);
    const [effects, setEffects] = useState({});
    const [reason, setReason] = useState('');
    const [saving, setSaving] = useState(false);

    const load = (value) => {
        setData(value);
        setEffects(Object.fromEntries(value.items.map(i => [`${i.menuKey}:${i.action}`, i.effect])));
        setReason('');
    };

    useEffect(() => {
        getUserPermissions(user.id).then(res => load(res.data)).catch(() => onClose());
        // onClose 는 부모가 그릴 때마다 새로 생겨 넣으면 고르던 값이 지워진다
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [user.id]);

    if (!data) return null;

    const roleMenus = parse(data.roleMenus, {});
    const rolePerms = parse(data.rolePermissions, []);
    const saved = Object.fromEntries(data.items.map(i => [`${i.menuKey}:${i.action}`, i]));
    const changedKeys = [...new Set([...Object.keys(saved), ...Object.keys(effects)])]
        .filter(key => (saved[key]?.effect || '') !== (effects[key] || ''));

    const allowed = (menu, action) => {
        if (effects[`${menu}:VIEW`] === 'DENY' || effects[`${menu}:${action}`] === 'DENY') return false;
        if (action === 'CREATE' && effects[`${menu}:EDIT`] === 'DENY') return false;
        if (effects[`${menu}:${action}`] === 'ALLOW') return true;
        if (action === 'CREATE' && effects[`${menu}:EDIT`] === 'ALLOW') return true;
        if (action === FEATURE) return rolePerms.includes(menu);
        const actions = roleMenus[menu] || [];
        return actions.includes(action) || (action === 'CREATE' && actions.includes('EDIT'));
    };

    const save = async () => {
        if (!reason.trim()) {
            toast.warn('변경 사유를 입력해 주세요.');
            return;
        }
        const items = Object.entries(effects).filter(([, effect]) => effect).map(([key, effect]) => {
            const [menuKey, action] = key.split(':');
            return { menuKey, action, effect, reason: saved[key]?.effect === effect ? saved[key].reason : reason.trim() };
        });
        setSaving(true);
        try {
            const res = await saveUserPermissions(user.id, items, reason.trim());
            load(res.data);
            toast.success('저장했습니다.');
        } finally {
            setSaving(false);
        }
    };

    const label = (menu) => MENU_REGISTRY.find(m => m.key === menu)?.label || data.screenLabels?.[menu] || menu;

    const selector = (menu, action) => {
        const key = `${menu}:${action}`;
        const blocked = data.manufacturer && !data.makerAllowable.includes(key);
        const menus = data.shared[key] || [];
        const stillOpen = allowed(menu, action) ? [] : menus.filter(other => allowed(other, action));
        return (
            <div>
                <select aria-label={key} disabled={!data.editable} value={effects[key] || ''}
                    onChange={e => setEffects({ ...effects, [key]: e.target.value })}
                    style={{ fontSize: '12px', fontWeight: effects[key] ? 700 : 400 }}>
                    <option value="">역할 기본</option>
                    <option value="ALLOW" disabled={blocked}>{blocked ? '제조사 불가' : '추가'}</option>
                    <option value="DENY">차단</option>
                </select>
                <div style={{ color: allowed(menu, action) ? '#15803d' : '#94a3b8' }}>
                    {allowed(menu, action) ? '✔ 가능' : '✖ 불가'}
                </div>
                {data.screenOnly.includes(key) && <div style={{ color: '#64748b' }}>{key === 'PRODUCT_PACKAGING_VIEW:MANAGE' ? '화면 표시만' : '메뉴 표시'}</div>}
                {effects[key] === 'DENY' || effects[`${menu}:VIEW`] === 'DENY' ? stillOpen.length > 0 && (
                    <div style={{ color: '#b45309' }}>다음 권한으로도 열림: {stillOpen.map(label).join(', ')}</div>
                ) : null}
            </div>
        );
    };

    return (
        <div className="modal-overlay" style={{ zIndex: 9000 }}>
            <div style={{ width: '96vw', maxWidth: '1680px', height: '92vh', maxHeight: '94vh', background: '#fff', borderRadius: '8px', display: 'flex', flexDirection: 'column' }}>
                <div style={{ padding: '16px 24px', borderBottom: border }}>
                    <h3 style={{ margin: 0 }}>계정별 권한 — {user.name} ({user.username})</h3>
                    <div style={{ fontSize: '13px', color: '#64748b', marginTop: '4px' }}>
                        차단이 추가보다 먼저입니다. 조회를 차단하면 그 메뉴 전체가, 수정을 차단하면 등록도 닫힙니다.
                    </div>
                    {data.pendingApprovals > 0 && (
                        <div style={{ fontSize: '13px', color: '#b45309', marginTop: '4px' }}>
                            대기 중인 결재 {data.pendingApprovals}건이 있습니다. 승인에 필요한 칸을 차단하면 그 결재는 승인할 수 없습니다.
                        </div>
                    )}
                </div>
                <div style={{ flex: 1, overflow: 'auto', padding: '16px 24px' }}>
                    <table style={{ borderCollapse: 'collapse', width: '100%' }}>
                        <thead>
                            <tr>
                                <th style={cellStyle}>메뉴</th>
                                {ACTIONS.map(([key, label]) => <th key={key} style={cellStyle}>{label}</th>)}
                            </tr>
                        </thead>
                        <tbody>
                            {Object.entries(data.catalog).map(([menu, actions]) => (
                                <tr key={menu}>
                                    <td style={{ ...cellStyle, textAlign: 'left' }}>
                                        {label(menu)}
                                    </td>
                                    {ACTIONS.map(([action]) => (
                                        <td key={action} style={cellStyle}>{actions.includes(action) ? selector(menu, action)
                                            : action === 'CREATE' && actions.includes('EDIT') ? '수정에 포함'
                                            : MENU_REGISTRY.find(m => m.key === menu)?.adminOnly?.includes(action) ? '관리자 전용' : '-'}</td>
                                    ))}
                                </tr>
                            ))}
                        </tbody>
                    </table>
                    <h4>기능 권한</h4>
                    <table style={{ borderCollapse: 'collapse', width: '100%' }}>
                        <tbody>
                            {data.features.map(key => (
                                <tr key={key}>
                                    <td style={{ ...cellStyle, textAlign: 'left' }}>
                                        {FUNCTIONAL_PERMISSIONS.find(p => p.key === key)?.label || key}
                                    </td>
                                    <td style={{ ...cellStyle, width: '160px' }}>{selector(key, FEATURE)}</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                </div>
                <div style={{ padding: '12px 24px', borderTop: border, display: 'flex', gap: '12px', alignItems: 'center' }}>
                    <button type="button" onClick={onClose} style={{ padding: '8px 20px', background: '#fff', border: '1px solid #cbd5e1', borderRadius: '4px' }}>취소</button>
                    <button type="button" disabled={!data.editable} onClick={() => setEffects({})} style={{ padding: '8px 20px', background: '#fff', border: '1px solid #cbd5e1', borderRadius: '4px' }}>전체 되돌리기</button>
                    <input value={reason} maxLength={500} onChange={e => setReason(e.target.value)} placeholder="변경 사유 (필수)"
                        style={{ flex: 1, padding: '8px', border: '1px solid #cbd5e1', borderRadius: '4px' }} />
                    <span style={{ fontSize: '13px', color: '#64748b' }}>변경 {changedKeys.length}건</span>
                    <button type="button" disabled={!data.editable || saving || changedKeys.length === 0} onClick={save}
                        style={{ padding: '8px 28px', background: '#003366', color: '#fff', border: 'none', borderRadius: '4px', opacity: changedKeys.length === 0 ? 0.5 : 1 }}>저장</button>
                </div>
            </div>
        </div>
    );
};

export default UserPermissionModal;
