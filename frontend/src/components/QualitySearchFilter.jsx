/**
 * @fileoverview 입고 품질 검사 관리 상단 헤더 액션바 및 다중 검색 필터 컴포넌트
 * @description
 * - Props 계약: `searchParams`(Object), `setSearchParams`(Function), `onSearch`/`onReset`/`onSync`/`onBatchSave`/`onRequestCoa`/`onOpenCoaHistory`(Function),
 *   `isInternalQuality`/`canViewInbound`/`isAdmin`/`pinEnabled`/`canTogglePin`(boolean), `dirtyCount`/`inboundCount`(number), `customRules`/`legends`(Array), `onOpenFormattingModal`/`onTogglePin`(Function)
 * - Portal / z-index 규칙: 자체 Portal은 사용하지 않으며, 품목 돋보기 클릭 시 `ProductSearchPopup` 및 색상 범례 `GridColorLegendPopover`를 조건부 렌더링합니다.
 * - 스타일링 규칙: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용 — 본 파일은 MUI Box/Stack/Typography `sx` + index.css 클래스 + 인라인 style 전용)
 * - 주요 기능: 일괄 저장/WMS 동기화/엑셀 다운로드/COA 요청 및 이력 버튼, 소형 뷰포트 접이식 검색바, 기간 프리셋·품목코드·제품명·제조사·LOT·입고번호·검사상태 필터링 및 초기화/조회를 제공합니다.
 * @api GET /api/quality/inbound/export (`api.exportInboundExcel`)
 * @related ../api.jsx, ../ProductSearchPopup.jsx, ../hooks/useDateRangePreset.js, ./common/GridColorLegendPopover.jsx
 */
import React from 'react';
import { 
  Box, 
  TextField, 
  Select, 
  MenuItem, 
  FormControl, 
  Typography, 
  Paper, 
  Stack,
  Autocomplete
} from '@mui/material';
import { DatePicker } from '@mui/x-date-pickers/DatePicker';
import dayjs from 'dayjs';
import { IconButton, InputAdornment } from '@mui/material';
import ProductSearchPopup from '../ProductSearchPopup';
import * as api from '../api';
import useDateRangePreset from '../hooks/useDateRangePreset';
import GridColorLegendPopover from './common/GridColorLegendPopover';
import useIsMobile from '../hooks/useIsMobile';


/**
 * 입고 품질 검사 페이지의 상단 헤더, 주요 액션 버튼, 검색 필터 폼을 렌더링합니다.
 *
 * @param {Object} props 컴포넌트 props
 * @returns {JSX.Element} 품질 검사 검색 필터 및 액션 바
 */
const QualitySearchFilter = ({
    searchParams,
    setSearchParams,
    onSearch,
    onReset,
    onSync,
    onBatchSave,
    onExcelImport,
    onDownloadTemplate,
    onRequestCoa,
    canRequestCoa,
    canViewCoaHistory,
    onOpenCoaHistory,
    isInternalQuality,
    manufacturers,
    canViewInbound,
    inboundCount,
    isAdmin,
    customRules = [],
    setCustomRules,
    onOpenFormattingModal,
    legends = [],
    pinEnabled = true,
    canTogglePin = false,
    onTogglePin,
    dirtyCount = 0
}) => {
    // 품목 상세 검색 팝업 표시 여부, 컴팩트 뷰포트(<=1366px) 판별, 모바일 필터 펼침 상태
    const [showSearchPopup, setShowSearchPopup] = React.useState(false);
    const isCompactViewport = useIsMobile(1366);
    const [mobileFilterOpen, setMobileFilterOpen] = React.useState(false);

    // 입고 기간 빠른 선택(오늘/1주/1개월 등) 프리셋 버튼 렌더러 훅 연결
    const { renderPresetButtons } = useDateRangePreset(
        (start) => setSearchParams(prev => ({ ...prev, startDate: start })),
        (end) => setSearchParams(prev => ({ ...prev, endDate: end }))
    );

    /**
     * 텍스트/셀렉트 필터 입력 변경 시 해당 `field` 값을 `searchParams`에 반영합니다.
     * @param {string} field 검색 파라미터 키
     * @returns {Function} 입력 이벤트 핸들러
     */
    const handleChange = (field) => (event) => {
        setSearchParams(prev => ({ ...prev, [field]: event.target.value }));
    };

    /**
     * 날짜 선택기(DatePicker) 변경 값을 `YYYY-MM-DD` 문자열로 포맷팅해 `searchParams`에 반영합니다.
     * @param {string} field 날짜 파라미터 키 (`startDate` | `endDate`)
     * @returns {Function} dayjs 객체 수신 핸들러
     */
    const handleDateChange = (field) => (newValue) => {
        const formattedDate = newValue ? newValue.format('YYYY-MM-DD') : '';
        setSearchParams(prev => ({ ...prev, [field]: formattedDate }));
    };

    const labelStyle = { 
        fontSize: '12px', 
        fontWeight: '800', 
        display: 'flex', 
        alignItems: 'center', 
        gap: '4px', 
        marginBottom: '6px', 
        color: '#475569' 
    };

    return (
        <Box sx={{ mb: 2 }}>
            <div className="page-header-standard" style={{ 
                marginBottom: '20px', 
                flexDirection: 'column', 
                alignItems: 'flex-start', 
                gap: '12px',
                padding: '24px',
                backgroundColor: '#fff',
                borderRadius: '16px',
                boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.1), 0 2px 4px -1px rgba(0, 0, 0, 0.06)',
                border: '1px solid #f1f5f9'
            }}>
                {/* 1단계: 제목 및 동기화 (최상단) */}
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'flex-start' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            ⚖️ 입고 품질 검사 관리
                        </h2>
                        <Stack direction="row" spacing={2} sx={{ fontSize: '11px', mt: 1 }}>
                            <Typography variant="caption" sx={{ color: '#2563eb', fontWeight: 'bold', display: 'flex', alignItems: 'center', gap: '4px' }}>
                                <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: '#2563eb' }}></span> 품질 담당자
                            </Typography>
                            <Typography variant="caption" sx={{ color: '#16a34a', fontWeight: 'bold', display: 'flex', alignItems: 'center', gap: '4px' }}>
                                <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: '#16a34a' }}></span> 제조사
                            </Typography>
                            <Typography variant="caption" sx={{ color: '#64748b', display: 'flex', alignItems: 'center', gap: '4px' }}>
                                <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: '#94a3b8' }}></span> 자동/상세전용
                            </Typography>
                        </Stack>
                    </div>

                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button
                            type="button"
                            className="primary"
                            onClick={onBatchSave}
                            style={{
                                backgroundColor: dirtyCount > 0 ? '#ca8a04' : '#1e293b',
                                color: '#ffffff',
                                padding: '8px 18px',
                                fontWeight: 'bold',
                                fontSize: '13.5px',
                                borderRadius: '8px',
                                border: dirtyCount > 0 ? '2px solid #facc15' : 'none',
                                cursor: isInternalQuality ? 'pointer' : 'not-allowed',
                                opacity: isInternalQuality ? 1 : 0.5,
                                whiteSpace: 'nowrap'
                            }}
                            disabled={!isInternalQuality}
                        >
                            💾 저장{dirtyCount > 0 ? ` (${dirtyCount})` : ''}
                        </button>
                        {isInternalQuality && (
                            <button className="secondary" onClick={onSync} style={{ padding: '8px 16px', fontSize: '13px', whiteSpace: 'nowrap' }}>🔄 WMS 동기화</button>
                        )}
                    </div>
                </div>

                {dirtyCount > 0 && (
                    <div
                        style={{
                            width: '100%',
                            padding: '10px 14px',
                            borderRadius: '8px',
                            backgroundColor: '#fef9c3',
                            border: '1px solid #eab308',
                            color: '#854d0e',
                            fontSize: '13px',
                            fontWeight: 700,
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between',
                            gap: '10px',
                            flexWrap: 'wrap'
                        }}
                    >
                        <span>⚠️ 수정된 항목 {dirtyCount}건이 있습니다. 상단 [저장] 버튼을 눌러야 최종 반영됩니다.</span>
                    </div>
                )}

                {/* 2단계: 핵심 액션 (중단) */}
                <div style={{ 
                    display: 'flex', 
                    justifyContent: 'space-between', 
                    width: '100%', 
                    alignItems: 'center', 
                    padding: '12px 0', 
                    borderTop: '1px solid #f1f5f9',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        검색 필터를 설정하고 데이터를 조회하세요.
                    </div>
                    <div className="qms-action-bar" style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        {canTogglePin && onTogglePin && (
                            <button
                                type="button"
                                className="outline"
                                onClick={onTogglePin}
                                title="좌/우 열고정(Pin) 켜기/끄기"
                                style={{
                                    fontSize: '12.5px',
                                    padding: '6px 10px',
                                    borderColor: pinEnabled ? '#0284c7' : '#cbd5e1',
                                    backgroundColor: pinEnabled ? '#eff6ff' : '#fff',
                                    color: pinEnabled ? '#0369a1' : '#64748b',
                                    fontWeight: 'bold',
                                    borderRadius: '6px',
                                    cursor: 'pointer'
                                }}
                            >
                                📌 열고정 {pinEnabled ? 'ON' : 'OFF'}
                            </button>
                        )}
                        {/* 🎨 색상 범례 팝오버 */}
                        <GridColorLegendPopover 
                            legends={legends}
                            customRules={customRules}
                            onDeleteCustomRule={(idx) => {
                                if (setCustomRules) {
                                    setCustomRules(customRules.filter((_, i) => i !== idx));
                                }
                            }}
                        />

                        {/* ⚙️ 조건부 서식 설정 (관리자 전용) */}
                        {isAdmin && onOpenFormattingModal && (
                            <button
                                type="button"
                                className="outline"
                                onClick={onOpenFormattingModal}
                                style={{
                                    fontSize: '13px',
                                    padding: '8px 14px',
                                    backgroundColor: '#fff',
                                    color: '#475569',
                                    borderColor: '#cbd5e1',
                                    display: 'inline-flex',
                                    alignItems: 'center',
                                    gap: '4px',
                                    fontWeight: 'bold',
                                    borderRadius: '6px',
                                    cursor: 'pointer'
                                }}
                                title="그리드 셀 조건부 서식 규칙 추가/관리"
                            >
                                ⚙️ 서식 설정
                            </button>
                        )}

                        {canViewInbound && (
                            <button 
                                className="outline" 
                                onClick={async () => {
                                    if (!inboundCount || inboundCount === 0) {
                                        alert("조회 내역이 없습니다.");
                                        return;
                                    }
                                    try {
                                        const response = await api.exportInboundExcel(searchParams);
                                        api.downloadBlob(response, "InboundInspection_Export.xlsx");
                                    } catch (e) {
                                        alert("엑셀 다운로드 실패");
                                    }
                                }}
                                style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                            >
                                📊 다운로드
                            </button>
                        )}
                        {canRequestCoa && (
                            <button 
                                className="outline" 
                                onClick={onRequestCoa}
                                style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#2563eb', borderColor: '#3b82f6' }}
                            >
                                📧 성적서 요청
                            </button>
                        )}
                        {canViewCoaHistory && (
                            <button 
                                className="outline" 
                                onClick={onOpenCoaHistory}
                                style={{ fontSize: '14px', padding: '10px 18px', backgroundColor: '#fff', color: '#4f46e5', borderColor: '#6366f1' }}
                                title="성적서 요청 이력 페이지 열기"
                            >
                                📜 성적서 요청 이력
                            </button>
                        )}
                    </div>
                </div>
            </div>

            {/* 소형 화면(<=1366px) 및 모바일 1줄 핵심 검색어 + 상세 필터 토글 */}
            {isCompactViewport && (
                <div className="compact-filter-bar">
                    <input
                        type="text"
                        placeholder="🔍 품목코드 또는 제품명 빠른 검색..."
                        value={searchParams.productName || searchParams.itemCode || ''}
                        onChange={(e) => setSearchParams(prev => ({ ...prev, productName: e.target.value, itemCode: '' }))}
                        onKeyDown={(e) => e.key === 'Enter' && onSearch()}
                        style={{ flex: 1, minWidth: 0, padding: '7px 10px', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px' }}
                    />
                    <button
                        type="button"
                        className="primary"
                        onClick={onSearch}
                        style={{ padding: '7px 12px', fontSize: '12.5px', fontWeight: 700, whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                        🔍 조회
                    </button>
                    <button
                        type="button"
                        className="compact-filter-toggle-btn"
                        onClick={() => setMobileFilterOpen(prev => !prev)}
                    >
                        <span>🔍 검색 조건 {mobileFilterOpen ? '접기 ▲' : '펼치기 ▼'}</span>
                    </button>
                </div>
            )}

            {/* 검색 필터 그리드 (제품코드 마스터 표준 규격) */}
            {(!isCompactViewport || mobileFilterOpen) && (
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    {/* 1. 입고 기간 (날짜 + ⚡빠른선택) */}
                    <div style={{ gridColumn: isCompactViewport ? 'span 1' : 'span 2', minWidth: 'min(420px, 100%)' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'flex', alignItems: 'center', gap: '4px', margin: 0 }}>🗓️ 입고 기간</label>
                            {renderPresetButtons()}
                        </div>
                        <div style={{ display: 'flex', gap: '5px', alignItems: 'center' }}>
                            <input 
                                type="date" 
                                value={searchParams.startDate || ''} 
                                onChange={e => setSearchParams(prev => ({ ...prev, startDate: e.target.value }))} 
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} 
                            />
                            <span style={{ color: '#94a3b8' }}>~</span>
                            <input 
                                type="date" 
                                value={searchParams.endDate || ''} 
                                onChange={e => setSearchParams(prev => ({ ...prev, endDate: e.target.value }))} 
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} 
                            />
                        </div>
                    </div>

                    {/* 2. 품목코드 + 🔍 돋보기 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏷️ 품목코드</label>
                        <div style={{ display: 'flex', gap: '5px' }}>
                            <input
                                type="text"
                                placeholder="코드 검색"
                                value={searchParams.itemCode || ''}
                                onChange={handleChange('itemCode')}
                                onKeyDown={(e) => e.key === 'Enter' && onSearch()}
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                            <button 
                                type="button" 
                                onClick={() => setShowSearchPopup(true)} 
                                style={{ padding: '0 10px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', cursor: 'pointer' }} 
                                title="품목 상세 검색"
                            >
                                🔍
                            </button>
                        </div>
                    </div>

                    {/* 3. 제품명 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📦 제품명</label>
                        <input
                            type="text"
                            placeholder="제품명 검색"
                            value={searchParams.productName || ''}
                            onChange={handleChange('productName')}
                            onKeyDown={(e) => e.key === 'Enter' && onSearch()}
                            style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                        />
                    </div>

                    {/* 4. 제조사명 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏭 제조사명</label>
                        <input
                            type="text"
                            placeholder="제조사 검색"
                            value={searchParams.manufacturer || ''}
                            onChange={handleChange('manufacturer')}
                            onKeyDown={(e) => e.key === 'Enter' && onSearch()}
                            style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                        />
                    </div>

                    {/* 5. LOT 번호 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔢 LOT 번호</label>
                        <input
                            type="text"
                            placeholder="LOT 번호"
                            value={searchParams.lotNumber || ''}
                            onChange={handleChange('lotNumber')}
                            onKeyDown={(e) => e.key === 'Enter' && onSearch()}
                            style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                        />
                    </div>

                    {/* 6. 입고번호 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🆔 입고번호</label>
                        <input
                            type="text"
                            placeholder="GRN-YYYYMMDD-XXX"
                            value={searchParams.grnNumber || ''}
                            onChange={handleChange('grnNumber')}
                            onKeyDown={(e) => e.key === 'Enter' && onSearch()}
                            style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                        />
                    </div>

                    {/* 7. 입고검사 상태 필터 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🚩 입고검사 상태</label>
                        <select
                            value={searchParams.excludeStatus || ''}
                            onChange={handleChange('excludeStatus')}
                            style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff', height: '37px' }}
                        >
                            <option value="">전체 보기</option>
                            <option value="검사 대기">검사 대기</option>
                            <option value="검사 중">검사 중</option>
                            <option value="검사 완료">검사 완료</option>
                            <option value="STEP5_FINAL_COMPLETE">진행 중인 것만 (5단계 제외)</option>
                        </select>
                    </div>
                </div>
                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '14px', paddingTop: '12px', borderTop: '1px solid #f1f5f9' }}>
                    <button
                        type="button"
                        className="outline"
                        onClick={onReset}
                        style={{ padding: '8px 16px', fontSize: '13.5px', whiteSpace: 'nowrap' }}
                    >
                        ♻️ 초기화
                    </button>
                    <button
                        type="button"
                        className="primary"
                        onClick={onSearch}
                        style={{ backgroundColor: '#2563eb', padding: '8px 22px', fontWeight: 'bold', fontSize: '13.5px', whiteSpace: 'nowrap' }}
                    >
                        🔍 조회
                    </button>
                </div>
            </div>
            )}

            {showSearchPopup && (
                <ProductSearchPopup 
                    onClose={() => setShowSearchPopup(false)}
                    onSelect={(p) => {
                        setSearchParams(prev => ({ ...prev, itemCode: p.itemCode, productName: p.productName }));
                        setShowSearchPopup(false);
                    }}
                />
            )}
        </Box>
    );
};

export default QualitySearchFilter;
