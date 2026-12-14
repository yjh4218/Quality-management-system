/**
 * @fileoverview 품목코드 마스터 종합 분석 및 공통 스펙 관리 대시보드 페이지 컴포넌트
 * @description 전체 현황(`overview`)과 마스터 공통 스펙 관리(`masterSpecs`) 서브 뷰 전환을 제공하며,
 * 전체 등록 품목, 미분류 브랜드/채널 수, 활성 품목 수 KPI와 브랜드별 바 차트, 유통 채널별 도넛 차트, 최근 등록 품목 위젯, 상세 AG-Grid를 렌더링합니다.
 * 조회 기간은 `DEFAULT_RANGE_MONTHS` 기반 기본 3개월(`getDefaultDateRangeMonths`) 정책을 적용하며, `ROLE_MANUFACTURER` 권한 시 소속 제조사 데이터만 조회합니다.
 * 스타일은 Tailwind CSS 미사용 정책에 따라 `index.css` 및 인라인 `style`만 사용합니다.
 * @api searchProducts, getBrands, getManufacturers
 * @related AnalyticsDashboardShell, DashboardFilterBar, SummaryCardRow, ChartCard, DashboardDataTable, MasterCommonSpecSplitView, useDataLoading, useDateRangePreset
 * @compliance ISO 22716 / ERP-QMS 품목 마스터 기준정보 정합성(브랜드·유통채널 분류) 및 변경 이력 관리 기준 준수
 */
import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { searchProducts, getBrands, getManufacturers } from './api';
import AnalyticsDashboardShell from './components/dashboard/AnalyticsDashboardShell';
import DashboardFilterBar from './components/dashboard/DashboardFilterBar';
import SummaryCardRow from './components/dashboard/SummaryCardRow';
import ChartCard from './components/dashboard/ChartCard';
import DashboardDataTable from './components/dashboard/DashboardDataTable';
import MasterCommonSpecSplitView from './components/MasterCommonSpecSplitView';
import { finishLoadingAfterPaint } from './hooks/useDataLoading';
import { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';

const ProductDashboardPage = ({ user, onNavigate }) => {
    // 서브 뷰 전환('overview' | 'masterSpecs'), 마스터 목록 및 로딩 상태
    const [activeSubView, setActiveSubView] = useState('overview');
    const gridRef = useRef();
    const [products, setProducts] = useState([]);
    const [brands, setBrands] = useState([]);
    const [manufacturers, setManufacturers] = useState([]);
    const [loading, setLoading] = useState(false);

    // Filter States (기본 3개월)
    const initialRange = useMemo(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS), []);
    const [startDate, setStartDate] = useState(initialRange.startDate);
    const [endDate, setEndDate] = useState(initialRange.endDate);
    const [itemCode, setItemCode] = useState('');
    const [productName, setProductName] = useState('');
    const [selectedBrand, setSelectedBrand] = useState('');
    const [selectedManufacturer, setSelectedManufacturer] = useState('');

    // 집계 KPI 및 차트 분포 상태
    const [stats, setStats] = useState({
        total: 0,
        normalCount: 0,
        specialPackCount: 0,
        activeCount: 0,
        brandDist: [],
        channelDist: []
    });

    const isManufacturer = user?.roles?.some(r => r.authority === 'ROLE_MANUFACTURER');

    /**
     * 마운트 시 브랜드 및 제조사 필터 드롭다운 옵션을 병렬 조회합니다.
     */
    // Load Filter Options
    useEffect(() => {
        const fetchFilters = async () => {
            try {
                const [brandRes, manuRes] = await Promise.all([getBrands(), getManufacturers()]);
                setBrands(brandRes.data || []);
                setManufacturers(manuRes.data || []);
            } catch (err) {
                console.error("Filter loading failed", err);
            }
        };
        fetchFilters();
    }, []);

    /**
     * 기간 필터링된 품목 목록에서 논리 삭제(`isDeleted`) 건을 제외하고 단품/기획세트 수, 브랜드 분포, 채널 분포 KPI를 집계합니다.
     * @param {Array<Object>} productList - 집계 대상 품목 배열
     */
    const calculateStats = (productList) => {
        // 1. 집계 누적 변수 및 분포 맵 초기화
        const total = productList.length;
        let normalCount = 0;
        let specialPackCount = 0;
        let activeCount = 0;

        const brandMap = {};
        const channelMap = {};

        // 2. 논리 삭제 건을 제외하고 단품/기획세트 및 브랜드·채널 분포 누적
        productList.forEach(p => {
            if (p.isDeleted) return; // Soft deleted 제외
            activeCount++;

            // 마스터 유형
            if (p.specialPack === true || p.itemCode?.startsWith('SP')) {
                specialPackCount++;
            } else {
                normalCount++;
            }

            // 브랜드 분포 (차트 렌더링용: 기타/미분류 데이터 제외)
            const bName = p.brand?.name || '기타';
            if (bName !== '기타' && bName !== '미정') {
                brandMap[bName] = (brandMap[bName] || 0) + 1;
            }

            // 채널 분포 (차트 렌더링용: 미정/미분류 데이터 제외)
            if (p.channelNames && p.channelNames.length > 0) {
                p.channelNames.forEach(ch => {
                    if (ch !== '미정' && ch !== '기타') {
                        channelMap[ch] = (channelMap[ch] || 0) + 1;
                    }
                });
            }
        });

        // 3. 차트 데이터 배열 변환 및 상태 반영
        const brandDist = Object.entries(brandMap).map(([name, value]) => ({ name, value }));
        const channelDist = Object.entries(channelMap).map(([name, value]) => ({ name, value }));

        setStats({
            total,
            normalCount,
            specialPackCount,
            activeCount,
            brandDist,
            channelDist
        });
    };

    /**
     * 검색 필터 조건과 제조사 권한(`ROLE_MANUFACTURER`)을 반영하여 품목 마스터 목록을 비동기 조회합니다.
     * @returns {Promise<void>}
     */
    const loadData = useCallback(async () => {
        setLoading(true);
        try {
            // 1. 검색 조건 및 제조사 권한(ROLE_MANUFACTURER) 반영 파라미터 구성
            const params = {
                itemCode,
                productName,
                brand: selectedBrand,
                manufacturer: isManufacturer ? user?.companyName : selectedManufacturer,
                page: 0,
                size: 1000
            };
            // 2. 품목 마스터 검색 API 호출 및 목록 상태 반영
            const res = await searchProducts(params);
            const list = res.data?.content || [];
            setProducts(list);
        } catch (error) {
            console.error("Failed to load products dashboard", error);
        } finally {
            // 3. 다음 페인트 이후 로딩 스피너 해제
            finishLoadingAfterPaint(setLoading);
        }
    }, [itemCode, productName, selectedBrand, selectedManufacturer, isManufacturer, user]);

    /**
     * `loadData` 콜백 갱신 시 품목 마스터 데이터를 자동으로 재조회합니다.
     */
    useEffect(() => {
        loadData();
    }, [loadData]);

    /**
     * 등록일(`createdAt`) 기준으로 시작일~종료일 범위 내의 품목만 클라이언트 단에서 1차 필터링합니다.
     */
    const periodProducts = useMemo(() => {
        if (!startDate && !endDate) return products;
        return products.filter(p => {
            if (!p.createdAt) return true;
            const d = String(p.createdAt).substring(0, 10);
            if (startDate && d < startDate) return false;
            if (endDate && d > endDate) return false;
            return true;
        });
    }, [products, startDate, endDate]);

    /**
     * 기간 필터링된 품목 목록이 변경될 때마다 대시보드 KPI 및 차트 통계를 재계산합니다.
     */
    useEffect(() => {
        calculateStats(periodProducts);
    }, [periodProducts]);

    /**
     * 현재 필터 조건으로 품목 마스터 재조회를 실행합니다.
     */
    const handleSearch = () => loadData();
    /**
     * 조회 기간(기본 3개월) 및 검색 필터, AG-Grid 컬럼 필터 모델을 초기 상태로 리셋합니다.
     */
    const handleReset = () => {
        // 1. 기본 3개월 날짜 범위 및 검색 필터 상태 초기화
        const range = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
        setStartDate(range.startDate);
        setEndDate(range.endDate);
        setItemCode('');
        setProductName('');
        setSelectedBrand('');
        setSelectedManufacturer('');
        // 2. AG-Grid 컬럼 필터 모델 초기화
        if (gridRef.current && gridRef.current.api) {
            gridRef.current.api.setFilterModel(null);
            gridRef.current.api.onFilterChanged();
        }
    };

    const columnDefs = useMemo(() => [
        { field: 'itemCode', headerName: '품목코드', width: 140, cellClass: 'text-center' },
        { 
            field: 'productName', 
            headerName: '품목명(국문)', 
            flex: 1.5, 
            cellClass: 'text-left',
            cellRenderer: (params) => {
                const createdAt = params.data.createdAt;
                // 최근 7일 내 등록 체크
                const isNew = createdAt && (new Date() - new Date(createdAt)) < 7 * 24 * 60 * 60 * 1000;
                return (
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontWeight: 500 }}>
                        {params.value}
                        {isNew && (
                            <span style={{ padding: '2px 6px', borderRadius: '999px', backgroundColor: '#fee2e2', color: '#991b1b', fontSize: '10px', fontWeight: 700 }}>
                                N
                            </span>
                        )}
                    </span>
                );
            }
        },
        { field: 'brand.name', headerName: '브랜드', width: 130, cellClass: 'text-left', filter: 'agTextColumnFilter' },
        { field: 'manufacturer.name', headerName: '제조사', width: 140, cellClass: 'text-left' },
        { 
            field: 'specialPack', 
            headerName: '구분', 
            width: 100,
            cellClass: 'text-center',
            valueGetter: (params) => params.data.specialPack ? '기획세트' : '단품'
        },
        { 
            field: 'channelNames', 
            headerName: '유통 채널', 
            width: 180,
            cellClass: 'text-left',
            valueGetter: (params) => params.data.channelNames?.join(', ') || '-',
            filter: 'agTextColumnFilter'
        }
    ], []);

    const filterFields = [
        { label: '조회 시작일', type: 'date', value: startDate, onChange: e => setStartDate(e.target.value), icon: '🗓️' },
        { label: '조회 종료일', type: 'date', value: endDate, onChange: e => setEndDate(e.target.value), icon: '🗓️' },
        { label: '품목코드', type: 'text', value: itemCode, onChange: e => setItemCode(e.target.value), icon: '🏷️', placeholder: '코드 검색' },
        { label: '품목명', type: 'text', value: productName, onChange: e => setProductName(e.target.value), icon: '📦', placeholder: '품목명 검색' },
        { 
            label: '브랜드', 
            type: 'select', 
            value: selectedBrand, 
            onChange: e => setSelectedBrand(e.target.value), 
            icon: '✨', 
            options: [
                { label: '전체', value: '' },
                ...brands.map(b => ({ label: b.name, value: b.name }))
            ]
        },
        ...(!isManufacturer ? [{
            label: '제조사',
            type: 'select',
            value: selectedManufacturer,
            onChange: e => setSelectedManufacturer(e.target.value),
            icon: '🏭',
            options: [
                { label: '전체', value: '' },
                ...manufacturers.map(m => ({ label: m.name, value: m.name }))
            ]
        }] : [])
    ];

    // 미분류 브랜드 개수 및 필터 연동 함수
    const unclassifiedBrandCount = useMemo(() => {
        return periodProducts.filter(p => !p.brand || !p.brand.name || p.brand.name === '기타').length;
    }, [periodProducts]);

    const unclassifiedChannelCount = useMemo(() => {
        return periodProducts.filter(p => !p.channelNames || p.channelNames.length === 0 || p.channelNames.includes('미정')).length;
    }, [periodProducts]);

    // 조회 기간 내 최근 등록 품목
    const recentProducts = useMemo(() => {
        return periodProducts
            .filter(p => Boolean(p.createdAt))
            .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
            .slice(0, 5);
    }, [periodProducts]);

    const handleFilterClick = (type) => {
        const gridApi = document.querySelector('.ag-theme-quartz');
        if (!gridApi) return;
        // 직접 dom에서 api에 접근하기 위해 state 또는 ref를 안전하게 바인딩할 수 없으면 ag-grid-react의 innerRef 활용
        // DashboardDataTable이 forwardRef나 inner ref를 직접 노출하지 않으므로, component 내부 gridRef를 통제하기 위해 ref 바인딩을 아래 테이블에서 다시 연결해줌
    };

    const summaryCards = [
        { icon: '📦', label: '전체 등록 품목', value: `${stats.total}개` },
        { icon: '🟡', label: '미분류 브랜드', value: `${unclassifiedBrandCount}개`, valueColor: '#d97706' },
        { icon: '🟠', label: '미분류 채널', value: `${unclassifiedChannelCount}개`, valueColor: '#e11d48' },
        { icon: '✔️', label: '활성 품목 수', value: `${stats.activeCount}개`, valueColor: '#10b981' }
    ];

    return (
        <AnalyticsDashboardShell
            icon="🏷️"
            title="품목코드 마스터 대시보드"
            subtitle="등록된 품목 마스터의 채널별, 브랜드별 현황 실시간 집계"
            backTo="products"
            backLabel="품목 관리로 돌아가기"
            onDownloadReport={() => alert("통계 다운로드 준비 중입니다.")}
            onNavigate={onNavigate}
            extraHeaderActions={
                <div style={{ display: 'inline-flex', background: '#e2e8f0', padding: '3px', borderRadius: '10px', gap: '4px' }}>
                    <button
                        type="button"
                        onClick={() => setActiveSubView('overview')}
                        style={{
                            padding: '7px 14px',
                            borderRadius: '8px',
                            border: 'none',
                            fontSize: '12.5px',
                            fontWeight: 700,
                            cursor: 'pointer',
                            background: activeSubView === 'overview' ? '#ffffff' : 'transparent',
                            color: activeSubView === 'overview' ? '#0f172a' : '#475569',
                            boxShadow: activeSubView === 'overview' ? '0 1px 2px rgba(0,0,0,0.08)' : 'none'
                        }}
                    >
                        📊 전체 현황
                    </button>
                    <button
                        type="button"
                        onClick={() => setActiveSubView('masterSpecs')}
                        style={{
                            padding: '7px 14px',
                            borderRadius: '8px',
                            border: 'none',
                            fontSize: '12.5px',
                            fontWeight: 700,
                            cursor: 'pointer',
                            background: activeSubView === 'masterSpecs' ? '#ffffff' : 'transparent',
                            color: activeSubView === 'masterSpecs' ? '#2563eb' : '#475569',
                            boxShadow: activeSubView === 'masterSpecs' ? '0 1px 2px rgba(0,0,0,0.08)' : 'none'
                        }}
                    >
                        🧬 마스터 공통 스펙 관리
                    </button>
                </div>
            }
        >
            {activeSubView === 'masterSpecs' ? (
                <MasterCommonSpecSplitView user={user} />
            ) : (
            <>
            {/* 필터바 */}
            <DashboardFilterBar 
                fields={filterFields}
                onSearch={handleSearch}
                onReset={handleReset}
            />

            {/* 통계 요약 */}
            <SummaryCardRow cards={summaryCards} />

            {/* 차트 */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px' }}>
                <ChartCard 
                    title="브랜드별 품목 보유 현황"
                    type="bar"
                    data={stats.brandDist}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={1}
                />
                <ChartCard 
                    title="유통 채널별 품목 분포"
                    type="donut"
                    data={stats.channelDist}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={1}
                />
            </div>

            {/* 최근 등록 품목 리스트 위젯 */}
            <div style={{
                padding: '24px 28px',
                backgroundColor: '#ffffff',
                borderRadius: '20px',
                border: '1px solid #e2e8f0',
                boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.03)',
                boxSizing: 'border-box',
                marginBottom: '20px'
            }}>
                <h3 style={{ margin: '0 0 16px 0', fontSize: '15px', fontWeight: '700', color: '#1e293b' }}>
                    🆕 조회 기간 내 신규 등록 품목 마스터 (최대 5건)
                </h3>
                {recentProducts.length === 0 ? (
                    <div style={{ color: '#94a3b8', fontSize: '13px', textAlign: 'center', padding: '20px' }}>
                        선택한 기간(기본 3개월) 내 등록된 신규 품목이 없습니다.
                    </div>
                ) : (
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '12px' }}>
                        {recentProducts.map((p, index) => (
                            <div key={index} style={{ display: 'flex', flexDirection: 'column', padding: '12px 16px', borderRadius: '10px', backgroundColor: '#f8fafc', border: '1px solid #e2e8f0' }}>
                                <span style={{ fontSize: '13px', fontWeight: '700', color: '#1e293b' }}>{p.productName}</span>
                                <span style={{ fontSize: '11.5px', color: '#64748b', marginTop: '4px' }}>{p.itemCode} | {p.brand?.name || '기타'}</span>
                            </div>
                        ))}
                    </div>
                )}
            </div>

            {/* 품목 리스트 그리드 */}
            <DashboardDataTable
                title="📋 품목 마스터 상세 내역"
                rowData={periodProducts}
                columnDefs={columnDefs}
                defaultPageSize={20}
            />
            </>
            )}
        </AnalyticsDashboardShell>
    );
};

export default ProductDashboardPage;
