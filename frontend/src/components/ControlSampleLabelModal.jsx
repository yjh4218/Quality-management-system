/**
 * @fileoverview 입고 관리품(보관용 표준품/검체) 라벨 편집 및 바코드 인쇄 모달
 * @description
 * - Props 계약: `isOpen`(boolean), `onClose`(Function), `inboundId`(number|string|null, 라벨 정보 조회 대상 입고 ID)
 * - Portal / z-index 규칙: `ModalPortal`을 통해 `document.body` 직하위에 포탈 렌더링하며, 백드롭 오버레이는 `zIndex: 1300`을 사용합니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 순수 인라인 style 전용)
 * - 주요 기능: 입고 건의 품목·LOT·제조/유통기한·유통채널 정보를 조회하고, Code128 SVG 바코드를 생성하여 프리셋 규격(80x50, 50x30, 100x60 mm 또는 사용자 지정)으로 인쇄용 `@media print` 시트를 출력합니다.
 * @api GET /api/quality/inbound/{inboundId}/label-info (`getInboundLabelInfo`)
 * @related ../api.jsx, ../utils/barcodeGenerator.js, ./common/ModalPortal.jsx
 */
import React, { useState, useEffect, useRef } from 'react';
import { toast } from 'react-toastify';
import { getInboundLabelInfo } from '../api';
import { generateCode128Svg } from '../utils/barcodeGenerator';
import CommonLoadingView from './common/CommonLoadingView';
import ModalPortal from './common/ModalPortal';

const LABEL_PRESETS = [
    { id: 'standard', name: '표준 관리품 라벨 (80 x 50 mm)', width: 80, height: 50 },
    { id: 'small', name: '소형 검체 라벨 (50 x 30 mm)', width: 50, height: 30 },
    { id: 'large', name: '대형 보관 라벨 (100 x 60 mm)', width: 100, height: 60 },
    { id: 'custom', name: '사용자 직접 지정 (Custom)', width: 80, height: 50 }
];

/**
 * 입고 관리품 라벨 정보를 편집하고 지정된 용지 규격으로 인쇄를 실행하는 모달 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props
 * @param {boolean} props.isOpen 모달 열림 여부
 * @param {Function} props.onClose 모달 닫기 콜백
 * @param {number|string|null} props.inboundId 라벨 정보를 조회할 입고 건 ID
 * @returns {JSX.Element|null} 관리품 라벨 편집/인쇄 모달 또는 `null`
 */
export default function ControlSampleLabelModal({ isOpen, onClose, inboundId }) {
    // 라벨 정보 조회 로딩 상태
    const [loading, setLoading] = useState(false);

    // 라벨 표기 6대 필수 정보 및 채널 목록 상태
    const [labelData, setLabelData] = useState({
        itemCode: '',
        productName: '',
        channelName: '',
        versionInfo: 'V1',
        lotNumber: '',
        mfgDate: '',
        expirationDate: '',
        channels: []
    });

    // 용지 프리셋 규격(mm), 출력 매수, 사용자 직접 지정 모드 상태
    const [selectedPreset, setSelectedPreset] = useState('standard');
    const [widthMm, setWidthMm] = useState(80);
    const [heightMm, setHeightMm] = useState(50);
    const [printCopies, setPrintCopies] = useState(2);
    const [isCustomPreset, setIsCustomPreset] = useState(false);

    // 인쇄 전용 숨김 컨테이너 DOM 참조
    const printContainerRef = useRef(null);

    // 모달이 열리고 유효한 inboundId가 전달되면 서버에서 라벨 기본 정보를 불러옵니다.
    useEffect(() => {
        if (isOpen && inboundId) {
            loadLabelData(inboundId);
        }
    }, [isOpen, inboundId]);

    /**
     * 입고 건 ID를 기준으로 관리품 라벨 기본 데이터를 조회해 편집 폼 상태에 바인딩합니다.
     * @param {number|string} id 입고 건 ID
     * @returns {Promise<void>}
     */
    const loadLabelData = async (id) => {
        // 1. 로딩 상태 활성화
        setLoading(true);
        try {
            // 2. 라벨 정보 조회 API 호출
            const res = await getInboundLabelInfo(id);
            // 3. 응답 데이터를 폼 기본값과 병합하여 상태 반영
            if (res.data) {
                const d = res.data;
                setLabelData({
                    itemCode: d.itemCode || '',
                    productName: d.productName || '',
                    channelName: d.defaultChannel || (d.channels && d.channels[0]) || '올리브영',
                    versionInfo: d.versionInfo || 'V1',
                    lotNumber: d.lotNumber || '',
                    mfgDate: d.mfgDate || '',
                    expirationDate: d.expirationDate || '',
                    channels: d.channels || []
                });
            }
        } catch (err) {
            // 4. 조회 실패 시 토스트 오류 안내
            toast.error('라벨 정보를 불러오는 중 오류가 발생했습니다.');
            console.error(err);
        } finally {
            // 5. 로딩 상태 해제
            setLoading(false);
        }
    };

    /**
     * 라벨 용지 규격 프리셋 선택 시 가로/세로 mm 치수 및 커스텀 입력 모드를 전환합니다.
     * @param {string} presetId 프리셋 식별자 (`standard` | `small` | `large` | `custom`)
     */
    const handlePresetChange = (presetId) => {
        setSelectedPreset(presetId);
        if (presetId === 'custom') {
            setIsCustomPreset(true);
        } else {
            setIsCustomPreset(false);
            const p = LABEL_PRESETS.find(item => item.id === presetId);
            if (p) {
                setWidthMm(p.width);
                setHeightMm(p.height);
            }
        }
    };

    /**
     * 선택된 라벨 규격(`widthMm` × `heightMm`)에 맞춰 동적 `@media print` CSS를 주입하고 브라우저 인쇄를 실행합니다.
     */
    const handlePrint = () => {
        // 1. 동적 인쇄 스타일시트 엘리먼트 조회 또는 head에 신규 생성
        const printStyleId = 'label-print-dynamic-style';
        let styleEl = document.getElementById(printStyleId);
        if (!styleEl) {
            styleEl = document.createElement('style');
            styleEl.id = printStyleId;
            document.head.appendChild(styleEl);
        }

        // 2. @page 크기 및 인쇄 시 #control-sample-print-sheet 영역만 노출하는 @media print 규칙 주입
        styleEl.innerHTML = `
            @media print {
                @page {
                    size: ${widthMm}mm ${heightMm}mm;
                    margin: 0mm !important;
                }
                body * {
                    visibility: hidden !important;
                }
                #control-sample-print-sheet, #control-sample-print-sheet * {
                    visibility: visible !important;
                }
                #control-sample-print-sheet {
                    display: block !important;
                    position: absolute !important;
                    left: 0 !important;
                    top: 0 !important;
                    width: ${widthMm}mm !important;
                    margin: 0 !important;
                    padding: 0 !important;
                    background: white !important;
                }
                .label-page-break {
                    width: ${widthMm}mm !important;
                    height: ${heightMm}mm !important;
                    page-break-after: always !important;
                    break-after: page !important;
                    box-sizing: border-box !important;
                    overflow: hidden !important;
                }
            }
        `;

        // 3. 브라우저 인쇄 다이얼로그 호출
        window.print();
    };

    if (!isOpen) return null;

    const fieldLabelStyle = {
        display: 'block',
        fontSize: '12px',
        fontWeight: 600,
        color: '#475569',
        marginBottom: '4px'
    };

    const fieldInputStyle = {
        width: '100%',
        boxSizing: 'border-box',
        fontSize: '12px',
        padding: '7px 10px',
        border: '1px solid #cbd5e1',
        borderRadius: '7px',
        backgroundColor: '#ffffff',
        color: '#0f172a',
        outline: 'none'
    };

    const renderLabelContent = (idx = 0) => (
        <div
            key={idx}
            className="label-page-break"
            style={{
                backgroundColor: '#ffffff',
                color: '#000000',
                border: '1px solid #000000',
                padding: '8px',
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'space-between',
                userSelect: 'none',
                width: `${widthMm * 3.78}px`,
                height: `${heightMm * 3.78}px`,
                maxWidth: '100%',
                boxSizing: 'border-box'
            }}
        >
            {/* 상단 라벨 헤더 */}
            <div style={{ borderBottom: '2px solid #000000', paddingBottom: '4px', marginBottom: '4px', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <span style={{ fontWeight: 900, fontSize: '11px', backgroundColor: '#000000', color: '#ffffff', padding: '2px 6px', borderRadius: '3px' }}>
                        관리품
                    </span>
                    <span style={{ fontWeight: 700, fontSize: '11px', color: '#1e293b' }}>
                        보관 검체 보관증
                    </span>
                </div>
                <div style={{ fontSize: '10px', fontFamily: 'monospace', fontWeight: 700, backgroundColor: '#f1f5f9', padding: '1px 5px', border: '1px solid #cbd5e1' }}>
                    QMS-{labelData.versionInfo || 'V1'}
                </div>
            </div>

            {/* 제품명 */}
            <div style={{ marginBottom: '4px' }}>
                <div
                    style={{ fontSize: '11px', fontWeight: 700, color: '#020617', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}
                    title={labelData.productName}
                >
                    {labelData.productName || '제품명 미지정'}
                </div>
            </div>

            {/* 6대 필수 정보 그리드 */}
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', columnGap: '8px', rowGap: '3px', fontSize: '10px', border: '1px solid #000000', padding: '5px', backgroundColor: '#f8fafc' }}>
                <div style={{ display: 'flex', minWidth: 0 }}>
                    <span style={{ fontWeight: 700, color: '#334155', width: '54px', flexShrink: 0 }}>품목코드:</span>
                    <span style={{ fontFamily: 'monospace', fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{labelData.itemCode || '-'}</span>
                </div>
                <div style={{ display: 'flex', minWidth: 0 }}>
                    <span style={{ fontWeight: 700, color: '#334155', width: '54px', flexShrink: 0 }}>채널명:</span>
                    <span style={{ fontWeight: 700, color: '#312e81', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{labelData.channelName || '전체'}</span>
                </div>
                <div style={{ display: 'flex', minWidth: 0 }}>
                    <span style={{ fontWeight: 700, color: '#334155', width: '54px', flexShrink: 0 }}>버전정보:</span>
                    <span style={{ fontWeight: 700, color: '#be123c' }}>{labelData.versionInfo || 'V1'}</span>
                </div>
                <div style={{ display: 'flex', minWidth: 0 }}>
                    <span style={{ fontWeight: 700, color: '#334155', width: '54px', flexShrink: 0 }}>LOT 번호:</span>
                    <span style={{ fontFamily: 'monospace', fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{labelData.lotNumber || '-'}</span>
                </div>
                <div style={{ display: 'flex', minWidth: 0 }}>
                    <span style={{ fontWeight: 700, color: '#334155', width: '54px', flexShrink: 0 }}>제조일자:</span>
                    <span style={{ fontFamily: 'monospace' }}>{labelData.mfgDate || '-'}</span>
                </div>
                <div style={{ display: 'flex', minWidth: 0 }}>
                    <span style={{ fontWeight: 700, color: '#334155', width: '54px', flexShrink: 0 }}>사용기한:</span>
                    <span style={{ fontFamily: 'monospace', fontWeight: 700 }}>{labelData.expirationDate || '-'}</span>
                </div>
            </div>

            {/* 하단 바코드 */}
            <div style={{ marginTop: '4px', paddingTop: '4px', borderTop: '1px dashed #94a3b8', display: 'flex', flexDirection: 'column', alignItems: 'center' }}>
                {generateCode128Svg(labelData.lotNumber || labelData.itemCode || 'QMS', {
                    height: Math.max(22, heightMm * 0.4),
                    barWidth: widthMm < 60 ? 1.0 : 1.3,
                    showText: true
                })}
            </div>
        </div>
    );

    return (
        <ModalPortal>
        <div
            style={{
                position: 'fixed',
                inset: 0,
                zIndex: 1300,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                backgroundColor: 'rgba(15, 23, 42, 0.6)',
                backdropFilter: 'blur(2px)',
                padding: '16px'
            }}
        >
            <div
                style={{
                    backgroundColor: '#ffffff',
                    borderRadius: '14px',
                    boxShadow: '0 25px 50px -12px rgba(15, 23, 42, 0.25)',
                    width: 'min(920px, calc(100vw - 32px))',
                    maxWidth: 'min(1320px, calc(100vw - 32px))',
                    maxHeight: 'calc(100vh - 32px)',
                    display: 'flex',
                    flexDirection: 'column',
                    overflow: 'hidden',
                    border: '1px solid #e2e8f0'
                }}
            >
                {/* 헤더 */}
                <div
                    style={{
                        padding: '14px 20px',
                        backgroundColor: '#ffffff',
                        borderBottom: '1px solid #e2e8f0',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '12px',
                        flexShrink: 0
                    }}
                >
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <span
                            style={{
                                width: '34px',
                                height: '34px',
                                borderRadius: '8px',
                                backgroundColor: '#eef2ff',
                                border: '1px solid #c7d2fe',
                                display: 'inline-flex',
                                alignItems: 'center',
                                justifyContent: 'center',
                                fontSize: '18px'
                            }}
                        >
                            🏷️
                        </span>
                        <div>
                            <h2 style={{ margin: 0, fontSize: '16px', fontWeight: 800, color: '#0f172a' }}>
                                관리품(보관 검체) 보관 라벨 프린트
                            </h2>
                            <p style={{ margin: '2px 0 0', fontSize: '12px', color: '#64748b' }}>
                                품목코드, 채널명, 버전, LOT, 제조일자, 사용기한 6대 필수 표기 및 바코드 인쇄
                            </p>
                        </div>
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
                            fontSize: '16px',
                            fontWeight: 700,
                            cursor: 'pointer'
                        }}
                    >
                        ×
                    </button>
                </div>

                {/* 본문 */}
                <div
                    style={{
                        flex: 1,
                        overflow: 'auto',
                        padding: '20px',
                        display: 'grid',
                        gridTemplateColumns: 'repeat(auto-fit, minmax(340px, 1fr))',
                        gap: '20px',
                        backgroundColor: '#f8fafc'
                    }}
                >
                    {/* 좌측: 설정 패널 */}
                    <div style={{ backgroundColor: '#ffffff', padding: '18px', borderRadius: '12px', border: '1px solid #e2e8f0', display: 'flex', flexDirection: 'column', gap: '12px' }}>
                        <h3 style={{ margin: 0, fontSize: '14px', fontWeight: 800, color: '#0f172a', borderBottom: '1px solid #e2e8f0', paddingBottom: '8px' }}>
                            ⚙️ 라벨 규격 및 인쇄 설정
                        </h3>

                        <div>
                            <label style={fieldLabelStyle}>라벨 규격 선택</label>
                            <select
                                value={selectedPreset}
                                onChange={(e) => handlePresetChange(e.target.value)}
                                style={fieldInputStyle}
                            >
                                {LABEL_PRESETS.map((p) => (
                                    <option key={p.id} value={p.id}>{p.name}</option>
                                ))}
                            </select>
                        </div>

                        {isCustomPreset && (
                            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px', padding: '10px', backgroundColor: '#eef2ff', borderRadius: '8px', border: '1px solid #c7d2fe' }}>
                                <div>
                                    <label style={{ ...fieldLabelStyle, color: '#312e81', fontSize: '11px' }}>가로 너비 (mm)</label>
                                    <input
                                        type="number"
                                        min="30"
                                        max="150"
                                        value={widthMm}
                                        onChange={(e) => setWidthMm(Number(e.target.value))}
                                        style={fieldInputStyle}
                                    />
                                </div>
                                <div>
                                    <label style={{ ...fieldLabelStyle, color: '#312e81', fontSize: '11px' }}>세로 높이 (mm)</label>
                                    <input
                                        type="number"
                                        min="20"
                                        max="150"
                                        value={heightMm}
                                        onChange={(e) => setHeightMm(Number(e.target.value))}
                                        style={fieldInputStyle}
                                    />
                                </div>
                            </div>
                        )}

                        <div>
                            <label style={fieldLabelStyle}>인쇄 매수 (수량)</label>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                <input
                                    type="number"
                                    min="1"
                                    max="50"
                                    value={printCopies}
                                    onChange={(e) => setPrintCopies(Math.max(1, parseInt(e.target.value || 1, 10)))}
                                    style={{ ...fieldInputStyle, width: '96px', fontWeight: 700 }}
                                />
                                <span style={{ fontSize: '12px', color: '#64748b' }}>매 연속 출력</span>
                            </div>
                        </div>

                        <h3 style={{ margin: '6px 0 0', fontSize: '14px', fontWeight: 800, color: '#0f172a', borderBottom: '1px solid #e2e8f0', paddingBottom: '8px' }}>
                            📝 라벨 표기 항목 수정
                        </h3>

                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px' }}>
                            <div>
                                <label style={fieldLabelStyle}>채널명</label>
                                <input
                                    type="text"
                                    list="channel-options"
                                    value={labelData.channelName}
                                    onChange={(e) => setLabelData({ ...labelData, channelName: e.target.value })}
                                    style={fieldInputStyle}
                                    placeholder="예: 올리브영"
                                />
                                <datalist id="channel-options">
                                    {labelData.channels.map((ch, idx) => (
                                        <option key={idx} value={ch} />
                                    ))}
                                </datalist>
                            </div>
                            <div>
                                <label style={fieldLabelStyle}>버전 정보</label>
                                <input
                                    type="text"
                                    value={labelData.versionInfo}
                                    onChange={(e) => setLabelData({ ...labelData, versionInfo: e.target.value })}
                                    style={{ ...fieldInputStyle, fontWeight: 700, color: '#e11d48' }}
                                    placeholder="예: V2, V6"
                                />
                            </div>
                        </div>

                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px' }}>
                            <div>
                                <label style={fieldLabelStyle}>LOT 번호</label>
                                <input
                                    type="text"
                                    value={labelData.lotNumber}
                                    onChange={(e) => setLabelData({ ...labelData, lotNumber: e.target.value })}
                                    style={{ ...fieldInputStyle, fontFamily: 'monospace' }}
                                />
                            </div>
                            <div>
                                <label style={fieldLabelStyle}>제조일자</label>
                                <input
                                    type="date"
                                    value={labelData.mfgDate}
                                    onChange={(e) => setLabelData({ ...labelData, mfgDate: e.target.value })}
                                    style={{ ...fieldInputStyle, fontFamily: 'monospace' }}
                                />
                            </div>
                        </div>

                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px' }}>
                            <div>
                                <label style={fieldLabelStyle}>사용기한</label>
                                <input
                                    type="date"
                                    value={labelData.expirationDate}
                                    onChange={(e) => setLabelData({ ...labelData, expirationDate: e.target.value })}
                                    style={{ ...fieldInputStyle, fontFamily: 'monospace' }}
                                />
                            </div>
                            <div>
                                <label style={fieldLabelStyle}>품목코드</label>
                                <input
                                    type="text"
                                    value={labelData.itemCode}
                                    onChange={(e) => setLabelData({ ...labelData, itemCode: e.target.value })}
                                    style={{ ...fieldInputStyle, fontFamily: 'monospace' }}
                                />
                            </div>
                        </div>
                    </div>

                    {/* 우측: 실시간 프리뷰 */}
                    <div
                        style={{
                            display: 'flex',
                            flexDirection: 'column',
                            alignItems: 'center',
                            justifyContent: 'center',
                            backgroundColor: '#e2e8f0',
                            padding: '20px',
                            borderRadius: '12px',
                            border: '1px solid #cbd5e1'
                        }}
                    >
                        <div style={{ fontSize: '12px', fontWeight: 700, color: '#475569', marginBottom: '12px' }}>
                            👁️ 실시간 인쇄 라벨 프리뷰 ({widthMm}mm × {heightMm}mm)
                        </div>

                        {loading ? (
                            <div style={{ width: '280px', height: '170px', backgroundColor: '#ffffff', borderRadius: '10px', display: 'flex', alignItems: 'center', justifyContent: 'center', boxShadow: '0 4px 10px rgba(0,0,0,0.08)' }}>
                                <CommonLoadingView variant="inline" message="라벨 데이터를 불러오는 중..." minHeight="140px" />
                            </div>
                        ) : (
                            <div style={{ boxShadow: '0 12px 24px rgba(15, 23, 42, 0.2)', borderRadius: '4px', overflow: 'hidden', border: '3px solid rgba(148, 163, 184, 0.4)' }}>
                                {renderLabelContent(0)}
                            </div>
                        )}

                        <div style={{ fontSize: '11.5px', color: '#475569', marginTop: '14px', textAlign: 'center', lineHeight: 1.5 }}>
                            💡 제브라/빅솔론 라벨 프린터(롤지) 및 일반 복합기에서 여백 없이 자동 맞춤 출력됩니다.
                        </div>
                    </div>
                </div>

                {/* 인쇄 전용 숨겨진 컨테이너 */}
                <div id="control-sample-print-sheet" style={{ display: 'none' }} ref={printContainerRef}>
                    {Array.from({ length: printCopies }).map((_, i) => renderLabelContent(i))}
                </div>

                {/* 푸터 */}
                <div
                    style={{
                        padding: '12px 20px',
                        backgroundColor: '#ffffff',
                        borderTop: '1px solid #e2e8f0',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '12px',
                        flexShrink: 0
                    }}
                >
                    <div style={{ fontSize: '12px', color: '#64748b' }}>
                        선택 규격: <b style={{ color: '#0f172a' }}>{widthMm}mm × {heightMm}mm</b> | 출력 매수: <b style={{ color: '#4f46e5' }}>{printCopies}매</b>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                        <button
                            type="button"
                            onClick={onClose}
                            style={{
                                padding: '8px 16px',
                                backgroundColor: '#f1f5f9',
                                border: '1px solid #cbd5e1',
                                borderRadius: '8px',
                                color: '#334155',
                                fontSize: '12.5px',
                                fontWeight: 600,
                                cursor: 'pointer'
                            }}
                        >
                            취소
                        </button>
                        <button
                            type="button"
                            onClick={handlePrint}
                            disabled={loading}
                            style={{
                                padding: '8px 18px',
                                backgroundColor: loading ? '#94a3b8' : '#4f46e5',
                                color: '#ffffff',
                                border: 'none',
                                borderRadius: '8px',
                                fontSize: '12.5px',
                                fontWeight: 700,
                                cursor: loading ? 'not-allowed' : 'pointer',
                                display: 'inline-flex',
                                alignItems: 'center',
                                gap: '6px'
                            }}
                        >
                            <span>🖨️</span>
                            <span>라벨 인쇄 ({printCopies}매)</span>
                        </button>
                    </div>
                </div>
            </div>
        </div>
        </ModalPortal>
    );
}
