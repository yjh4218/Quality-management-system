/**
 * @fileoverview 6개국(한국·중국·대만·일본·EU·미국) 포장공간비율 자동 법규 검증 모달
 * @description
 * - Props 계약: `product`(Object|null, `id`·`contentVolumeMl` 포함), `onClose`(Function), `onGoToEdit`(Function, 체적 미입력 시 수정 화면 이동 콜백)
 * - Portal / z-index 규칙: `ModalPortal`을 통해 `document.body` 직하위에 포탈 렌더링하며, 백드롭 오버레이는 `zIndex: 1300`을 사용합니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 순수 인라인 style 전용)
 * - 주요 기능: 품목의 내용물 체적과 포장 치수를 기반으로 국가별 과대포장 규제 기준 적합 여부를 계산하고, 부적합(`FAIL`) 우선 순위로 정렬해 상세 산출 내역 아코디언을 표시합니다.
 * @api GET /api/products/{productId}/space-ratio-check (`checkProductSpaceRatio`)
 * @related ../api.jsx, ./common/ModalPortal.jsx, ../ProductListPage.jsx
 */
import React, { useState, useEffect } from 'react';
import { checkProductSpaceRatio } from '../api';
import CommonLoadingView from './common/CommonLoadingView';
import ModalPortal from './common/ModalPortal';

const STATUS_BADGE_STYLES = {
    PASS: { label: '합격', bg: '#dcfce7', color: '#166534', border: '#bbf7d0' },
    FAIL: { label: '부적합', bg: '#fee2e2', color: '#991b1b', border: '#fca5a5' },
    REFER: { label: '참고용', bg: '#fef3c7', color: '#92400e', border: '#fde68a' },
    NOT_APPLICABLE: { label: '해당 없음', bg: '#f1f5f9', color: '#475569', border: '#e2e8f0' },
    DEFAULT: { label: '계산 불가', bg: '#f1f5f9', color: '#64748b', border: '#e2e8f0' }
};

const FLAG_MAP = {
    KOREA: '🇰🇷',
    CHINA: '🇨🇳',
    TAIWAN: '🇹🇼',
    JAPAN: '🇯🇵',
    EU: '🇪🇺',
    US: '🇺🇸'
};

/**
 * 6개국 포장공간비율 자동 검증 모달 컴포넌트입니다. (Tailwind 미사용 — 순수 인라인 스타일 기반)
 *
 * @param {Object} props 컴포넌트 props
 * @param {Object|null} props.product 검증 대상 제품 객체 (`id`, `contentVolumeMl` 포함)
 * @param {Function} props.onClose 모달 닫기 콜백
 * @param {Function} props.onGoToEdit 제품체적 미입력 시 제품 수정 화면으로 이동하는 콜백
 * @returns {JSX.Element|null} 검증 결과 모달 UI
 */
const ProductSpaceRatioCheckModal = ({ product, onClose, onGoToEdit }) => {
    // 검증 API 로딩 상태, 국가별 산출 결과 배열, 오류 유형('volume_missing' | 'server_error'), 펼쳐진 국가 아코디언 키
    const [loading, setLoading] = useState(true);
    const [results, setResults] = useState([]);
    const [error, setError] = useState(null);
    const [expandedCountry, setExpandedCountry] = useState(null);

    // product 변경 시 내용물 체적(mL) 필수 입력 여부를 선검증한 뒤 6개국 포장공간비율 계산 API를 실행합니다.
    useEffect(() => {
        // 1. 대상 제품 객체가 없으면 실행 중단
        if (!product) return;

        // 2. 내용물 체적(contentVolumeMl) 미입력·0 이하인 경우 API 호출 없이 안내 상태로 전환
        if (!product.contentVolumeMl || product.contentVolumeMl <= 0) {
            setError('volume_missing');
            setLoading(false);
            return;
        }

        // 3. 6개국 포장공간비율 자동 계산 API 비동기 호출
        const runCheck = async () => {
            try {
                const res = await checkProductSpaceRatio(product.id);
                setResults(res.data || []);
            } catch (err) {
                console.error('Failed to run space ratio check', err);
                setError('server_error');
            } finally {
                setLoading(false);
            }
        };

        runCheck();
    }, [product]);

    /**
     * 검증 결과 카드를 부적합(FAIL) 우선 순위로 정렬하기 위한 가중치 점수를 반환합니다.
     * @param {string} status 판정 상태 코드
     * @returns {number} 정렬 우선순위 점수 (작을수록 상단 노출)
     */
    const getSortScore = (status) => {
        switch (status) {
            case 'FAIL': return 0;
            case 'REFER': return 1;
            case 'CALC_IMPOSSIBLE': return 2;
            case 'PASS': return 3;
            case 'NOT_APPLICABLE': return 4;
            default: return 5;
        }
    };

    // 부적합 -> 참고용 -> 계산불가 -> 합격 -> 해당없음 순으로 정렬된 결과 목록
    const sortedResults = [...results].sort((a, b) => getSortScore(a.status) - getSortScore(b.status));

    /**
     * 판정 상태 코드에 대응하는 색상 배지 요소를 렌더링합니다.
     * @param {string} status 판정 상태 코드
     * @returns {JSX.Element} 상태 배지 span
     */
    const renderStatusBadge = (status) => {
        const cfg = STATUS_BADGE_STYLES[status] || STATUS_BADGE_STYLES.DEFAULT;
        return (
            <span
                style={{
                    padding: '3px 8px',
                    borderRadius: '999px',
                    fontSize: '11px',
                    fontWeight: 700,
                    backgroundColor: cfg.bg,
                    color: cfg.color,
                    border: `1px solid ${cfg.border}`,
                    whiteSpace: 'nowrap'
                }}
            >
                {cfg.label}
            </span>
        );
    };

    if (error === 'volume_missing') {
        return (
            <ModalPortal>
            <div
                style={{
                    position: 'fixed',
                    inset: 0,
                    backgroundColor: 'rgba(15, 23, 42, 0.55)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    zIndex: 1300,
                    padding: '16px'
                }}
            >
                <div
                    style={{
                        backgroundColor: '#ffffff',
                        borderRadius: '16px',
                        padding: '24px',
                        maxWidth: '420px',
                        width: '100%',
                        boxShadow: '0 25px 50px -12px rgba(15, 23, 42, 0.25)',
                        border: '1px solid #e2e8f0',
                        textAlign: 'center'
                    }}
                >
                    <div style={{ fontSize: '36px' }}>⚠️</div>
                    <h3 style={{ margin: '12px 0 6px', fontSize: '17px', fontWeight: 800, color: '#0f172a' }}>제품체적 미입력</h3>
                    <p style={{ margin: 0, fontSize: '13px', color: '#64748b', lineHeight: 1.5 }}>
                        포장공간비율 계산을 진행하려면 제품체적(mL) 정보가 필수로 등록되어 있어야 합니다.
                    </p>
                    <div style={{ marginTop: '20px', display: 'flex', gap: '10px' }}>
                        <button
                            type="button"
                            onClick={onClose}
                            style={{
                                flex: 1,
                                padding: '9px 14px',
                                border: '1px solid #cbd5e1',
                                borderRadius: '8px',
                                backgroundColor: '#ffffff',
                                color: '#334155',
                                fontSize: '13px',
                                fontWeight: 600,
                                cursor: 'pointer'
                            }}
                        >
                            취소
                        </button>
                        <button
                            type="button"
                            onClick={() => {
                                onClose();
                                onGoToEdit(product);
                            }}
                            style={{
                                flex: 1,
                                padding: '9px 14px',
                                border: 'none',
                                borderRadius: '8px',
                                backgroundColor: '#2563eb',
                                color: '#ffffff',
                                fontSize: '13px',
                                fontWeight: 700,
                                cursor: 'pointer'
                            }}
                        >
                            입력하러 가기
                        </button>
                    </div>
                </div>
            </div>
            </ModalPortal>
        );
    }

    return (
        <ModalPortal>
        <div
            style={{
                position: 'fixed',
                inset: 0,
                backgroundColor: 'rgba(15, 23, 42, 0.6)',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                zIndex: 1300,
                padding: '16px'
            }}
        >
            <div
                style={{
                    backgroundColor: '#f8fafc',
                    borderRadius: '16px',
                    width: 'min(820px, calc(100vw - 32px))',
                    maxWidth: 'min(1320px, calc(100vw - 32px))',
                    maxHeight: 'calc(100vh - 32px)',
                    boxShadow: '0 25px 50px -12px rgba(15, 23, 42, 0.3)',
                    border: '1px solid #e2e8f0',
                    overflow: 'hidden',
                    display: 'flex',
                    flexDirection: 'column'
                }}
            >
                {/* 헤더 */}
                <div
                    style={{
                        backgroundColor: '#ffffff',
                        padding: '16px 22px',
                        borderBottom: '1px solid #e2e8f0',
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        gap: '12px',
                        flexShrink: 0
                    }}
                >
                    <div>
                        <h3 style={{ margin: 0, fontSize: '16px', fontWeight: 800, color: '#0f172a' }}>
                            🌍 6개국 포장공간비율 자동검증
                        </h3>
                        <p style={{ margin: '4px 0 0', fontSize: '12px', color: '#64748b' }}>
                            품목명: <span style={{ fontWeight: 700, color: '#334155' }}>{product?.productName}</span> ({product?.itemCode})
                        </p>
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
                            fontSize: '18px',
                            fontWeight: 700,
                            cursor: 'pointer',
                            display: 'inline-flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            flexShrink: 0
                        }}
                    >
                        ×
                    </button>
                </div>

                {/* 바디 */}
                <div style={{ flex: 1, overflowY: 'auto', padding: '20px' }}>
                    {loading ? (
                        <CommonLoadingView
                            variant="inline"
                            message="6개국 포장공간비율 규정을 계산하는 중입니다..."
                            minHeight="240px"
                        />
                    ) : error === 'server_error' ? (
                        <div
                            style={{
                                textAlign: 'center',
                                padding: '40px 20px',
                                backgroundColor: '#ffffff',
                                borderRadius: '12px',
                                border: '1px solid #e2e8f0'
                            }}
                        >
                            <div style={{ fontSize: '30px' }}>🚫</div>
                            <p style={{ margin: '8px 0 4px', fontSize: '14px', fontWeight: 700, color: '#334155' }}>
                                일시적으로 계산을 진행할 수 없습니다.
                            </p>
                            <p style={{ margin: 0, fontSize: '12px', color: '#94a3b8' }}>
                                네트워크 환경을 점검하고 잠시 후 다시 시도해 주세요.
                            </p>
                        </div>
                    ) : (
                        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '14px' }}>
                            {sortedResults.map((res, idx) => {
                                const isFail = res.status === 'FAIL';
                                const isExpanded = expandedCountry === res.country;

                                return (
                                    <div
                                        key={idx}
                                        style={{
                                            backgroundColor: '#ffffff',
                                            borderRadius: '12px',
                                            border: isFail ? '2px solid #ef4444' : '1px solid #e2e8f0',
                                            boxShadow: '0 1px 3px rgba(15, 23, 42, 0.05)',
                                            display: 'flex',
                                            flexDirection: 'column',
                                            overflow: 'hidden'
                                        }}
                                    >
                                        <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', flex: 1 }}>
                                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                                                <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                                                    <span style={{ fontSize: '18px' }}>{FLAG_MAP[res.country] || '🌐'}</span>
                                                    <span style={{ fontWeight: 700, fontSize: '14px', color: '#0f172a' }}>{res.countryName}</span>
                                                </div>
                                                {renderStatusBadge(res.status)}
                                            </div>

                                            <div style={{ marginTop: '12px', display: 'flex', alignItems: 'baseline', gap: '6px' }}>
                                                <span style={{ fontSize: '12px', color: '#64748b' }}>포장비율:</span>
                                                <span style={{ fontSize: '18px', fontWeight: 800, color: isFail ? '#dc2626' : '#2563eb' }}>
                                                    {res.ratioString}
                                                </span>
                                            </div>

                                            <p
                                                style={{
                                                    margin: '8px 0 0',
                                                    fontSize: '11.5px',
                                                    color: '#64748b',
                                                    overflow: 'hidden',
                                                    textOverflow: 'ellipsis',
                                                    whiteSpace: 'nowrap'
                                                }}
                                                title={res.source}
                                            >
                                                출처: {res.source}
                                            </p>
                                        </div>

                                        <div style={{ borderTop: '1px solid #f1f5f9', backgroundColor: '#f8fafc' }}>
                                            <button
                                                type="button"
                                                onClick={() => setExpandedCountry(isExpanded ? null : res.country)}
                                                style={{
                                                    width: '100%',
                                                    padding: '8px 14px',
                                                    border: 'none',
                                                    backgroundColor: 'transparent',
                                                    textAlign: 'left',
                                                    fontSize: '11.5px',
                                                    fontWeight: 600,
                                                    color: '#475569',
                                                    display: 'flex',
                                                    justifyContent: 'space-between',
                                                    alignItems: 'center',
                                                    cursor: 'pointer'
                                                }}
                                            >
                                                <span>📋 세부 계산 공식 및 근거</span>
                                                <span>{isExpanded ? '▲ 접기' : '▼ 펼치기'}</span>
                                            </button>

                                            {isExpanded && (
                                                <div style={{ padding: '10px 14px 14px', fontSize: '12px', color: '#475569', borderTop: '1px solid #e2e8f0', backgroundColor: '#ffffff' }}>
                                                    <div style={{ marginBottom: '8px' }}>
                                                        <span style={{ fontWeight: 700, color: '#334155' }}>적용 공식:</span>
                                                        <code
                                                            style={{
                                                                display: 'block',
                                                                backgroundColor: '#f8fafc',
                                                                padding: '6px 8px',
                                                                borderRadius: '6px',
                                                                fontSize: '11px',
                                                                fontFamily: 'monospace',
                                                                marginTop: '4px',
                                                                color: '#1e40af',
                                                                border: '1px solid #e2e8f0'
                                                            }}
                                                        >
                                                            {res.formula}
                                                        </code>
                                                    </div>
                                                    <div>
                                                        <span style={{ fontWeight: 700, color: '#334155' }}>상세 계산 이력:</span>
                                                        <ul style={{ margin: '4px 0 0', paddingLeft: '18px', color: '#64748b', fontSize: '11.5px', lineHeight: 1.5 }}>
                                                            {res.details && res.details.map((d, i) => (
                                                                <li key={i}>{d}</li>
                                                            ))}
                                                        </ul>
                                                    </div>
                                                </div>
                                            )}
                                        </div>
                                    </div>
                                );
                            })}
                        </div>
                    )}
                </div>

                {/* 푸터 */}
                <div
                    style={{
                        backgroundColor: '#ffffff',
                        padding: '12px 22px',
                        borderTop: '1px solid #e2e8f0',
                        display: 'flex',
                        flexWrap: 'wrap',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        gap: '12px',
                        flexShrink: 0
                    }}
                >
                    <p style={{ margin: 0, fontSize: '11px', color: '#64748b', lineHeight: 1.5, maxWidth: '540px' }}>
                        ⚠️ <b>면책조항</b>: 본 자동 계산 결과는 사내 참고용이며, 공식 시험 기관의 성적서와 다를 수 있으므로 통관 및 제품 유통 시 최종 확인을 거치시기 바랍니다.
                    </p>
                    <button
                        type="button"
                        onClick={onClose}
                        style={{
                            padding: '8px 18px',
                            backgroundColor: '#0f172a',
                            color: '#ffffff',
                            border: 'none',
                            borderRadius: '8px',
                            fontSize: '12.5px',
                            fontWeight: 700,
                            cursor: 'pointer'
                        }}
                    >
                        닫기
                    </button>
                </div>
            </div>
        </div>
        </ModalPortal>
    );
};

export default ProductSpaceRatioCheckModal;
