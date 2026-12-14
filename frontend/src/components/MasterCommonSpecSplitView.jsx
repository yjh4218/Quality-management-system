/**
 * @fileoverview 마스터 기준 스펙(전성분·단상자 규격)과 파생 품목 간 불일치(Drift) 비교 및 일괄 동기화 분할 뷰
 * @description
 * - Props 계약: `user`(Object, 로그인 사용자 객체 — `MENU_PRODUCTS_EDIT` 또는 관리자 동기화 권한 판별용)
 * - Portal / z-index 규칙: 해당 없음 (페이지 내 2단 분할 그리드 뷰로 인라인 렌더링, Portal/`z-index` 미사용)
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 순수 인라인 style 전용)
 * - 주요 기능: 좌측 마스터 그룹 목록 필터링(검색어/불일치만 보기), 우측 기준 스펙 대비 파생 품목 불일치 하이라이트 및 선택 항목 일괄 동기화를 제공합니다.
 * @api GET /api/products/master-common-specs (`getMasterCommonSpecs`), POST /api/products/master-common-specs/sync (`syncMasterCommonSpecs`)
 * @related ../api.jsx, ../usePermissions.js, ../hooks/useIsMobile.js, ./common/CommonLoadingView.jsx
 */
import React, { useState, useEffect, useMemo, useCallback } from 'react';
import CommonLoadingView from './common/CommonLoadingView';
import { toast } from 'react-toastify';
import { getMasterCommonSpecs, syncMasterCommonSpecs } from '../api';
import { usePermissions } from '../usePermissions';
import useIsMobile from '../hooks/useIsMobile';

/**
 * 마스터 기준 스펙과 파생 품목 간의 불일치(Drift)를 비교하고 일괄 동기화하는 Split View 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {Object} props.user 로그인 사용자 정보
 * @returns {JSX.Element} 2단 분할 비교/동기화 뷰
 */
const MasterCommonSpecSplitView = ({ user }) => {
    // 모바일(<=900px) 레이아웃 판별 및 마스터 스펙 일괄 동기화 권한 확인
    const isMobile = useIsMobile(900);
    const { isAdmin, hasPerm } = usePermissions(user);
    const canSync = isAdmin || hasPerm('MENU_PRODUCTS_EDIT');

    // 좌측 마스터 그룹 목록, 로딩, 검색어, 불일치(Drift) 필터, 선택된 마스터 코드 상태
    const [groups, setGroups] = useState([]);
    const [loading, setLoading] = useState(false);
    const [searchText, setSearchText] = useState('');
    const [onlyDrift, setOnlyDrift] = useState(false);
    const [selectedCode, setSelectedCode] = useState('');

    // 우측 파생 품목 체크박스 선택 ID, 동기화 항목 옵션(전성분/단상자 규격), 동기화 진행 상태
    const [selectedTargetIds, setSelectedTargetIds] = useState([]);
    const [syncIngredients, setSyncIngredients] = useState(true);
    const [syncBoxSpec, setSyncBoxSpec] = useState(true);
    const [syncing, setSyncing] = useState(false);

    /**
     * 서버에서 마스터 공통 스펙 그룹 목록을 조회하고 선택 코드를 유지하거나 첫 번째 항목으로 초기화합니다.
     * @returns {Promise<void>}
     */
    const loadGroups = useCallback(async () => {
        // 1. 로딩 상태 활성화
        setLoading(true);
        try {
            // 2. 마스터 공통 스펙 그룹 조회 API 호출 및 배열 정규화
            const res = await getMasterCommonSpecs();
            const list = Array.isArray(res.data) ? res.data : [];
            setGroups(list);
            // 3. 기존 선택 코드가 새 목록에 존재하면 유지하고, 없으면 첫 번째 마스터 코드를 기본 선택
            if (list.length > 0) {
                setSelectedCode((prev) =>
                    prev && list.some((g) => g.masterItemCode === prev) ? prev : list[0].masterItemCode
                );
            }
        } catch (err) {
            // 4. 조회 실패 시 에러 토스트 표시
            console.error('Failed to load master common specs', err);
            toast.error('마스터 공통 스펙 목록을 불러오지 못했습니다.');
        } finally {
            // 5. 로딩 상태 해제
            setLoading(false);
        }
    }, []);

    // 마운트 시 마스터 공통 스펙 그룹 목록 초기 로드
    useEffect(() => {
        loadGroups();
    }, [loadGroups]);

    // 검색어(코드/제품명/브랜드/제조사) 및 '불일치만 보기' 토글을 적용한 마스터 그룹 필터링 결과
    const filteredGroups = useMemo(() => {
        const kw = searchText.trim().toLowerCase();
        return groups.filter((g) => {
            if (onlyDrift && (g.totalDriftCount || 0) === 0) return false;
            if (!kw) return true;
            return (
                String(g.masterItemCode || '').toLowerCase().includes(kw) ||
                String(g.masterProductName || '').toLowerCase().includes(kw) ||
                String(g.brandName || '').toLowerCase().includes(kw) ||
                String(g.manufacturerName || '').toLowerCase().includes(kw)
            );
        });
    }, [groups, searchText, onlyDrift]);

    // 현재 선택된 마스터 그룹 (필터 결과에서 제외된 경우 첫 번째 필터 항목으로 폴백)
    const selectedGroup = useMemo(
        () => filteredGroups.find((g) => g.masterItemCode === selectedCode) || filteredGroups[0] || null,
        [filteredGroups, selectedCode]
    );

    // 선택된 마스터 그룹이 변경되면 불일치(hasDrift) 상태인 파생 품목만 기본 체크 선택합니다.
    useEffect(() => {
        if (!selectedGroup) {
            setSelectedTargetIds([]);
            return;
        }
        const driftIds = (selectedGroup.derivedItems || [])
            .filter((d) => d.hasDrift)
            .map((d) => d.id);
        setSelectedTargetIds(driftIds);
    }, [selectedGroup]);

    /**
     * 개별 파생 품목의 동기화 대상 체크 상태를 토글합니다.
     * @param {number|string} id 파생 품목 ID
     */
    const toggleTarget = (id) => {
        setSelectedTargetIds((prev) =>
            prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
        );
    };

    /**
     * 현재 마스터 그룹에 연결된 모든 파생 품목을 일괄 선택하거나 해제합니다.
     * @param {boolean} checked 전체 선택 체크 여부
     */
    const handleSelectAllDerived = (checked) => {
        if (!selectedGroup) return;
        setSelectedTargetIds(checked ? (selectedGroup.derivedItems || []).map((d) => d.id) : []);
    };

    /**
     * 선택된 파생 품목들에 대해 마스터 기준 전성분/단상자 규격을 일괄 동기화합니다.
     * @returns {Promise<void>}
     */
    const handleSync = async () => {
        // 1. 기준 마스터 품목 ID 존재 여부 검증
        if (!selectedGroup?.masterProductId) {
            toast.warning('기준 마스터 품목이 등록되어 있어야 동기화할 수 있습니다.');
            return;
        }
        // 2. 동기화 대상 파생 품목 선택 여부 검증
        if (selectedTargetIds.length === 0) {
            toast.warning('동기화할 파생 품목을 1개 이상 선택해 주세요.');
            return;
        }
        // 3. 동기화 항목(전성분 또는 단상자 규격) 최소 1개 선택 여부 검증
        if (!syncIngredients && !syncBoxSpec) {
            toast.warning('동기화할 항목(전성분 또는 단상자 규격)을 선택해 주세요.');
            return;
        }

        // 4. 일괄 동기화 API 실행 후 그룹 목록 재조회
        setSyncing(true);
        try {
            const res = await syncMasterCommonSpecs({
                masterProductId: selectedGroup.masterProductId,
                targetProductIds: selectedTargetIds,
                syncIngredients,
                syncBoxSpec
            });
            toast.success(res.data?.message || `${selectedTargetIds.length}건 동기화 완료`);
            await loadGroups();
        } catch (err) {
            // 5. 오류 메시지 추출 및 토스트 알림
            const msg = err?.response?.data?.message || err?.response?.data || '동기화에 실패했습니다.';
            toast.error(typeof msg === 'string' ? msg : '동기화에 실패했습니다.');
        } finally {
            // 6. 동기화 진행 상태 해제
            setSyncing(false);
        }
    };

    return (
        <div
            style={{
                display: 'grid',
                gridTemplateColumns: isMobile ? '1fr' : '340px 1fr',
                gap: '16px',
                alignItems: 'start'
            }}
        >
            {/* 좌측: 마스터 기준 그룹 목록 */}
            <div style={{
                background: '#ffffff',
                borderRadius: '14px',
                border: '1px solid #e2e8f0',
                padding: '14px',
                display: 'flex',
                flexDirection: 'column',
                gap: '10px',
                maxHeight: isMobile ? '360px' : '72vh',
                overflow: 'hidden'
            }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span style={{ fontSize: '14px', fontWeight: 800, color: '#0f172a' }}>
                        🧬 마스터 그룹 ({filteredGroups.length})
                    </span>
                    <label style={{ display: 'flex', alignItems: 'center', gap: '5px', fontSize: '12px', fontWeight: 700, color: '#dc2626', cursor: 'pointer' }}>
                        <input
                            type="checkbox"
                            checked={onlyDrift}
                            onChange={(e) => setOnlyDrift(e.target.checked)}
                        />
                        불일치만
                    </label>
                </div>

                <input
                    type="text"
                    value={searchText}
                    onChange={(e) => setSearchText(e.target.value)}
                    placeholder="마스터 코드 / 제품명 / 브랜드 검색..."
                    style={{
                        width: '100%',
                        padding: '8px 10px',
                        borderRadius: '8px',
                        border: '1px solid #cbd5e1',
                        fontSize: '12.5px',
                        boxSizing: 'border-box'
                    }}
                />

                <div style={{ overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: '8px', paddingRight: '2px' }}>
                    {loading && groups.length === 0 ? (
                        <CommonLoadingView variant="inline" message="마스터 그룹을 불러오는 중입니다..." minHeight="160px" />
                    ) : filteredGroups.length === 0 ? (
                        <div style={{ textAlign: 'center', padding: '24px', color: '#94a3b8', fontSize: '13px' }}>조회된 마스터 그룹이 없습니다.</div>
                    ) : filteredGroups.map((g) => {
                        const isSelected = selectedGroup?.masterItemCode === g.masterItemCode;
                        const hasDrift = (g.totalDriftCount || 0) > 0;
                        return (
                            <div
                                key={g.masterItemCode}
                                onClick={() => setSelectedCode(g.masterItemCode)}
                                style={{
                                    padding: '10px 12px',
                                    borderRadius: '10px',
                                    border: isSelected ? '2px solid #2563eb' : '1px solid #e2e8f0',
                                    background: isSelected ? '#eff6ff' : '#f8fafc',
                                    cursor: 'pointer',
                                    transition: 'all 0.15s'
                                }}
                            >
                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '6px' }}>
                                    <span style={{ fontFamily: 'monospace', fontWeight: 800, fontSize: '12.5px', color: '#1e293b' }}>
                                        {g.masterItemCode}
                                    </span>
                                    {hasDrift ? (
                                        <span style={{
                                            padding: '2px 7px',
                                            borderRadius: '999px',
                                            fontSize: '11px',
                                            fontWeight: 800,
                                            background: '#fef2f2',
                                            color: '#dc2626',
                                            border: '1px solid #fca5a5'
                                        }}>
                                            불일치 {g.totalDriftCount}건
                                        </span>
                                    ) : (
                                        <span style={{
                                            padding: '2px 7px',
                                            borderRadius: '999px',
                                            fontSize: '11px',
                                            fontWeight: 700,
                                            background: '#ecfdf5',
                                            color: '#059669',
                                            border: '1px solid #a7f3d0'
                                        }}>
                                            일치
                                        </span>
                                    )}
                                </div>
                                <div style={{ fontSize: '13px', fontWeight: 700, color: '#0f172a', marginTop: '4px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                                    {g.masterProductName}
                                </div>
                                <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '11.5px', color: '#64748b', marginTop: '4px' }}>
                                    <span>{g.brandName} · {g.manufacturerName}</span>
                                    <span>파생 {g.derivedCount}개</span>
                                </div>
                            </div>
                        );
                    })}
                </div>
            </div>

            {/* 우측: 선택된 마스터 기준 스펙 & 파생 품목 비교/동기화 테이블 */}
            <div style={{
                background: '#ffffff',
                borderRadius: '14px',
                border: '1px solid #e2e8f0',
                padding: '18px',
                display: 'flex',
                flexDirection: 'column',
                gap: '16px',
                minWidth: 0
            }}>
                {!selectedGroup ? (
                    <div style={{ textAlign: 'center', padding: '48px', color: '#94a3b8' }}>
                        좌측에서 마스터 그룹을 선택해 주세요.
                    </div>
                ) : (
                    <>
                        {/* 마스터 기준 스펙 카드 */}
                        <div style={{
                            background: 'linear-gradient(135deg, #f8fafc 0%, #eff6ff 100%)',
                            border: '1px solid #bfdbfe',
                            borderRadius: '12px',
                            padding: '14px 16px'
                        }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px', marginBottom: '10px' }}>
                                <div>
                                    <span style={{ fontSize: '11px', fontWeight: 800, color: '#1d4ed8', background: '#dbeafe', padding: '2px 8px', borderRadius: '6px' }}>
                                        마스터 기준 스펙
                                    </span>
                                    <h3 style={{ margin: '6px 0 0 0', fontSize: '16px', fontWeight: 800, color: '#0f172a' }}>
                                        [{selectedGroup.masterItemCode}] {selectedGroup.masterProductName}
                                    </h3>
                                </div>
                                <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                                    {(selectedGroup.channelList || []).map((ch) => (
                                        <span key={ch} style={{ padding: '3px 8px', background: '#ffffff', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '11.5px', fontWeight: 600, color: '#334155' }}>
                                            {ch}
                                        </span>
                                    ))}
                                </div>
                            </div>

                            <div style={{ display: 'grid', gridTemplateColumns: isMobile ? '1fr' : '1fr 220px', gap: '12px' }}>
                                <div style={{ background: '#ffffff', padding: '10px 12px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                                    <div style={{ fontSize: '11.5px', fontWeight: 800, color: '#475569', marginBottom: '4px' }}>🧪 기준 전성분</div>
                                    <div style={{ fontSize: '12.5px', color: '#1e293b', maxHeight: '72px', overflowY: 'auto', lineHeight: 1.45 }}>
                                        {selectedGroup.masterIngredients || <span style={{ color: '#94a3b8' }}>(미입력)</span>}
                                    </div>
                                </div>
                                <div style={{ background: '#ffffff', padding: '10px 12px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                                    <div style={{ fontSize: '11.5px', fontWeight: 800, color: '#475569', marginBottom: '4px' }}>📦 기준 단상자 규격 (W×L×H)</div>
                                    <div style={{ fontSize: '16px', fontWeight: 900, color: '#0f172a', fontFamily: 'monospace' }}>
                                        {selectedGroup.masterBoxSpec || '-'}
                                    </div>
                                </div>
                            </div>
                        </div>

                        {/* 동기화 컨트롤 바 */}
                        <div style={{
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center',
                            flexWrap: 'wrap',
                            gap: '10px',
                            padding: '10px 12px',
                            background: '#f8fafc',
                            borderRadius: '10px',
                            border: '1px solid #e2e8f0'
                        }}>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap', fontSize: '12.5px', fontWeight: 700, color: '#334155' }}>
                                <span>연결된 파생 품목: {selectedGroup.derivedCount}개</span>
                                <label style={{ display: 'flex', alignItems: 'center', gap: '4px', cursor: 'pointer' }}>
                                    <input type="checkbox" checked={syncIngredients} onChange={(e) => setSyncIngredients(e.target.checked)} />
                                    전성분 동기화
                                </label>
                                <label style={{ display: 'flex', alignItems: 'center', gap: '4px', cursor: 'pointer' }}>
                                    <input type="checkbox" checked={syncBoxSpec} onChange={(e) => setSyncBoxSpec(e.target.checked)} />
                                    단상자 규격 동기화
                                </label>
                            </div>
                            {canSync && (
                                <button
                                    type="button"
                                    onClick={handleSync}
                                    disabled={syncing || selectedTargetIds.length === 0 || !selectedGroup.masterProductId}
                                    style={{
                                        padding: '8px 16px',
                                        borderRadius: '8px',
                                        border: 'none',
                                        background: selectedTargetIds.length > 0 ? '#2563eb' : '#cbd5e1',
                                        color: '#ffffff',
                                        fontSize: '12.5px',
                                        fontWeight: 800,
                                        cursor: selectedTargetIds.length > 0 && !syncing ? 'pointer' : 'not-allowed',
                                        whiteSpace: 'nowrap'
                                    }}
                                >
                                    {syncing ? '⏳ 동기화 중...' : `🔄 마스터 기준 일괄 동기화 (${selectedTargetIds.length}건)`}
                                </button>
                            )}
                        </div>

                        {/* 파생 품목 비교 테이블 */}
                        <div style={{ overflowX: 'auto' }}>
                            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12.5px' }}>
                                <thead>
                                    <tr style={{ background: '#f1f5f9', borderBottom: '2px solid #cbd5e1', textAlign: 'left' }}>
                                        <th style={{ padding: '8px', width: '36px', textAlign: 'center' }}>
                                            <input
                                                type="checkbox"
                                                checked={
                                                    (selectedGroup.derivedItems || []).length > 0 &&
                                                    selectedTargetIds.length === (selectedGroup.derivedItems || []).length
                                                }
                                                onChange={(e) => handleSelectAllDerived(e.target.checked)}
                                            />
                                        </th>
                                        <th style={{ padding: '8px' }}>품목코드</th>
                                        <th style={{ padding: '8px' }}>제품명</th>
                                        <th style={{ padding: '8px' }}>채널</th>
                                        <th style={{ padding: '8px' }}>전성분 비교</th>
                                        <th style={{ padding: '8px' }}>단상자 규격 (W×L×H)</th>
                                        <th style={{ padding: '8px', textAlign: 'center' }}>상태</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {(selectedGroup.derivedItems || []).length === 0 ? (
                                        <tr>
                                            <td colSpan={7} style={{ padding: '24px', textAlign: 'center', color: '#94a3b8' }}>
                                                연결된 파생 품목이 없습니다.
                                            </td>
                                        </tr>
                                    ) : (selectedGroup.derivedItems || []).map((d) => (
                                        <tr key={d.id} style={{ borderBottom: '1px solid #e2e8f0' }}>
                                            <td style={{ padding: '8px', textAlign: 'center' }}>
                                                <input
                                                    type="checkbox"
                                                    checked={selectedTargetIds.includes(d.id)}
                                                    onChange={() => toggleTarget(d.id)}
                                                />
                                            </td>
                                            <td style={{ padding: '8px', fontFamily: 'monospace', fontWeight: 700, whiteSpace: 'nowrap' }}>{d.itemCode}</td>
                                            <td style={{ padding: '8px', fontWeight: 600 }}>{d.productName}</td>
                                            <td style={{ padding: '8px', color: '#475569' }}>{(d.channels || []).join(', ') || '-'}</td>
                                            <td style={{
                                                padding: '8px',
                                                maxWidth: '280px',
                                                background: d.ingredientMismatch ? '#fef2f2' : 'transparent',
                                                color: d.ingredientMismatch ? '#b91c1c' : '#334155',
                                                borderLeft: d.ingredientMismatch ? '3px solid #ef4444' : 'none'
                                            }}>
                                                <div style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={d.ingredients || ''}>
                                                    {d.ingredients || '(미입력)'}
                                                </div>
                                            </td>
                                            <td style={{
                                                padding: '8px',
                                                fontFamily: 'monospace',
                                                fontWeight: 700,
                                                whiteSpace: 'nowrap',
                                                background: d.boxSpecMismatch ? '#fef2f2' : 'transparent',
                                                color: d.boxSpecMismatch ? '#b91c1c' : '#334155',
                                                borderLeft: d.boxSpecMismatch ? '3px solid #ef4444' : 'none'
                                            }}>
                                                {d.boxSpec || '-'}
                                            </td>
                                            <td style={{ padding: '8px', textAlign: 'center', whiteSpace: 'nowrap' }}>
                                                {d.hasDrift ? (
                                                    <span style={{ padding: '2px 8px', borderRadius: '999px', fontSize: '11px', fontWeight: 800, background: '#fee2e2', color: '#b91c1c' }}>
                                                        불일치
                                                    </span>
                                                ) : (
                                                    <span style={{ padding: '2px 8px', borderRadius: '999px', fontSize: '11px', fontWeight: 700, background: '#dcfce7', color: '#15803d' }}>
                                                        일치
                                                    </span>
                                                )}
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    </>
                )}
            </div>
        </div>
    );
};

export default MasterCommonSpecSplitView;
