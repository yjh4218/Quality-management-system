/**
 * @fileoverview 입고 품질 관리 메인 페이지 컴포넌트
 * @description WMS 입고 건별 성적서(COA) 업로드/삭제, 일괄 저장, 검사 기준 설정,
 * 보관검체 라벨 출력, COA 일괄 요청 미리보기 및 상세 드로어(QualityDetailDrawer)를 제공합니다.
 * 핵심 비즈니스 상태 및 API 호출은 `useQualityManagement` 훅에 위임하며,
 * MDI 환경에서 `useGridTabRecovery` 및 `useGridStatePersistence`로 탭 전환 시 그리드 레이아웃과 컬럼 상태를 유지합니다.
 * 스타일은 Tailwind 미사용 정책에 따라 인라인 스타일 및 MUI Backdrop/AG-Grid 테마를 사용합니다.
 * @api getInboundData, updateInboundData, getInboundHistory, uploadCoaFile, triggerWmsFetch, getManufacturers
 * @related useQualityManagement, QualitySearchFilter, QualityDetailDrawer, CoaRequestPreviewModal, InspectionGradeCriteriaModal, useGridTabRecovery
 */

import React, { useState, useEffect, useMemo, useRef } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { Backdrop, CircularProgress } from '@mui/material';
import QualitySearchFilter from './components/QualitySearchFilter';
import QualityDetailDrawer from './components/QualityDetailDrawer';
import CoaRequestPreviewModal from './components/CoaRequestPreviewModal';
import ControlSampleLabelModal from './components/ControlSampleLabelModal';
import GridConditionalFormattingModal from './components/common/GridConditionalFormattingModal';
import PortalSelectCellEditor from './components/common/PortalSelectCellEditor';
import InspectionGradeCriteriaModal from './components/InspectionGradeCriteriaModal';
import api, {
    getInboundData,
    updateInboundData,
    getInboundHistory,
    uploadCoaFile,
    triggerWmsFetch,
    getManufacturers
} from './api';

import { useQualityManagement } from './hooks/useQualityManagement';
import { usePermissions } from './usePermissions';
import useGridTabRecovery from './hooks/useGridTabRecovery';
import useGridStatePersistence from './hooks/useGridStatePersistence';
import useResponsiveGridColumns from './hooks/useResponsiveGridColumns';
import { getInspectionLevelMeta } from './constants/inspectionLevel';
import CommonLoadingView from './components/common/CommonLoadingView';
import { useFileNames } from './utils/fileNames';

const QUALITY_LEGENDS = [
    {
        title: '입고 품질 상태 기본 규칙',
        items: [
            { label: '5단계 최종 완료', desc: '모든 검사 및 승인이 종결된 입고 건', bg: '#f0f0f0', text: '#666666', border: '#cbd5e1' },
            { label: '날짜 순서 논리 오류', desc: '성적서 판정일 또는 품질 결정일 순서 모순 행', bg: '#fff4f4', text: '#dc2626', border: '#fca5a5' },
            { label: '제조사 전용 작성 구역', desc: '제조사가 직접 업로드/입력해야 하는 컬럼 구역', bg: '#e8f5e9', text: '#166534', border: '#86efac' },
            { label: '반품 / 불합격 판정', desc: '입고 검사 단계에서 반품 또는 불합격 처리된 건', bg: '#fee2e2', text: '#b91c1c', border: '#fca5a5' }
        ]
    }
];

const QUALITY_FORMATTABLE_COLUMNS = [
    { field: 'overallStatus', headerName: '입고 검사 상태' },
    { field: 'grnNumber', headerName: '입고번호' },
    { field: 'inboundDate', headerName: '입고일자' },
    { field: 'itemCode', headerName: '품목코드' },
    { field: 'productName', headerName: '제품명' },
    { field: 'manufacturer', headerName: '제조사' },
    { field: 'lotNumber', headerName: 'LOT 번호' },
    { field: 'inboundInspectionStatus', headerName: '입고검사 단계' },
    { field: 'inboundInspectionResult', headerName: '입고 검사 결과' }
];

/**
 * 입고 품질 관리 페이지 컴포넌트
 * @param {Object} props
 * @param {Object} props.user - 현재 로그인한 사용자 정보
 * @param {Object} [props.navigationData] - 타 화면에서 전달된 네비게이션 파라미터
 * @param {Function} [props.onNavigated] - 네비게이션 처리 완료 콜백
 * @param {Function} [props.onNavigate] - 타 페이지 이동 핸들러
 * @param {boolean} [props.isActive=true] - MDI 탭 활성 여부 (그리드 복구 트리거)
 * @returns {JSX.Element} 입고 품질 관리 검색/그리드/드로어/모달 UI
 */
const QualityManagementPage = ({ user, navigationData, onNavigated, onNavigate, isActive = true }) => {
    const [isFormattingModalOpen, setIsFormattingModalOpen] = useState(false);
    const [customRules, setCustomRules] = useState(() => {
        try {
            const saved = localStorage.getItem('quality_grid_custom_rules');
            return saved ? JSON.parse(saved) : [];
        } catch {
            return [];
        }
    });

    /**
     * 사용자 정의 조건부 서식 규칙을 상태와 localStorage에 저장합니다.
     * @param {Array<Object>} newRules - 저장할 조건부 서식 규칙 배열
     */
    /**
     * 사용자 지정 조건부 서식 규칙을 상태와 localStorage에 저장한다.
     * @param {Array<object>} newRules - 저장할 서식 규칙 목록
     */
    const handleSaveCustomRules = (newRules) => {
        // 1. 상태 반영 및 브라우저 로컬 스토리지 영속화
        setCustomRules(newRules);
        localStorage.setItem('quality_grid_custom_rules', JSON.stringify(newRules));
    };

    /**
     * 특정 필드 값에 매칭되는 사용자 정의 조건부 서식 스타일을 반환합니다.
     * @param {string} field - 그리드 컬럼 필드명
     * @param {*} value - 셀 값
     * @param {Object|null} [fallbackStyle=null] - 기본 스타일 객체
     * @returns {Object|null} 병합된 셀 스타일 객체
     */
    /**
     * 셀 필드와 값에 일치하는 조건부 서식 스타일을 반환한다.
     * @param {string} field - 그리드 컬럼 필드명
     * @param {*} value - 셀 현재 값
     * @param {object|null} fallbackStyle - 매칭 규칙이 없을 때 사용할 기본 스타일
     * @returns {object|null} 적용할 인라인 스타일 객체
     */
    const getCellStyle = (field, value, fallbackStyle = null) => {
        // 1. 사용자 규칙 미존재 시 기본 스타일 반환
        if (!customRules || customRules.length === 0) return fallbackStyle;
        // 2. 필드명과 조건 연산자에 맞는 첫 번째 규칙 탐색
        const matchedRule = customRules.find(rule => {
            if (rule.field !== field) return false;
            const strVal = String(value ?? '').trim().toLowerCase();
            const targetVal = String(rule.value ?? '').trim().toLowerCase();
            if (rule.operator === 'equals') return strVal === targetVal;
            if (rule.operator === 'contains') return strVal.includes(targetVal);
            if (rule.operator === 'startsWith') return strVal.startsWith(targetVal);
            if (rule.operator === 'endsWith') return strVal.endsWith(targetVal);
            return false;
        });

        if (matchedRule) {
            return {
                ...(fallbackStyle || {}),
                backgroundColor: matchedRule.bg || matchedRule.bgColor,
                color: matchedRule.text || matchedRule.textColor,
                fontWeight: 'bold'
            };
        }
        return fallbackStyle;
    };
    const {
        gridRef,
        rowData,
        setRowData,
        isDrawerOpen,
        setIsDrawerOpen,
        selectedInbound,
        setSelectedInbound,
        history,
        activeTab,
        setActiveTab,
        searchParams,
        setSearchParams,
        manufacturers,
        isAdmin,
        isInternalQuality,
        isManufacturer,
        overallStatusMap,
        getFullUrl,
        getCleanFileName,
        getInitialDates,
        fetchInboundData,
        handleSync,
        onCellValueChanged,
        handleBatchSave,
        handleRowAction,
        handleFileUpload,
        handleRemoveCoaFile,
        uploadingCoaKey,
        uploadProgressRef,
        changedRows,
        handleExcelImport,
        handleDownloadTemplate,
        handleRequestCoa,
        handleCoaSend,
        isCoaPreviewOpen,
        setIsCoaPreviewOpen,
        coaPreviewData,
        isLoading,
        isLabelModalOpen,
        setIsLabelModalOpen,
        labelInboundId,
        handleOpenLabelModal,
        nonConformingStats,
        fetchNonConformingStats,
        tightenedOnlyFilter,
        setTightenedOnlyFilter
    } = useQualityManagement(user, navigationData, onNavigated);

    const { canEdit: canEditMenu } = usePermissions(user);
    const { getAccessProps } = usePermissions(user);
    const canApproveQuality = !getAccessProps('quality', 'APPROVE').disabled;
    const canRequestCoa = !isManufacturer && !getAccessProps('quality', 'SEND_MAIL').disabled;
    const canViewCoaHistory = !getAccessProps('quality', 'VIEW').disabled
        || (!isManufacturer && !getAccessProps('coaHistory', 'VIEW').disabled);
    const canConfigureCriteria = !isManufacturer && (
        isAdmin ||
        canEditMenu('quality')
    );

    const [isStatsExpanded, setIsStatsExpanded] = useState(false);
    const [isCriteriaModalOpen, setIsCriteriaModalOpen] = useState(false);

    const displayedRowData = useMemo(() => {
        if (!tightenedOnlyFilter) return rowData;
        return rowData.filter(r => r.inspectionLevel === 'TIGHTENED');
    }, [rowData, tightenedOnlyFilter]);

    useGridTabRecovery(gridRef, isActive, { rowData: displayedRowData });
    const fileNamesVersion = useFileNames();
    useEffect(() => {
        gridRef.current?.api?.refreshCells({ force: true });
    }, [fileNamesVersion, gridRef]);
    const { saveColumnState } = useGridStatePersistence(gridRef, 'qms_grid_col_state_quality');

    // Register global refresh function for child components (like Drawer) to use
    useEffect(() => {
        window.__QMS_REFRESH_QUALITY__ = fetchInboundData;
        return () => { delete window.__QMS_REFRESH_QUALITY__; };
    }, [fetchInboundData]);


    /**
     * 그리드 내 성적서(COA) 첨부 셀 렌더러 (드래그&드롭 업로드 및 파일 목록/삭제 지원)
     * @param {Object} p - AG-Grid 셀 렌더러 파라미터
     * @param {string} field - 성적서 URL 필드명
     * @param {string} labelKr - 성적서 항목 한글명
     * @returns {JSX.Element} COA 파일 업로드/미리보기 셀 UI
     */
    const renderCoaCell = (p, field, labelKr) => {
        const urls = p.data[field] && typeof p.data[field] === 'string'
            ? p.data[field].split(',').map(u => u.trim()).filter(Boolean)
            : [];
        const canEditCell = (isManufacturer || isInternalQuality || isAdmin) && p.data.overallStatus !== 'STEP5_FINAL_COMPLETE';
        const isCellUploading = uploadingCoaKey === `${p.data.id}:${field}`;

        const handleDrop = (e) => {
            if (!canEditCell || isCellUploading) return;
            e.preventDefault();
            e.stopPropagation();
            if (e.dataTransfer?.files?.length > 0) {
                handleFileUpload(e, p.data, field);
            }
        };

        return (
            <div
                style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: '6px',
                    height: '100%',
                    width: '100%',
                    overflow: 'hidden'
                }}
                onClick={e => e.stopPropagation()}
                onDragOver={e => { if (canEditCell && !isCellUploading) { e.preventDefault(); e.stopPropagation(); } }}
                onDrop={handleDrop}
            >
                {isCellUploading ? (
                    <span
                        style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '5px',
                            padding: '0 10px',
                            height: '26px',
                            borderRadius: '999px',
                            backgroundColor: '#eff6ff',
                            border: '1px solid #bfdbfe',
                            color: '#1d4ed8',
                            fontSize: '11.5px',
                            fontWeight: 700,
                            whiteSpace: 'nowrap'
                        }}
                    >
                        <CircularProgress size={14} thickness={5} />
                        <span>업로드 중{uploadProgressRef.current > 0 ? ` ${uploadProgressRef.current}%` : '...'}</span>
                    </span>
                ) : urls.length > 0 ? (
                    <>
                        <button
                            type="button"
                            onClick={(e) => {
                                e.stopPropagation();
                                window.open(getFullUrl(urls[0]), '_blank');
                            }}
                            title={urls.map(getCleanFileName).join(', ')}
                            style={{
                                height: '26px',
                                padding: '0 10px',
                                borderRadius: '999px',
                                backgroundColor: '#f0fdf4',
                                border: '1px solid #bbf7d0',
                                color: '#15803d',
                                fontSize: '11.5px',
                                fontWeight: 700,
                                cursor: 'pointer',
                                display: 'inline-flex',
                                alignItems: 'center',
                                gap: '4px',
                                whiteSpace: 'nowrap',
                                flexShrink: 0
                            }}
                        >
                            <span>📄 보기{urls.length > 1 ? ` (${urls.length})` : ''}</span>
                        </button>
                        {canEditCell && (
                            <>
                                <label
                                    className="coa-icon-btn"
                                    title={`${labelKr} 교체 (PDF/이미지, 최대 10MB)`}
                                    onClick={e => e.stopPropagation()}
                                >
                                    ↻
                                    <input
                                        type="file"
                                        hidden
                                        accept=".pdf,image/*"
                                        disabled={isCellUploading}
                                        onChange={e => {
                                            e.stopPropagation();
                                            handleFileUpload(e, p.data, field, { replaceIndex: 0 });
                                        }}
                                    />
                                </label>
                                <button
                                    type="button"
                                    className="coa-icon-btn danger"
                                    title={`${labelKr} 삭제`}
                                    onClick={(e) => {
                                        e.stopPropagation();
                                        if (window.confirm(`이 ${labelKr} 파일을 삭제하시겠습니까?`)) {
                                            handleRemoveCoaFile(p.data, field, 0);
                                        }
                                    }}
                                >
                                    ×
                                </button>
                            </>
                        )}
                    </>
                ) : canEditCell ? (
                    <label
                        className="coa-upload-pill"
                        title="PDF/이미지 클릭 또는 드래그 업로드 (최대 10MB)"
                        onClick={e => e.stopPropagation()}
                    >
                        <span>↑ 업로드</span>
                        <input
                            type="file"
                            hidden
                            accept=".pdf,image/*"
                            disabled={isCellUploading}
                            onChange={e => {
                                e.stopPropagation();
                                handleFileUpload(e, p.data, field);
                            }}
                        />
                    </label>
                ) : (
                    <span
                        style={{
                            padding: '0 10px',
                            height: '24px',
                            borderRadius: '999px',
                            backgroundColor: '#f1f5f9',
                            color: '#64748b',
                            fontSize: '11px',
                            fontWeight: 600,
                            display: 'inline-flex',
                            alignItems: 'center',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        미등록
                    </span>
                )}
            </div>
        );
    };

    const getRowClass = React.useCallback((params) => {
        if (params?.data?.id && changedRows.has(params.data.id)) {
            return 'row-dirty-yellow';
        }
        const inboundDateStr = params.data.inboundDate ? params.data.inboundDate.split('T')[0] : null;
        if (!inboundDateStr) return '';

        const inboundDate = new Date(inboundDateStr);
        const coaDate = params.data.coaDecisionDate ? new Date(params.data.coaDecisionDate) : null;
        const qualityDate = params.data.qualityDecisionDate ? new Date(params.data.qualityDecisionDate) : null;

        if (coaDate && coaDate > inboundDate) return 'row-alert-red';
        if (qualityDate && qualityDate < inboundDate) return 'row-alert-red';
        return '';
    }, [changedRows]);

    const colDefs = useMemo(() => [
        {
            field: "overallStatus",
            headerName: "입고 검사 상태",
            width: 200,
            pinned: 'left',
            checkboxSelection: true,
            headerCheckboxSelection: true,
            valueFormatter: p => overallStatusMap[p.value] || p.value,
            cellStyle: p => getCellStyle('overallStatus', p.value, { fontWeight: 'bold', backgroundColor: '#f0f0f0', color: '#666' }),
            cellRenderer: p => {
                const label = overallStatusMap[p.value] || p.value;
                return <span>{label}</span>;
            }
        },
        { field: "grnNumber", headerName: "입고번호", width: 180, pinned: 'left', sortable: true, filter: true, cellStyle: p => getCellStyle('grnNumber', p.value) },
        {
            field: "inspectionLevel",
            headerName: "검수 등급",
            width: 125,
            pinned: 'left',
            sortable: true,
            filter: true,
            cellRenderer: p => {
                const meta = getInspectionLevelMeta(p.value);
                const tip = p.data?.recentDefectReason
                    ? `최근 부적합(${p.data.recentDefectDate || '-'}): ${p.data.recentDefectReason}`
                    : meta.shortLabel;
                return (
                    <span
                        title={tip}
                        style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            padding: '2px 8px',
                            borderRadius: '999px',
                            fontSize: '11px',
                            fontWeight: '700',
                            backgroundColor: meta.bg,
                            color: meta.color,
                            border: `1px solid ${meta.border}`,
                            lineHeight: 1.4
                        }}
                    >
                        {meta.label}
                    </span>
                );
            }
        },
        { field: "inboundDate", headerName: "입고일자", width: 140, pinned: 'left', valueFormatter: p => p.value?.split('T')[0], cellStyle: p => getCellStyle('inboundDate', p.value) },
        { field: "itemCode", headerName: "품목코드", filter: true, width: 130, pinned: 'left', cellStyle: p => getCellStyle('itemCode', p.value) },
        { field: "productName", headerName: "제품명", filter: true, width: 200, pinned: 'left', cellStyle: p => getCellStyle('productName', p.value) },
        { field: "manufacturer", headerName: "제조사", filter: true, width: 130, cellStyle: p => getCellStyle('manufacturer', p.value) },
        { field: "quantity", headerName: "입고수량", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
        { field: "lotNumber", headerName: "LOT 번호", width: 140, cellStyle: p => getCellStyle('lotNumber', p.value) },
        { field: "expirationDate", headerName: "사용기한", width: 120 },
        {
            headerName: '품질 담당자 영역',
            headerClass: 'quality-group-header',
            children: [
                {
                    field: "inboundInspectionStatus",
                    headerName: "입고검사 단계",
                    width: 150,
                    headerClass: 'quality-header-left',
                    cellClass: 'quality-cell-left',
                    valueFormatter: p => p.value || '검사 대기',
                    editable: params => (isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellEditor: PortalSelectCellEditor,
                    cellEditorParams: { values: ['검사 대기', '검사 중', '검사 완료', '반품'] },
                    cellStyle: params => {
                        const fallback = params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : (params.value === '반품' ? { color: 'red', fontWeight: 'bold' } : null);
                        return getCellStyle('inboundInspectionStatus', params.value, fallback);
                    }
                },
                {
                    field: "inboundInspectionResult",
                    headerName: "입고 검사 결과",
                    width: 150,
                    headerClass: 'quality-header',
                    valueFormatter: p => p.value || '판정 중',
                    editable: params => (isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellEditor: PortalSelectCellEditor,
                    cellEditorParams: { values: ['판정 중', '적합', '부적합'] },
                    cellStyle: params => {
                        const fallback = params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null;
                        return getCellStyle('inboundInspectionResult', params.value, fallback);
                    }
                },
                {
                    field: "controlSampleStatus",
                    headerName: "관리품 확인",
                    width: 120,
                    headerClass: 'quality-header',
                    valueFormatter: p => p.value || '검사 대기',
                    editable: params => (isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellEditor: PortalSelectCellEditor,
                    cellEditorParams: { values: ['검사 대기', '검사 중', '검사 완료'] },
                    cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null
                },
                {
                    field: "finalInspectionResult",
                    headerName: "완제품 검사 결과",
                    width: 130,
                    headerClass: 'quality-header',
                    valueFormatter: p => p.value || '판정 중',
                    editable: params => (isInternalQuality || isAdmin) && canApproveQuality && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellEditor: PortalSelectCellEditor,
                    cellEditorParams: { values: ['판정 중', '적합', '부적합'] },
                    cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null
                },
                {
                    field: "qualityDecisionDate",
                    headerName: "품질 적합 판정일",
                    width: 150,
                    headerClass: 'quality-header-right',
                    cellClass: 'quality-cell-right',
                    valueFormatter: p => p.value || '-',
                    editable: params => (isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellEditor: 'agDateStringCellEditor',
                    cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null
                }
            ]
        },
        {
            headerName: '제조사 영역',
            headerClass: 'manufacturer-group-header',
            children: [
                {
                    field: "specificGravity",
                    headerName: "비중값",
                    width: 90,
                    headerClass: 'manufacturer-header-left',
                    cellClass: 'manufacturer-cell-left',
                    editable: params => (isManufacturer || isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null,
                    valueFormatter: p => p.value != null ? Number(p.value).toLocaleString(undefined, { minimumFractionDigits: 3, maximumFractionDigits: 3 }) : ''
                },
                {
                    field: "testReportNumbers",
                    headerName: "시험성적서 번호",
                    width: 150,
                    headerClass: 'manufacturer-header',
                    editable: params => (isManufacturer || isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    tooltipField: "testReportNumbers",
                    cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null,
                    valueFormatter: p => p.value ? p.value.split(',').join(', ') : ''
                },
                {
                    headerName: "COA (국문)",
                    headerTooltip: "PDF/이미지 업로드 (최대 10MB)",
                    width: 205,
                    headerClass: 'manufacturer-header',
                    onCellClicked: (params) => { params.event.stopPropagation(); },
                    cellRenderer: p => renderCoaCell(p, 'coaFileUrl', '국문 COA')
                },
                {
                    headerName: "COA (영문)",
                    headerTooltip: "PDF/이미지 업로드 (최대 10MB)",
                    width: 205,
                    headerClass: 'manufacturer-header',
                    onCellClicked: (params) => { params.event.stopPropagation(); },
                    cellRenderer: p => renderCoaCell(p, 'coaFileUrlEng', '영문 COA')
                },
                {
                    field: "coaDecisionDate",
                    headerName: "성적서 판정일",
                    width: 120,
                    headerClass: 'manufacturer-header-right',
                    cellClass: 'manufacturer-cell-right',
                    editable: params => (isManufacturer || isInternalQuality || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE',
                    cellEditor: 'agDateCellEditor',
                    cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null
                }
            ]
        },
        { field: "remark", headerName: "비고", flex: 1, minWidth: 150, editable: params => (isInternalQuality || isManufacturer || isAdmin) && params.data.overallStatus !== 'STEP5_FINAL_COMPLETE', cellStyle: params => params.data.overallStatus === 'STEP5_FINAL_COMPLETE' ? { backgroundColor: '#f0f0f0', color: '#666' } : null },
        {
            headerName: "라벨 출력",
            width: 110,
            pinned: 'right',
            cellRenderer: params => (
                <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', height: '100%' }}>
                    <button
                        onClick={(e) => {
                            e.stopPropagation();
                            handleOpenLabelModal(params.data.id);
                        }}
                        className="small-btn primary"
                        style={{
                            padding: '4px 10px',
                            fontSize: '11px',
                            fontWeight: 'bold',
                            backgroundColor: '#4f46e5',
                            color: 'white',
                            borderRadius: '6px',
                            border: 'none',
                            cursor: 'pointer',
                            display: 'flex',
                            alignItems: 'center',
                            gap: '4px'
                        }}
                        title="관리품(보관 검체) 보관 라벨 인쇄"
                    >
                        <span>🏷️</span>
                        <span>라벨</span>
                    </button>
                </div>
            )
        }
    ], [isInternalQuality, isManufacturer, isAdmin, canApproveQuality, customRules, handleOpenLabelModal, uploadingCoaKey, handleRemoveCoaFile]);

    const defaultColDef = useMemo(() => ({
        sortable: true,
        resizable: true
    }), []);

    const { processedColumnDefs, pinEnabled, canTogglePin, togglePin } = useResponsiveGridColumns(colDefs);

    const updateDetailField = async (field, value) => {
        if (!selectedInbound) return;

        // Prevent auto-save attempting to hit the backend if user has no edit rights at all
        if (!isInternalQuality && !isAdmin && !isManufacturer) return;

        const updated = { ...selectedInbound, [field]: value };
        setSelectedInbound(updated);
        try {
            const res = await updateInboundData(selectedInbound.id, updated);
            if (res.data) {
                setRowData(prev => prev.map(row => row.id === res.data.id ? res.data : row));
                const gridApi = gridRef.current?.api;
                if (gridApi) {
                    const node = gridApi.getRowNode(String(res.data.id));
                    if (node) node.setSelected(true);
                }
            }
        } catch (error) {
            import('react-toastify').then(({ toast }) => toast.error("수정 실패"));
        }
    };

    return (
        <div className="qms-page-root" style={{ padding: '20px', height: '100%', display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>
            <style>{`
                /* Quality Area */
                .quality-group-header {
                    background-color: #e6f7ff !important;
                    border-top: 2px solid #1890ff !important;
                    border-left: 2px solid #1890ff !important;
                    border-right: 2px solid #1890ff !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .quality-header {
                    background-color: #e6f7ff !important;
                    border-bottom: 2px solid #1890ff !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .quality-header-left {
                    background-color: #e6f7ff !important;
                    border-bottom: 2px solid #1890ff !important;
                    border-left: 2px solid #1890ff !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .quality-header-right {
                    background-color: #e6f7ff !important;
                    border-bottom: 2px solid #1890ff !important;
                    border-right: 2px solid #1890ff !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .quality-cell-left { border-left: 2px solid #1890ff !important; }
                .quality-cell-right { border-right: 2px solid #1890ff !important; }

                /* Manufacturer Area */
                .manufacturer-group-header {
                    background-color: #e8f5e9 !important;
                    border-top: 2px solid #28a745 !important;
                    border-left: 2px solid #28a745 !important;
                    border-right: 2px solid #28a745 !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .manufacturer-header {
                    background-color: #e8f5e9 !important;
                    border-bottom: 2px solid #28a745 !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .manufacturer-header-left {
                    background-color: #e8f5e9 !important;
                    border-bottom: 2px solid #28a745 !important;
                    border-left: 2px solid #28a745 !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .manufacturer-header-right {
                    background-color: #e8f5e9 !important;
                    border-bottom: 2px solid #28a745 !important;
                    border-right: 2px solid #28a745 !important;
                    color: #000 !important;
                    font-weight: bold;
                }
                .manufacturer-cell-left { border-left: 2px solid #28a745 !important; }
                .manufacturer-cell-right { border-right: 2px solid #28a745 !important; }

                /* Center Text in Headers and allow wrapping */
                .ag-header-group-cell-label {
                    justify-content: center !important;
                }
                .ag-header-cell-label {
                    justify-content: center !important;
                    white-space: normal !important;
                    text-align: center;
                    line-height: 1.2;
                }

                /* Highlight logically flawed sequence dates in red */
                .row-alert-red .ag-cell {
                    color: #d32f2f !important;
                    font-weight: bold;
                }
                /* Highlight unsaved modified rows in bright soft yellow */
                .row-dirty-yellow,
                .row-dirty-yellow .ag-cell {
                    background-color: #fef9c3 !important;
                }
                .row-dirty-yellow .ag-cell:first-child {
                    border-left: 3px solid #eab308 !important;
                }
            `}</style>
            <QualitySearchFilter
                searchParams={searchParams}
                setSearchParams={setSearchParams}
                onSearch={fetchInboundData}
                onRequestCoa={handleRequestCoa}
                canRequestCoa={canRequestCoa}
                canViewCoaHistory={canViewCoaHistory}
                onOpenCoaHistory={() => onNavigate && onNavigate('coaHistory')}
                onReset={() => {
                    const initD = getInitialDates();
                    setSearchParams({ startDate: initD.start, endDate: initD.end, itemCode: '', productName: '', lotNumber: '', manufacturer: '', excludeStatus: 'STEP5_FINAL_COMPLETE', grnNumber: '' });
                }}
                onSync={handleSync}
                onBatchSave={handleBatchSave}
                onExcelImport={handleExcelImport}
                onDownloadTemplate={handleDownloadTemplate}
                isInternalQuality={isInternalQuality}
                manufacturers={manufacturers}
                canViewInbound={true}
                inboundCount={rowData.length}
                isAdmin={isAdmin}
                customRules={customRules}
                setCustomRules={handleSaveCustomRules}
                onOpenFormattingModal={() => setIsFormattingModalOpen(true)}
                legends={QUALITY_LEGENDS}
                pinEnabled={pinEnabled}
                canTogglePin={canTogglePin}
                onTogglePin={togglePin}
                dirtyCount={changedRows.size}
            />

            {/* [Phase 3] 검수 등급 기준 설정 & 부적합 제품 통계 현황 패널 */}
            {canConfigureCriteria && !nonConformingStats?.summary && (
                <div style={{
                    marginBottom: '12px',
                    backgroundColor: '#ffffff',
                    borderRadius: '12px',
                    border: '1px solid #e2e8f0',
                    padding: '10px 16px',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    boxShadow: '0 1px 3px rgba(0,0,0,0.05)'
                }}>
                    <span style={{ fontSize: '13px', fontWeight: '800', color: '#1e293b' }}>
                        📊 검수 등급 기준 및 부적합 점검 설정
                    </span>
                    <button
                        type="button"
                        onClick={() => setIsCriteriaModalOpen(true)}
                        style={{
                            padding: '5px 12px', borderRadius: '8px', fontSize: '12px', fontWeight: '700',
                            backgroundColor: '#eff6ff', color: '#1d4ed8', border: '1px solid #bfdbfe', cursor: 'pointer'
                        }}
                    >
                        ⚙️ 검수 등급 기준 설정
                    </button>
                </div>
            )}

            {/* [Phase 1] 부적합 제품 통계 & 집중 점검 현황 요약 패널 */}
            {nonConformingStats?.summary && (
                <div style={{
                    marginBottom: '12px',
                    backgroundColor: '#ffffff',
                    borderRadius: '12px',
                    border: '1px solid #e2e8f0',
                    padding: '12px 16px',
                    boxShadow: '0 1px 3px rgba(0,0,0,0.05)'
                }}>
                    <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
                            <span style={{ fontSize: '13px', fontWeight: '800', color: '#1e293b' }}>
                                📊 부적합 제품 통계 & 집중 점검 현황
                            </span>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                                <span style={{
                                    padding: '4px 10px', borderRadius: '8px', fontSize: '12px', fontWeight: '700',
                                    backgroundColor: '#f8fafc', color: '#334155', border: '1px solid #cbd5e1'
                                }}>
                                    전체 부적합: {nonConformingStats.summary.totalNonConformingCount ?? 0}건 ({nonConformingStats.summary.nonConformingItemCount ?? 0}품목)
                                </span>
                                <button
                                    type="button"
                                    onClick={() => setTightenedOnlyFilter(prev => !prev)}
                                    title="클릭하여 집중 점검 대상 품목만 필터링"
                                    style={{
                                        padding: '4px 12px', borderRadius: '8px', fontSize: '12px', fontWeight: '800',
                                        cursor: 'pointer',
                                        backgroundColor: tightenedOnlyFilter ? '#dc2626' : '#fef2f2',
                                        color: tightenedOnlyFilter ? '#ffffff' : '#dc2626',
                                        border: '1px solid #fca5a5'
                                    }}
                                >
                                    🔴 집중 점검 대상: {nonConformingStats.summary.tightenedItemCount ?? 0}품목 {tightenedOnlyFilter ? '(필터 적용 중 ✕)' : '(클릭 필터)'}
                                </button>
                                <span style={{
                                    padding: '4px 10px', borderRadius: '8px', fontSize: '12px', fontWeight: '700',
                                    backgroundColor: '#f0fdf4', color: '#16a34a', border: '1px solid #86efac'
                                }}>
                                    🟢 간소화 점검 가능: {nonConformingStats.summary.reducedItemCount ?? 0}품목
                                </span>
                            </div>
                        </div>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            {canConfigureCriteria && (
                                <button
                                    type="button"
                                    onClick={() => setIsCriteriaModalOpen(true)}
                                    style={{
                                        padding: '5px 12px', borderRadius: '8px', fontSize: '12px', fontWeight: '700',
                                        backgroundColor: '#eff6ff', color: '#1d4ed8', border: '1px solid #bfdbfe', cursor: 'pointer'
                                    }}
                                >
                                    ⚙️ 검수 등급 기준 설정
                                </button>
                            )}
                            <button
                                type="button"
                                onClick={() => setIsStatsExpanded(prev => !prev)}
                                style={{
                                    padding: '5px 12px', borderRadius: '8px', fontSize: '12px', fontWeight: '700',
                                    backgroundColor: '#f1f5f9', color: '#334155', border: '1px solid #cbd5e1', cursor: 'pointer'
                                }}
                            >
                                {isStatsExpanded ? '▲ 통계 상세 접기' : '▼ 부적합 품목·제조사 통계 보기'}
                            </button>
                        </div>
                    </div>

                    {isStatsExpanded && (
                        <div style={{ marginTop: '12px', paddingTop: '12px', borderTop: '1px solid #e2e8f0', display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '14px', maxHeight: '220px', overflowY: 'auto' }}>
                            <div>
                                <div style={{ fontSize: '12px', fontWeight: '800', color: '#475569', marginBottom: '6px' }}>
                                    부적합 이력 품목 (클릭 시 품목 필터 적용)
                                </div>
                                <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12px' }}>
                                    <thead>
                                        <tr style={{ backgroundColor: '#f8fafc', textAlign: 'left', borderBottom: '1px solid #e2e8f0' }}>
                                            <th style={{ padding: '6px' }}>등급</th>
                                            <th style={{ padding: '6px' }}>품목코드</th>
                                            <th style={{ padding: '6px' }}>제품명</th>
                                            <th style={{ padding: '6px' }}>제조사</th>
                                            <th style={{ padding: '6px' }}>부적합/총입고</th>
                                            <th style={{ padding: '6px' }}>최근 부적합 사유</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        {(nonConformingStats.items || []).slice(0, 20).map(item => {
                                            const meta = getInspectionLevelMeta(item.inspectionLevel);
                                            return (
                                                <tr
                                                    key={item.itemCode}
                                                    onClick={() => {
                                                        setTightenedOnlyFilter(false);
                                                        setSearchParams(prev => ({ ...prev, itemCode: item.itemCode }));
                                                        fetchInboundData();
                                                    }}
                                                    style={{ borderBottom: '1px solid #f1f5f9', cursor: 'pointer' }}
                                                >
                                                    <td style={{ padding: '5px 6px' }}>
                                                        <span style={{ padding: '2px 6px', borderRadius: '6px', fontSize: '11px', fontWeight: '700', backgroundColor: meta.bg, color: meta.color, border: `1px solid ${meta.border}` }}>
                                                            {meta.label}
                                                        </span>
                                                    </td>
                                                    <td style={{ padding: '5px 6px', fontFamily: 'monospace', fontWeight: '700' }}>{item.itemCode}</td>
                                                    <td style={{ padding: '5px 6px' }}>{item.productName}</td>
                                                    <td style={{ padding: '5px 6px' }}>{item.manufacturer}</td>
                                                    <td style={{ padding: '5px 6px', fontWeight: '700', color: '#dc2626' }}>
                                                        {item.nonConformingCount} / {item.totalCount} ({item.defectRate}%)
                                                    </td>
                                                    <td style={{ padding: '5px 6px', color: '#475569' }}>
                                                        {item.recentDefectDate} · {item.recentDefectReason}
                                                    </td>
                                                </tr>
                                            );
                                        })}
                                        {(!nonConformingStats.items || nonConformingStats.items.length === 0) && (
                                            <tr><td colSpan={6} style={{ padding: '10px', textAlign: 'center', color: '#94a3b8' }}>부적합 이력 품목이 없습니다.</td></tr>
                                        )}
                                    </tbody>
                                </table>
                            </div>
                            <div>
                                <div style={{ fontSize: '12px', fontWeight: '800', color: '#475569', marginBottom: '6px' }}>
                                    제조사별 부적합 현황
                                </div>
                                <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12px' }}>
                                    <thead>
                                        <tr style={{ backgroundColor: '#f8fafc', textAlign: 'left', borderBottom: '1px solid #e2e8f0' }}>
                                            <th style={{ padding: '6px' }}>제조사</th>
                                            <th style={{ padding: '6px' }}>부적합/입고</th>
                                            <th style={{ padding: '6px' }}>집중품목</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        {(nonConformingStats.manufacturers || []).slice(0, 15).map(m => (
                                            <tr key={m.manufacturer} style={{ borderBottom: '1px solid #f1f5f9' }}>
                                                <td style={{ padding: '5px 6px', fontWeight: '700' }}>{m.manufacturer}</td>
                                                <td style={{ padding: '5px 6px', color: '#dc2626', fontWeight: '700' }}>
                                                    {m.nonConformingCount}/{m.totalCount} ({m.defectRate}%)
                                                </td>
                                                <td style={{ padding: '5px 6px' }}>{m.tightenedItemCount}개</td>
                                            </tr>
                                        ))}
                                        {(!nonConformingStats.manufacturers || nonConformingStats.manufacturers.length === 0) && (
                                            <tr><td colSpan={3} style={{ padding: '10px', textAlign: 'center', color: '#94a3b8' }}>제조사별 부적합 내역이 없습니다.</td></tr>
                                        )}
                                    </tbody>
                                </table>
                            </div>
                        </div>
                    )}
                </div>
            )}

            <div className="ag-theme-alpine" style={{ position: 'relative', flex: 1, width: '100%', minWidth: 0, maxWidth: '100%', minHeight: '520px', height: '100%', fontSize: '12px' }}>
                {isLoading && isActive && (
                    <CommonLoadingView variant="page" message="데이터를 조회하고 정리하는 중입니다..." />
                )}
                <AgGridReact theme="legacy"
                    domLayout="normal"
                    popupParent={typeof document !== 'undefined' ? document.body : undefined}
                    defaultColDef={defaultColDef}
                    rowHeight={54}
                    ref={gridRef}
                    onColumnResized={saveColumnState}
                    onColumnMoved={saveColumnState}
                    onSortChanged={saveColumnState}
                    rowData={displayedRowData}
                    getRowId={p => String(p.data.id)}
                    columnDefs={processedColumnDefs}
                    getRowClass={getRowClass}
                    rowSelection={{ mode: 'multiRow' }}
                    suppressRowClickSelection={true}
                    onCellValueChanged={onCellValueChanged}
                    onCellDoubleClicked={p => {
                        const colDef = p.colDef;
                        const isEditableCell = typeof colDef?.editable === 'function' ? colDef.editable(p) : Boolean(colDef?.editable);
                        const inlineActionFields = ['coaKoreanUrl', 'coaEnglishUrl', 'labelAction'];
                        if (isEditableCell || inlineActionFields.includes(colDef?.field)) {
                            return;
                        }
                        handleRowAction(p.data);
                    }}
                    pagination={true}
                    singleClickEdit={true}
                    stopEditingWhenCellsLoseFocus={true}
                />
            </div>


            {/* 상세 내역 Drawer */}
            <QualityDetailDrawer
                isOpen={isDrawerOpen}
                onClose={() => setIsDrawerOpen(false)}
                user={user}
                selectedInbound={selectedInbound}
                setSelectedInbound={setSelectedInbound}
                activeTab={activeTab}
                setActiveTab={setActiveTab}
                history={history}
                manufacturers={manufacturers}
                isInternalQuality={isInternalQuality}
                isAdmin={isAdmin}
                isManufacturer={isManufacturer}
                overallStatusMap={overallStatusMap}
                handleFileUpload={handleFileUpload}
                onOpenLabelModal={handleOpenLabelModal}
                handleSave={async () => {
                    try {
                        const res = await updateInboundData(selectedInbound.id, selectedInbound);
                        if (res.data) {
                            setRowData(prev => prev.map(row => row.id === res.data.id ? res.data : row));
                        }
                        import('react-toastify').then(({ toast }) => toast.success("상세 품질 정보가 성공적으로 저장되었습니다."));
                        setIsDrawerOpen(false);
                        fetchInboundData();
                        fetchNonConformingStats();
                    } catch (e) {
                        import('react-toastify').then(({ toast }) => toast.error("저장 실패: " + (e.response?.data?.message || e.message)));
                    }
                }}
                getFullUrl={getFullUrl}
                getCleanFileName={getCleanFileName}
            />
            <CoaRequestPreviewModal
                isOpen={isCoaPreviewOpen}
                onClose={() => setIsCoaPreviewOpen(false)}
                previewData={coaPreviewData}
                onSend={handleCoaSend}
                startDate={searchParams.startDate}
                endDate={searchParams.endDate}
            />
            <ControlSampleLabelModal
                isOpen={isLabelModalOpen}
                onClose={() => setIsLabelModalOpen(false)}
                inboundId={labelInboundId}
            />

            {/* 조건부 서식 설정 모달 (관리자 전용) */}
            <GridConditionalFormattingModal
                isOpen={isFormattingModalOpen}
                onClose={() => setIsFormattingModalOpen(false)}
                columns={QUALITY_FORMATTABLE_COLUMNS}
                rules={customRules}
                legends={QUALITY_LEGENDS}
                gridId="quality_management"
                user={user}
                onSave={handleSaveCustomRules}
            />

            {/* [Phase 2] 검수 등급 기준 동적 설정 모달 */}
            <InspectionGradeCriteriaModal
                isOpen={isCriteriaModalOpen}
                onClose={() => setIsCriteriaModalOpen(false)}
                onSaved={async () => {
                    await Promise.all([fetchInboundData(), fetchNonConformingStats()]);
                }}
            />

            {/* Loading Overlay */}
            <Backdrop
                sx={{ color: '#fff', zIndex: (theme) => theme.zIndex.drawer + 4000 }}
                open={isLoading}
            >
                <CircularProgress color="inherit" />
            </Backdrop>
        </div>
    );
};

export default QualityManagementPage;
