/**
 * @fileoverview 제품코드 마스터 목록 조회 및 관리 페이지 컴포넌트
 * @description AG-Grid 기반 제품 목록 조회, 다중 토큰 검색, 채널 필터링, 조건부 서식,
 * 엑셀 내보내기, 포장공간비율 검증 모달 및 상세 등록/수정 드로어(ProductDrawer)를 제공합니다.
 * MDI 환경에서 `tabStateStore('products')`와 `useGridTabRecovery`, `useGridStatePersistence`를 통해
 * 탭 전환 시 검색 조건·목록 데이터·컬럼 상태를 유지 및 복구합니다.
 * 스타일은 Tailwind 미사용 정책에 따라 인라인 스타일 및 공통 CSS를 사용합니다.
 * @api searchProducts, getProductById, getActiveSalesChannels, exportProductsExcel, downloadBlob
 * @related ProductDrawer, ProductSearchPopup, ProductSpaceRatioCheckModal, tabStateStore, useGridTabRecovery
 */

import React, { useState, useEffect, useMemo, useRef } from 'react';
import { AgGridReact } from 'ag-grid-react';
import ProductDrawer from './ProductDrawer';
import * as api from './api';
import ProductSearchPopup from './ProductSearchPopup';
import { usePermissions } from './usePermissions';
import ProductSpaceRatioCheckModal from './components/ProductSpaceRatioCheckModal';
import { splitSearchTokens, matchesAllTokens } from './utils/searchUtils';
import GridColorLegendPopover from './components/common/GridColorLegendPopover';
import GridConditionalFormattingModal from './components/common/GridConditionalFormattingModal';
import useGridTabRecovery from './hooks/useGridTabRecovery';
import useGridStatePersistence from './hooks/useGridStatePersistence';
import useIsMobile from './hooks/useIsMobile';
import useResponsiveGridColumns from './hooks/useResponsiveGridColumns';
import CommonLoadingView from './components/common/CommonLoadingView';
import { finishLoadingAfterPaint } from './hooks/useDataLoading';
import { getTabState, setTabState } from './utils/tabStateStore';

const PRODUCT_LEGENDS = [
    { label: '필수 정보 미기입 품목', color: '#b91c1c', bg: '#fff4f4', icon: '⚠️', scope: '행 전체', desc: '브랜드/제조사/재활용등급 등 필수 품질 규격 미기입 품목 (연빨강 배경 경고)' },
    { label: '대표 마스터 제품 (M)', color: '#004085', bg: '#f4fbff', icon: 'Ⓜ️', scope: '행 전체', desc: '해당 제품 라인의 기준이 되는 대표 마스터 품목 (연파랑 배경 & 볼드 네이비)' },
    { label: '기획세트 (Planning Set)', color: '#6d28d9', bg: '#f5f3ff', icon: '🎁', scope: '제품구분', desc: '복수 단품들이 결합된 세트 구성 상품' },
    { label: '단일상품 (Single)', color: '#334155', bg: '#f8fafc', icon: '📦', scope: '제품구분', desc: '개별 단품 규격 상품' },
    { label: '체적 상태 (확정/가안)', color: '#15803d', bg: '#dcfce7', icon: '🏷️', scope: '체적 상태', desc: '체적 측정 및 스펙 확정(✅ 확정) 또는 등록 임시(📝 가안)' },
    { label: '포장공간비율 검증 뱃지', color: '#b45309', bg: '#fef3c7', icon: '📐', scope: '비율 검증', desc: '포장공간비율 검증 완료(초록) / 미검증(주황 경고)' }
];

const PRODUCT_FORMATTABLE_COLUMNS = [
    { field: 'brandName', headerName: '브랜드' },
    { field: 'productType', headerName: '제품구분' },
    { field: 'itemCode', headerName: '품목코드' },
    { field: 'productName', headerName: '제품명(한글)' },
    { field: 'englishProductName', headerName: '제품명(영문)' },
    { field: 'manufacturerName', headerName: '제조사' },
    { field: 'shelfLifeMonths', headerName: '사용기한(개월)' },
    { field: 'dimensionsStatus', headerName: '체적 상태' }
];

/**
 * 제품코드 마스터 목록 페이지 컴포넌트
 * @param {Object} props
 * @param {Object} props.user - 현재 로그인한 사용자 정보
 * @param {Object} [props.navigationData] - 타 화면에서 전달된 자동 오픈/브랜드 필터 네비게이션 파라미터
 * @param {Function} [props.onNavigated] - 네비게이션 파라미터 처리 완료 콜백
 * @param {boolean} [props.isActive=true] - MDI 탭 활성 여부 (그리드 레이아웃 복구 트리거)
 * @returns {JSX.Element} 제품 마스터 검색/그리드/드로어 UI
 */
const ProductListPage = ({ user, navigationData, onNavigated, isActive = true }) => {
    // 1. 페이지네이션·권한·반응형 뷰포트 및 AG-Grid 컬럼 상태 영속화 훅 초기화
    const defaultPageSize = 20;
    const { canView, canEdit: canEditProduct, hasPerm, isAdmin } = usePermissions(user);
    const isMobile = useIsMobile(768);
    const isCompactViewport = useIsMobile(1366);
    const [mobileFilterOpen, setMobileFilterOpen] = useState(false);
    const gridRef = useRef(null);
    const { saveColumnState } = useGridStatePersistence(gridRef, 'qms_grid_col_state_products');
    const savedProductTabState = useMemo(() => getTabState('products'), []);
    const [rowData, setRowData] = useState(() => savedProductTabState?.rowData || []);
    useGridTabRecovery(gridRef, isActive, { rowData });
    const [selectedProduct, setSelectedProduct] = useState(null);
    const [isDrawerOpen, setIsDrawerOpen] = useState(false);
    const [searchFields, setSearchFields] = useState(() => savedProductTabState?.filters || {
        itemCode: '',
        productName: '',
        brand: '',
        manufacturer: '',
        ingredients: ''
    });

    const [showOnlyMaster, setShowOnlyMaster] = useState(() => Boolean(savedProductTabState?.showOnlyMaster));
    const [showOnlyPlanningSet, setShowOnlyPlanningSet] = useState(() => Boolean(savedProductTabState?.showOnlyPlanningSet));
    const [showSearchPopup, setShowSearchPopup] = useState(false);
    const [loading, setLoading] = useState(false);
    const [exporting, setExporting] = useState(false);
    const [checkProduct, setCheckProduct] = useState(null);
    const [checkModalOpen, setCheckModalOpen] = useState(false);
    const [isFormattingModalOpen, setIsFormattingModalOpen] = useState(false);
    const [customRules, setCustomRules] = useState(() => {
        try {
            return JSON.parse(localStorage.getItem('qms_grid_rules_product_list') || '[]');
        } catch {
            return [];
        }
    });

    // 채널 선택 필터
    const [availableChannels, setAvailableChannels] = useState([]);
    const [selectedChannels, setSelectedChannels] = useState(() => savedProductTabState?.selectedChannels || []);
    const [showChannelDropdown, setShowChannelDropdown] = useState(false);
    const channelDropdownRef = useRef(null);

    const canEdit = canEditProduct('products');
    const canViewPackaging = hasPerm('PRODUCT_PACKAGING_VIEW');

    const [page, setPage] = useState(() => savedProductTabState?.page ?? 0);
    const [totalPages, setTotalPages] = useState(() => savedProductTabState?.totalPages ?? 1);

    // 2. 최초 마운트 시 탭 상태 복구 여부에 따라 초기 품목 목록 1회 조회
    const hasFetchedOnMount = useRef(false);
    useEffect(() => {
        if (hasFetchedOnMount.current) return;
        hasFetchedOnMount.current = true;
        // [MDI 복귀 보호] 이미 검색 이력이 복원된 탭은 재조회하지 않고 보존 데이터 유지
        if (!savedProductTabState?.hasSearched) {
            fetchProducts(0);
        }
        // 활성 채널 목록 로드
        api.getActiveSalesChannels()
            .then(res => setAvailableChannels(res.data || []))
            .catch(() => { }); // 채널 로드 실패해도 무시
    }, []);

    // 채널 드롭다운 외부 클릭 닫기
    useEffect(() => {
        const handleClickOutside = (e) => {
            if (channelDropdownRef.current && !channelDropdownRef.current.contains(e.target)) {
                setShowChannelDropdown(false);
            }
        };
        document.addEventListener('mousedown', handleClickOutside);
        return () => document.removeEventListener('mousedown', handleClickOutside);
    }, []);

    const lastNavData = useRef(undefined);
    useEffect(() => {
        if (lastNavData.current === navigationData) return;
        lastNavData.current = navigationData;

        if (navigationData) {
            if (navigationData.id) {
                handleAutoOpen(navigationData.id);
                if (onNavigated) onNavigated();
            } else if (navigationData.brandName) {
                setSearchFields(prev => ({ ...prev, brand: navigationData.brandName }));
                // Trigger fetch with new search fields
                setLoading(true);
                api.searchProducts({ brand: navigationData.brandName, page: 0, size: defaultPageSize })
                    .then(res => {
                        setRowData(res.data.content || []);
                        setTotalPages(res.data.totalPages || 1);
                        setPage(0);
                    })
                    .catch(() => alert("제품 검색에 실패했습니다."))
                    .finally(() => finishLoadingAfterPaint(setLoading));

                if (onNavigated) onNavigated();
            }
        }
    }, [navigationData]);

    /**
     * 외부 네비게이션 요청 시 특정 제품 상세 드로어를 자동으로 엽니다.
     * @param {number|string} id - 제품 ID
     */
    const handleAutoOpen = async (id) => {
        try {
            const response = await api.getProductById(id);
            setSelectedProduct(response.data);
            setIsDrawerOpen(true);
        } catch (error) {
            // Auto-open silent fail
        }
    };

    /**
     * 검색 조건 및 채널 필터로 제품 목록을 서버에서 조회하고 `tabStateStore('products')`에 상태를 저장합니다.
     * @param {number} [pageNum=0] - 조회할 페이지 번호 (0-based)
     */
    const fetchProducts = async (pageNum = 0) => {
        setLoading(true);
        try {
            const itemCodeTokens = splitSearchTokens(searchFields.itemCode);
            const nameTokens = splitSearchTokens(searchFields.productName);
            const brandTokens = splitSearchTokens(searchFields.brand);
            const mfrTokens = splitSearchTokens(searchFields.manufacturer);

            const queryParams = {
                ...searchFields,
                itemCode: itemCodeTokens.length > 0 ? itemCodeTokens[0] : undefined,
                productName: nameTokens.length > 0 ? nameTokens[0] : undefined,
                brand: brandTokens.length > 0 ? brandTokens[0] : undefined,
                manufacturer: mfrTokens.length > 0 ? mfrTokens[0] : undefined,
                ingredients: searchFields.ingredients ? searchFields.ingredients.trim() : undefined,
                channelNames: selectedChannels,
                page: pageNum,
                size: defaultPageSize
            };
            const response = await api.searchProducts(queryParams);
            const nextRows = response.data.content || [];
            const nextTotalPages = response.data.totalPages || 1;
            setRowData(nextRows);
            setTotalPages(nextTotalPages);
            setPage(pageNum);
            setTabState('products', {
                filters: searchFields,
                showOnlyMaster,
                showOnlyPlanningSet,
                selectedChannels,
                rowData: nextRows,
                page: pageNum,
                totalPages: nextTotalPages,
                totalCount: response.data.totalElements ?? nextRows.length,
                hasSearched: true
            });
        } catch (error) {
            alert("제품 목록을 불러오지 못했습니다.");
        } finally {
            finishLoadingAfterPaint(setLoading);
        }
    };

    const handleSearchClick = () => {
        fetchProducts(0);
    };

    const filteredRowData = useMemo(() => {
        let list = rowData;
        if (showOnlyMaster) {
            list = list.filter(p => p.isMaster);
        }
        if (showOnlyPlanningSet) {
            list = list.filter(p => p.isPlanningSet || p.productType === '기획세트');
        }

        // 다중 키워드(쉼표/공백 구분 AND 조건) 정밀 필터링
        if (searchFields.itemCode?.trim()) {
            list = list.filter(p => matchesAllTokens(p.itemCode, searchFields.itemCode));
        }
        if (searchFields.productName?.trim()) {
            list = list.filter(p => matchesAllTokens(p.productName, searchFields.productName));
        }
        if (searchFields.brand?.trim()) {
            list = list.filter(p => matchesAllTokens(p.brand, searchFields.brand));
        }
        if (searchFields.manufacturer?.trim()) {
            list = list.filter(p => matchesAllTokens(p.manufacturer, searchFields.manufacturer));
        }
        if (searchFields.ingredients?.trim()) {
            list = list.filter(p => matchesAllTokens(p.ingredients, searchFields.ingredients));
        }

        return list;
    }, [rowData, showOnlyMaster, showOnlyPlanningSet, searchFields]);

    /**
     * 현재 검색 조건으로 조회된 제품 목록을 엑셀 파일로 다운로드합니다.
     */
    const handleExportExcel = async () => {
        if (!rowData || rowData.length === 0) {
            alert("조회 내역이 없습니다.");
            return;
        }
        setExporting(true);
        try {
            const response = await api.exportProductsExcel(searchFields);
            api.downloadBlob(response, "ProductMaster_Export.xlsx");
        } catch (error) {
            alert("엑셀 다운로드 중 오류가 발생했습니다.");
        } finally {
            setExporting(false);
        }
    };

    const handleRowClick = (event) => {
        setSelectedProduct(event.data);
        setIsDrawerOpen(true);
    };

    const handleCreateNew = () => {
        setSelectedProduct(null);
        setIsDrawerOpen(true);
    };

    const getCellStyle = (field) => (params) => {
        if (!customRules || customRules.length === 0 || !params.value) return null;
        const matchingRule = customRules.find(rule => {
            if (rule.field !== field) return false;
            const cellVal = String(params.value).toLowerCase();
            const ruleVal = String(rule.value).toLowerCase();
            return rule.operator === 'CONTAINS' ? cellVal.includes(ruleVal) : cellVal === ruleVal;
        });
        if (matchingRule) {
            return {
                backgroundColor: matchingRule.bg,
                color: matchingRule.text,
                fontWeight: '600'
            };
        }
        return null;
    };

    const colDefs = useMemo(() => [
        { field: "brandName", headerName: "브랜드", filter: true, width: 140, pinned: 'left', cellStyle: getCellStyle('brandName') },
        {
            field: "productType",
            headerName: "제품구분",
            filter: true,
            width: 120,
            pinned: 'left',
            cellStyle: getCellStyle('productType'),
            valueGetter: (params) => {
                if (params.data?.productType) return params.data.productType;
                return params.data?.isPlanningSet ? '기획세트' : '단품';
            }
        },
        {
            field: "itemCode",
            headerName: "품목코드",
            filter: true,
            width: 140,
            pinned: 'left',
            cellStyle: getCellStyle('itemCode'),
            cellRenderer: p => (
                <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <span>{p.value}</span>
                    {p.data?.isMaster && (
                        <span style={{
                            background: '#004085',
                            color: '#fff',
                            borderRadius: '50%',
                            width: '16px',
                            height: '16px',
                            display: 'inline-flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            fontSize: '10px',
                            fontWeight: 'bold',
                            boxShadow: '0 1px 2px rgba(0,0,0,0.1)'
                        }} title="마스터 제품">M</span>
                    )}
                </div>
            )
        },
        {
            field: "productName",
            headerName: "제품명(한글)",
            filter: true,
            width: 250,
            pinned: 'left',
            cellStyle: getCellStyle('productName')
        },
        { field: "englishProductName", headerName: "제품명(영문)", filter: true, flex: 1, minWidth: 250, cellStyle: getCellStyle('englishProductName') },
        { field: "manufacturerName", headerName: "제조사", filter: true, width: 130, cellStyle: getCellStyle('manufacturerName') },
        { field: "shelfLifeMonths", headerName: "사용기한(개월)", width: 120, filter: true, cellStyle: getCellStyle('shelfLifeMonths'), valueFormatter: p => p.value ? p.value + '개월' : '' },
        {
            field: "ingredients",
            headerName: "전성분",
            filter: true,
            width: 250
        },

        {
            headerName: '제품 체적',
            children: [
                { field: "dimensionsStatus", headerName: "상태", width: 110, cellStyle: getCellStyle('dimensionsStatus'), cellRenderer: p => p.value === '확정' ? '✅ 확정' : '📝 가안' },
                { field: "width", headerName: "W", width: 90, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "length", headerName: "L", width: 90, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "height", headerName: "H", width: 90, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "weight", headerName: "무게(g)", width: 110, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' }
            ]
        },
        {
            headerName: '인박스',
            children: [
                { field: "inboxQuantity", headerName: "수량(ea)", width: 110, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "inboxWeight", headerName: "무게(kg)", width: 110, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' }
            ]
        },
        {
            headerName: '아웃박스',
            children: [
                { field: "outboxQuantity", headerName: "수량(ea)", width: 110, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "outboxWeight", headerName: "무게(kg)", width: 110, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' }
            ]
        },
        {
            headerName: '팔레트',
            children: [
                { field: "palletQuantity", headerName: "적재 수량", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' }
            ]
        },
        {
            headerName: '포장재 재질 및 무게',
            children: [
                { field: "materialBody", headerName: "용기 재질", width: 120 },
                { field: "weightBody", headerName: "용기 무게(g)", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialLabel", headerName: "라벨 재질", width: 120 },
                { field: "weightLabel", headerName: "라벨 무게(g)", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialCap", headerName: "캡/뚜껑 재질", width: 120 },
                { field: "weightCap", headerName: "캡/뚜껑 무게(g)", width: 130, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialSealing", headerName: "실링/리드 재질", width: 150 },
                { field: "weightSealing", headerName: "실링 등 무게(g)", width: 140, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialPump", headerName: "펌프/드롭퍼 재질", width: 150 },
                { field: "weightPump", headerName: "펌프 등 무게(g)", width: 140, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialOuterBox", headerName: "단상자 재질", width: 120 },
                { field: "weightOuterBox", headerName: "단상자 무게(g)", width: 130, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialTool", headerName: "도구가이드 재질", width: 140 },
                { field: "weightTool", headerName: "도구 무게(g)", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialPacking", headerName: "박킹 재질", width: 120 },
                { field: "weightPacking", headerName: "박킹 무게(g)", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' },
                { field: "materialEtc", headerName: "기타 재질", width: 120 },
                { field: "weightEtc", headerName: "기타 무게(g)", width: 120, valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : '' }
            ]
        },
        {
            headerName: '포장재 제조사',
            children: [
                { field: "manufacturerContainer", headerName: "용기 부자재 제조사", width: 160 },
                { field: "manufacturerLabel", headerName: "라벨/스티커 제조사", width: 160 },
                { field: "manufacturerOuterBox", headerName: "단상자 제조사", width: 140 },
                { field: "manufacturerEtc", headerName: "기타부자재 제조사", width: 150 },
                { field: "materialRemarks", headerName: "비고 (OTHER 상세)", width: 180 }
            ]
        },
        {
            headerName: '검증',
            pinned: 'right',
            width: 110,
            cellRenderer: (p) => (
                <button
                    type="button"
                    onClick={(e) => {
                        e.stopPropagation();
                        setCheckProduct(p.data);
                        setCheckModalOpen(true);
                    }}
                    style={{
                        padding: '3px 8px',
                        backgroundColor: '#2563eb',
                        color: '#ffffff',
                        border: 'none',
                        borderRadius: '6px',
                        fontSize: '11px',
                        fontWeight: 600,
                        cursor: 'pointer',
                        whiteSpace: 'nowrap',
                        boxShadow: '0 1px 2px rgba(0,0,0,0.08)'
                    }}
                >
                    📐 비율 검증
                </button>
            )
        }
    ].filter(col => {
        if (!canViewPackaging && (col.headerName === '포장재 재질 및 무게' || col.headerName === '포장재 제조사')) {
            return false;
        }
        return true;
    }), [canViewPackaging, customRules]);

    const { processedColumnDefs, pinEnabled, canTogglePin, togglePin } = useResponsiveGridColumns(colDefs);

    const getRowStyle = (params) => {
        const p = params.data;
        if (!p) return null;

        let style = {};
        const missingFields = [];
        if (!p.brandName) missingFields.push("브랜드");
        if (!p.manufacturerName) missingFields.push("제조사");
        if (!p.recycleGrade) missingFields.push("재활용등급");

        if (missingFields.length > 0) {
            style.backgroundColor = '#fff4f4';
        }

        if (p.isMaster) {
            style.backgroundColor = style.backgroundColor ? style.backgroundColor : '#f4fbff';
            style.fontWeight = '600';
            style.color = '#004085';
        }

        return Object.keys(style).length > 0 ? style : null;
    };

    // Responsive height for mobile/desktop
    const containerStyle = {
        padding: isMobile ? '8px' : '15px',
        display: 'flex',
        flexDirection: 'column',
        height: isMobile ? 'auto' : '100%',
        minHeight: isMobile ? '700px' : 'auto', /* Ensure enough space for filter + grid */
        overflow: isMobile ? 'visible' : 'hidden'
    };

    /** 
     * Modified Header with .page-header class 
     */
    return (
        <div className="qms-page-root" style={{ padding: '20px', height: '100%', display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>

            {/* 3단계 표준 헤더 레이아웃 */}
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
                {/* 1단계: 생성 및 연동 (최상단) */}
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            📦 제품코드 마스터
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button
                            onClick={handleCreateNew}
                            className="primary"
                            style={{ padding: '10px 24px', fontWeight: 'bold', backgroundColor: '#4f46e5', opacity: canEdit ? 1 : 0.5, cursor: canEdit ? 'pointer' : 'not-allowed' }}
                            disabled={!canEdit}
                        >
                            + 신규 제품 등록
                        </button>
                    </div>
                </div>

                {/* 2단계: 핵심 제어 (중단) */}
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
                        전체 제품의 마스터 정보를 관리하고 상세 스펙 및 인증 서류를 확인합니다.
                    </div>
                    <div className="qms-action-bar" style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', alignItems: 'center' }}>
                        {canTogglePin && (
                            <button
                                type="button"
                                className="outline"
                                onClick={togglePin}
                                title="좌/우 열고정(Pin) 켜기/끄기"
                                style={{
                                    fontSize: '12.5px',
                                    padding: '6px 10px',
                                    borderColor: pinEnabled ? '#0284c7' : '#cbd5e1',
                                    backgroundColor: pinEnabled ? '#eff6ff' : '#fff',
                                    color: pinEnabled ? '#0369a1' : '#64748b',
                                    fontWeight: 'bold'
                                }}
                            >
                                📌 열고정 {pinEnabled ? 'ON' : 'OFF'}
                            </button>
                        )}
                        <button
                            onClick={() => {
                                setShowOnlyMaster(!showOnlyMaster);
                                if (!showOnlyMaster) setShowOnlyPlanningSet(false);
                            }}
                            className="outline"
                            style={{
                                border: `1px solid ${showOnlyMaster ? '#ef4444' : '#f59e0b'}`,
                                backgroundColor: showOnlyMaster ? '#fef2f2' : '#fffbeb',
                                color: showOnlyMaster ? '#dc2626' : '#b45309',
                                fontWeight: 'bold'
                            }}
                        >
                            {showOnlyMaster ? '👀 전체 조회' : '⭐ 마스터 조회'}
                        </button>
                        <button
                            onClick={() => {
                                setShowOnlyPlanningSet(!showOnlyPlanningSet);
                                if (!showOnlyPlanningSet) setShowOnlyMaster(false);
                            }}
                            className="outline"
                            style={{
                                border: `1px solid ${showOnlyPlanningSet ? '#ef4444' : '#8b5cf6'}`,
                                backgroundColor: showOnlyPlanningSet ? '#fef2f2' : '#f5f3ff',
                                color: showOnlyPlanningSet ? '#dc2626' : '#6d28d9',
                                fontWeight: 'bold'
                            }}
                        >
                            {showOnlyPlanningSet ? '👀 전체 조회' : '🎁 기획세트 조회'}
                        </button>
                        {canView('products') && (
                            <button
                                onClick={handleExportExcel}
                                disabled={exporting}
                                className="outline"
                                style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41', opacity: exporting ? 0.7 : 1 }}
                            >
                                {exporting ? '⏳ 다운로드 중...' : '📊 결과 다운로드'}
                            </button>
                        )}
                        <GridColorLegendPopover
                            title="제품코드 마스터"
                            legends={PRODUCT_LEGENDS}
                            customRules={customRules}
                            formattableColumns={PRODUCT_FORMATTABLE_COLUMNS}
                        />
                        {isAdmin && (
                            <button
                                type="button"
                                className="outline"
                                onClick={() => setIsFormattingModalOpen(true)}
                                title="관리자 맞춤형 서식 규칙 설정"
                                style={{ fontSize: '13px', padding: '8px 12px', borderColor: '#94a3b8', color: '#334155' }}
                            >
                                ⚙️ 서식 설정
                            </button>
                        )}
                        <button
                            className="primary"
                            onClick={handleSearchClick}
                            disabled={loading}
                            style={{ backgroundColor: '#2563eb', padding: '10px 24px', fontWeight: 'bold', fontSize: '14px', opacity: loading ? 0.7 : 1 }}
                        >
                            {loading ? '⏳ 조회 중...' : '🔍 조회'}
                        </button>
                        <button
                            className="outline"
                            onClick={() => {
                                setSearchFields({ itemCode: '', productName: '', brand: '', manufacturer: '', ingredients: '' });
                                setSelectedChannels([]);
                                setShowOnlyMaster(false);
                                setShowOnlyPlanningSet(false);
                            }}
                            style={{ padding: '10px 16px', fontSize: '14px' }}
                        >
                            ♻️ 초기화
                        </button>
                    </div>
                </div>
            </div>

            {/* 소형 화면(<=1366px) 및 모바일 1줄 핵심 검색어 + 상세 필터 토글 */}
            {isCompactViewport && (
                <div className="compact-filter-bar">
                    <input
                        type="text"
                        placeholder="🔍 품목코드 또는 제품명 빠른 검색..."
                        value={searchFields.productName || searchFields.itemCode}
                        onChange={(e) => setSearchFields(prev => ({ ...prev, productName: e.target.value, itemCode: '' }))}
                        onKeyDown={(e) => e.key === 'Enter' && handleSearchClick()}
                        style={{ flex: 1, minWidth: 0, padding: '7px 10px', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px' }}
                    />
                    <button
                        type="button"
                        className="primary"
                        onClick={handleSearchClick}
                        disabled={loading}
                        style={{ padding: '7px 12px', fontSize: '12.5px', fontWeight: 700, whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                        {loading ? '⏳' : '🔍 조회'}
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

            {/* 검색 필터 그리드 */}
            {(!isCompactViewport || mobileFilterOpen) && (
                <div className="card qms-filter-card">
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: '15px', alignItems: 'flex-end' }}>
                        {/* 2. 품목코드 + 🔍 돋보기 */}
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏷️ 품목코드</label>
                            <div style={{ display: 'flex', gap: '5px' }}>
                                <input
                                    type="text"
                                    placeholder="코드 검색"
                                    value={searchFields.itemCode}
                                    onChange={(e) => setSearchFields({ ...searchFields, itemCode: e.target.value })}
                                    onKeyDown={(e) => e.key === 'Enter' && handleSearchClick()}
                                    style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                                />
                                <button type="button" onClick={() => setShowSearchPopup(true)} style={{ padding: '0 10px', backgroundColor: '#f1f5f9', border: '1px solid #cbd5e1', borderRadius: '6px', cursor: 'pointer' }} title="품목 상세 검색">🔍</button>
                            </div>
                        </div>

                        {/* 3. 제품명 */}
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📦 제품명</label>
                            <input
                                type="text"
                                placeholder="제품명 검색"
                                value={searchFields.productName}
                                onChange={(e) => setSearchFields({ ...searchFields, productName: e.target.value })}
                                onKeyDown={(e) => e.key === 'Enter' && handleSearchClick()}
                                style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                        </div>

                        {/* 4. 제조사 */}
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏭 제조사</label>
                            <input
                                type="text"
                                placeholder="제조사 검색"
                                value={searchFields.manufacturer}
                                onChange={(e) => setSearchFields({ ...searchFields, manufacturer: e.target.value })}
                                onKeyDown={(e) => e.key === 'Enter' && handleSearchClick()}
                                style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                        </div>

                        {/* 5. 브랜드 */}
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏢 브랜드</label>
                            <input
                                type="text"
                                placeholder="브랜드 검색"
                                value={searchFields.brand}
                                onChange={(e) => setSearchFields({ ...searchFields, brand: e.target.value })}
                                onKeyDown={(e) => e.key === 'Enter' && handleSearchClick()}
                                style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                        </div>

                        {/* 6. 전성분 (기타) */}
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🧪 전성분</label>
                            <input
                                type="text"
                                placeholder="전성분 검색"
                                value={searchFields.ingredients}
                                onChange={(e) => setSearchFields({ ...searchFields, ingredients: e.target.value })}
                                onKeyDown={(e) => e.key === 'Enter' && handleSearchClick()}
                                style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                        </div>

                        {/* 6. 채널 선택 (체크박스 드롭다운) */}
                        {availableChannels.length > 0 && (
                            <div ref={channelDropdownRef} style={{ position: 'relative' }}>
                                <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📡 채널 선택</label>
                                <button
                                    type="button"
                                    onClick={() => setShowChannelDropdown(prev => !prev)}
                                    style={{
                                        width: '100%',
                                        padding: '8px 12px',
                                        border: `1px solid ${selectedChannels.length > 0 ? '#4f46e5' : '#d1d5db'}`,
                                        borderRadius: '6px',
                                        fontSize: '13px',
                                        backgroundColor: selectedChannels.length > 0 ? '#ede9fe' : '#fff',
                                        color: selectedChannels.length > 0 ? '#4f46e5' : '#6b7280',
                                        cursor: 'pointer',
                                        textAlign: 'left',
                                        fontWeight: selectedChannels.length > 0 ? '700' : '400',
                                        display: 'flex',
                                        justifyContent: 'space-between',
                                        alignItems: 'center'
                                    }}
                                >
                                    <span>
                                        {selectedChannels.length === 0
                                            ? '전체 채널'
                                            : selectedChannels.length === availableChannels.length
                                                ? '전체 채널 선택됨'
                                                : `${selectedChannels.length}개 채널 선택`}
                                    </span>
                                    <span style={{ fontSize: '10px' }}>{showChannelDropdown ? '▲' : '▼'}</span>
                                </button>
                                {showChannelDropdown && (
                                    <div style={{
                                        position: 'absolute',
                                        top: 'calc(100% + 4px)',
                                        left: 0,
                                        right: 0,
                                        zIndex: 100,
                                        backgroundColor: '#fff',
                                        border: '1px solid #e2e8f0',
                                        borderRadius: '8px',
                                        boxShadow: '0 8px 24px rgba(0,0,0,0.12)',
                                        padding: '8px 0',
                                        maxHeight: '220px',
                                        overflowY: 'auto'
                                    }}>
                                        {/* 전체 선택 / 해제 */}
                                        <div
                                            onClick={() => setSelectedChannels(
                                                selectedChannels.length === availableChannels.length
                                                    ? []
                                                    : availableChannels.map(ch => ch.name)
                                            )}
                                            style={{
                                                padding: '7px 14px',
                                                cursor: 'pointer',
                                                display: 'flex',
                                                alignItems: 'center',
                                                gap: '8px',
                                                borderBottom: '1px solid #f1f5f9',
                                                fontWeight: '700',
                                                fontSize: '12px',
                                                color: '#475569'
                                            }}
                                        >
                                            <input
                                                type="checkbox"
                                                readOnly
                                                checked={selectedChannels.length === availableChannels.length}
                                                style={{ accentColor: '#4f46e5', cursor: 'pointer' }}
                                            />
                                            전체 선택 / 해제
                                        </div>
                                        {availableChannels.map(ch => (
                                            <div
                                                key={ch.id}
                                                onClick={() => setSelectedChannels(prev =>
                                                    prev.includes(ch.name)
                                                        ? prev.filter(c => c !== ch.name)
                                                        : [...prev, ch.name]
                                                )}
                                                style={{
                                                    padding: '7px 14px',
                                                    cursor: 'pointer',
                                                    display: 'flex',
                                                    alignItems: 'center',
                                                    gap: '8px',
                                                    fontSize: '13px',
                                                    color: selectedChannels.includes(ch.name) ? '#4f46e5' : '#374151',
                                                    backgroundColor: selectedChannels.includes(ch.name) ? '#f5f3ff' : 'transparent',
                                                    transition: 'background 0.15s'
                                                }}
                                            >
                                                <input
                                                    type="checkbox"
                                                    readOnly
                                                    checked={selectedChannels.includes(ch.name)}
                                                    style={{ accentColor: '#4f46e5', cursor: 'pointer' }}
                                                />
                                                <span style={{ fontWeight: '600' }}>{ch.name}</span>
                                                {ch.channelCode && (
                                                    <span style={{ fontSize: '11px', color: '#94a3b8', marginLeft: 'auto' }}>{ch.channelCode}</span>
                                                )}
                                            </div>
                                        ))}
                                    </div>
                                )}
                            </div>
                        )}
                    </div>
                </div>
            )}

            <div className="ag-theme-alpine" style={{ position: 'relative', flex: 1, width: '100%', minHeight: 0 }}>
                {loading && isActive && (
                    <CommonLoadingView variant="page" message="데이터를 조회하고 정리하는 중입니다..." />
                )}
                <AgGridReact theme="legacy"
                    ref={gridRef}
                    rowData={filteredRowData}
                    onColumnResized={saveColumnState}
                    onColumnMoved={saveColumnState}
                    onSortChanged={saveColumnState}
                    columnDefs={processedColumnDefs}
                    onRowDoubleClicked={handleRowClick}
                    pagination={false}
                    rowSelection={{ mode: 'multiRow' }}
                    animateRows={true}
                    getRowStyle={getRowStyle}
                />
            </div>

            {/* Custom Pagination Controls */}
            <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', gap: '15px', marginTop: '10px', padding: '10px', background: '#f8f9fa', borderRadius: '6px' }}>
                <button
                    onClick={() => fetchProducts(page - 1)}
                    disabled={page === 0}
                    style={{ padding: '6px 12px', border: '1px solid #ced4da', background: page === 0 ? '#e9ecef' : '#fff', cursor: page === 0 ? 'not-allowed' : 'pointer', borderRadius: '4px' }}
                >
                    ◀ 이전
                </button>
                <span style={{ fontSize: '14px', fontWeight: 'bold', color: '#495057' }}>
                    {page + 1} / {totalPages === 0 ? 1 : totalPages}
                </span>
                <button
                    onClick={() => fetchProducts(page + 1)}
                    disabled={page >= totalPages - 1}
                    style={{ padding: '6px 12px', border: '1px solid #ced4da', background: page >= totalPages - 1 ? '#e9ecef' : '#fff', cursor: page >= totalPages - 1 ? 'not-allowed' : 'pointer', borderRadius: '4px' }}
                >
                    다음 ▶
                </button>
            </div>

            {isDrawerOpen && (
                <ProductDrawer
                    product={selectedProduct}
                    user={user}
                    onClose={(saved) => {
                        setIsDrawerOpen(false);
                        if (saved && typeof saved === 'object' && saved.deletedId) {
                            setRowData(prev => prev.filter(p => p.id !== saved.deletedId));
                        } else if (saved && typeof saved === 'object' && saved.id) {
                            setRowData(prev => prev.map(p => p.id === saved.id ? { ...p, ...saved } : p));
                        } else if (saved === true) {
                            fetchProducts(page);
                        }
                    }}
                />
            )}

            {showSearchPopup && (
                <ProductSearchPopup
                    onClose={() => setShowSearchPopup(false)}
                    onSelect={(p) => {
                        setSearchFields({ ...searchFields, itemCode: p.itemCode, productName: p.productName });
                        setShowSearchPopup(false);
                    }}
                />
            )}

            {checkModalOpen && (
                <ProductSpaceRatioCheckModal
                    product={checkProduct}
                    onClose={() => {
                        setCheckModalOpen(false);
                        setCheckProduct(null);
                    }}
                    onGoToEdit={(p) => {
                        setSelectedProduct(p);
                        setIsDrawerOpen(true);
                    }}
                />
            )}

            <GridConditionalFormattingModal
                isOpen={isFormattingModalOpen}
                onClose={() => setIsFormattingModalOpen(false)}
                columns={PRODUCT_FORMATTABLE_COLUMNS}
                rules={customRules}
                legends={PRODUCT_LEGENDS}
                gridId="product_list"
                user={user}
                onSave={(rules) => {
                    setCustomRules(rules);
                    if (gridRef.current?.api) {
                        gridRef.current.api.redrawRows();
                    }
                }}
            />
        </div>
    );
};

export default ProductListPage;
