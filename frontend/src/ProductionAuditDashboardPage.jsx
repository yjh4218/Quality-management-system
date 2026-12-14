/**
 * @fileoverview 신제품 초도 생산감리(Production Audit) 분석 대시보드 페이지 컴포넌트
 * @description 신제품 초도 생산 감리 신청 총수, 사진 미제출 건수, 승인 대기 건수, 검토 반려 건수 KPI와
 * 제조사별 평균 감리점수(바 차트), 진행상태별 분포 및 반려 사유 분포(도넛 차트), 상세 AG-Grid를 제공합니다.
 * 조회 기간은 `useDateRangePreset`의 기본 3개월(`DEFAULT_RANGE_MONTHS`) 프리셋을 사용하며, `ROLE_MANUFACTURER` 권한 사용자는 자사 감리 이력만 조회합니다.
 * 스타일은 Tailwind CSS 미사용 정책에 따라 `index.css` 및 인라인 `style`만 사용합니다.
 * @api getProductionAudits
 * @related AnalyticsDashboardShell, DashboardFilterBar, SummaryCardRow, ChartCard, DashboardDataTable, StatusBadgeRenderer, ProductSearchPopup, useDateRangePreset
 * @compliance ISO 22716(화장품 GMP) 초도 생산 공정감리·현장 사진 증적 심사 및 부적합 반려 사유 추적 기준 준수
 */
import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { getProductionAudits } from './api';
import AnalyticsDashboardShell from './components/dashboard/AnalyticsDashboardShell';
import DashboardFilterBar from './components/dashboard/DashboardFilterBar';
import SummaryCardRow from './components/dashboard/SummaryCardRow';
import ChartCard from './components/dashboard/ChartCard';
import DashboardDataTable from './components/dashboard/DashboardDataTable';
import StatusBadgeRenderer from './components/dashboard/StatusBadgeRenderer';
import ProductSearchPopup from './ProductSearchPopup';
import useDateRangePreset, { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';

const ProductionAuditDashboardPage = ({ user, onNavigate }) => {
    // AG-Grid 참조, 감리 목록, 로딩 및 품목 검색 팝업 상태
    const gridRef = useRef();
    const [audits, setAudits] = useState([]);
    const [loading, setLoading] = useState(false);
    const [isProductSearchOpen, setIsProductSearchOpen] = useState(false);

    // Filter States
    const initialRange = useMemo(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS), []);
    const [startDate, setStartDate] = useState(initialRange.startDate);
    const [endDate, setEndDate] = useState(initialRange.endDate);
    const [manufacturerFilter, setManufacturerFilter] = useState('');
    const [itemCodeFilter, setItemCodeFilter] = useState('');
    const [productNameFilter, setProductNameFilter] = useState('');

    const { renderPresetButtons } = useDateRangePreset(setStartDate, setEndDate);

    // 대시보드 KPI 및 차트 분포 상태
    const [stats, setStats] = useState({
        total: 0,
        pendingCount: 0,
        approvedCount: 0,
        rejectedCount: 0,
        avgScore: 0,
        manufacturerScores: [],
        statusDist: []
    });

    const isManufacturer = user?.roles?.some(r => r.authority === 'ROLE_MANUFACTURER');

    /**
     * 필터링된 생산감리 목록으로부터 상태별 건수(대기/승인/반려), 전체 평균 점수 및 제조사별 평균 점수를 집계합니다.
     * @param {Array<Object>} auditList - 생산감리 레코드 배열
     */
    const calculateStats = (auditList) => {
        // 1. 빈 목록인 경우 통계 상태 초기화 후 조기 종료
        const total = auditList.length;
        if (total === 0) {
            setStats({
                total: 0, pendingCount: 0, approvedCount: 0, rejectedCount: 0, avgScore: 0, manufacturerScores: [], statusDist: []
            });
            return;
        }

        // 2. 상태별 건수 및 제조사별 총점 누적 변수 초기화
        let pendingCount = 0;
        let approvedCount = 0;
        let rejectedCount = 0;
        let totalScoreSum = 0;
        let scoredCount = 0;

        const manuMap = {};
        const statusMap = { '대기': 0, '승인': 0, '반려': 0 };

        // 3. 감리 레코드 순회하며 진행상태 및 평가점수 집계
        auditList.forEach(a => {
            // 상태 집계
            const status = a.auditStatus || '대기';
            if (status === '대기' || status === '제출됨' || status === 'PENDING') {
                pendingCount++;
                statusMap['대기']++;
            } else if (status === '승인' || status === 'APPROVED') {
                approvedCount++;
                statusMap['승인']++;
            } else if (status === '반려' || status === 'REJECTED') {
                rejectedCount++;
                statusMap['반려']++;
            }

            // 점수 집계 (총점이 입력된 경우)
            if (a.totalScore !== undefined && a.totalScore !== null) {
                totalScoreSum += a.totalScore;
                scoredCount++;

                const mName = a.manufacturerName || '미지정';
                if (!manuMap[mName]) manuMap[mName] = { sum: 0, count: 0 };
                manuMap[mName].sum += a.totalScore;
                manuMap[mName].count++;
            }
        });

        // 4. 제조사별 평균점수 및 상태별 분포 차트 데이터 생성 후 상태 반영
        const manufacturerScores = Object.entries(manuMap).map(([name, data]) => ({
            name,
            평균점수: Math.round(data.sum / data.count)
        }));

        const statusDist = Object.entries(statusMap).map(([name, value]) => ({ name, value }));

        setStats({
            total,
            pendingCount,
            approvedCount,
            rejectedCount,
            avgScore: scoredCount > 0 ? Math.round(totalScoreSum / scoredCount) : 0,
            manufacturerScores,
            statusDist
        });
    };

    /**
     * 제조사 권한 또는 입력 필터를 반영하여 생산감리 목록을 조회하고 날짜·품목코드·품목명 클라이언트 필터링 후 통계를 갱신합니다.
     * @returns {Promise<void>}
     */
    const loadData = useCallback(async () => {
        setLoading(true);
        try {
            // 1. 제조사 권한(ROLE_MANUFACTURER) 여부에 따른 대상 제조사 결정 및 API 조회
            const targetManufacturer = isManufacturer ? user?.companyName : manufacturerFilter;
            const res = await getProductionAudits(targetManufacturer);
            let list = res.data || [];

            // 2. 클라이언트 단에서 날짜, 품목코드, 품목명 조건 추가 필터링
            if (startDate) {
                list = list.filter(a => !a.auditDate || a.auditDate.substring(0, 10) >= startDate);
            }
            if (endDate) {
                list = list.filter(a => !a.auditDate || a.auditDate.substring(0, 10) <= endDate);
            }
            if (itemCodeFilter) {
                list = list.filter(a => a.itemCode?.toLowerCase().includes(itemCodeFilter.toLowerCase()));
            }
            if (productNameFilter) {
                list = list.filter(a => a.productName?.toLowerCase().includes(productNameFilter.toLowerCase()));
            }

            // 3. 필터링된 목록 반영 및 통계 재계산
            setAudits(list);
            calculateStats(list);
        } catch (error) {
            console.error("Failed to load production audits stats", error);
        } finally {
            setLoading(false);
        }
    }, [startDate, endDate, manufacturerFilter, itemCodeFilter, productNameFilter, isManufacturer, user]);

    /**
     * `loadData` 콜백 변경 시 생산감리 데이터를 자동 조회합니다.
     */
    useEffect(() => {
        loadData();
    }, [loadData]);

    /**
     * 현재 필터 조건으로 생산감리 데이터를 재조회합니다.
     */
    const handleSearch = () => loadData();
    /**
     * 조회 기간(기본 3개월) 및 제조사·품목 필터 상태를 초기값으로 복원합니다.
     */
    const handleReset = () => {
        // 1. 기본 3개월 날짜 범위 재계산
        const range = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
        setStartDate(range.startDate);
        setEndDate(range.endDate);
        // 2. 제조사·품목코드·품목명 필터 초기화
        setManufacturerFilter('');
        setItemCodeFilter('');
        setProductNameFilter('');
    };

    const columnDefs = useMemo(() => [
        { field: 'itemCode', headerName: '품목코드', width: 130, cellClass: 'text-center' },
        { field: 'productName', headerName: '품목명', flex: 1.2, cellClass: 'text-left' },
        { field: 'manufacturerName', headerName: '제조사', width: 140, cellClass: 'text-left' },
        { field: 'auditDate', headerName: '감리일자', width: 120, cellClass: 'text-center' },
        { 
            field: 'totalScore', 
            headerName: '평가점수', 
            width: 100,
            cellClass: 'text-right',
            valueFormatter: (params) => params.value !== null && params.value !== undefined ? `${params.value}점` : '-'
        },
        { 
            field: 'auditStatus', 
            headerName: '진행상태', 
            width: 110,
            cellClass: 'text-center',
            cellRenderer: (params) => {
                let val = params.value;
                if (val === 'APPROVED') val = '승인';
                else if (val === 'REJECTED') val = '반려';
                else if (val === 'PENDING') val = '대기';
                return <StatusBadgeRenderer value={val || '대기'} />;
            }
        }
    ], []);

    // 사진 감사 미제출 건수 (용기, 아웃박스, 적재 이미지 중 비어 있는 항목 집계)
    const missingPhotoCount = useMemo(() => {
        return audits.filter(a => {
            return !a.containerImages || !a.boxImages || !a.loadImages;
        }).length;
    }, [audits]);

    // 반려 사유 유형 집계 및 분포 데이터 추출
    const rejectionReasons = useMemo(() => {
        const distribution = {};
        audits.forEach(a => {
            const status = a.auditStatus || '대기';
            if (status === '반려' || status === 'REJECTED') {
                const reason = a.rejectionReason || '사유 미입력';
                const label = reason.length > 20 ? reason.substring(0, 17) + '...' : reason;
                distribution[label] = (distribution[label] || 0) + 1;
            }
        });
        return Object.entries(distribution).map(([name, value]) => ({ name, value }));
    }, [audits]);

    const summaryCards = [
        { icon: '📸', label: '감리 신청 총수', value: `${stats.total}건` },
        { icon: '🖼️', label: '사진 미제출 건수', value: `${missingPhotoCount}건`, valueColor: missingPhotoCount > 0 ? '#ef4444' : '#10b981' },
        { icon: '⏳', label: '승인 대기 건수', value: `${stats.pendingCount}건`, valueColor: '#b45309' },
        { icon: '🔴', label: '검토 반려 건수', value: `${stats.rejectedCount}건`, valueColor: '#ef4444' }
    ];

    return (
        <AnalyticsDashboardShell
            icon="📸"
            title="신제품 생산감리 대시보드"
            subtitle="신제품 초도 생산 감리(현장 사진/체크리스트) 심사 및 승인 현황"
            backTo="productionAudits"
            backLabel="생산감리 관리로 돌아가기"
            onDownloadReport={() => alert("리포트 다운로드 준비 중입니다.")}
            onNavigate={onNavigate}
        >
            {/* 필터바 */}
            <DashboardFilterBar 
                onSearch={handleSearch}
                onReset={handleReset}
            >
                <div style={{ display: 'flex', gap: '14px', alignItems: 'center', flexWrap: 'wrap' }}>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>📅 감리 시작일</label>
                        <input
                            type="date"
                            value={startDate}
                            onChange={e => setStartDate(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '150px' }}
                        />
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>📅 감리 종료일</label>
                        <input
                            type="date"
                            value={endDate}
                            onChange={e => setEndDate(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '150px' }}
                        />
                    </div>
                    {/* 기간 빠른 선택 버튼 그룹 */}
                    <div style={{ alignSelf: 'flex-end', marginBottom: '2px' }}>
                        {renderPresetButtons()}
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>🏷️ 품목코드</label>
                        <input
                            type="text"
                            placeholder="코드 검색 (예: PRD-001)"
                            value={itemCodeFilter}
                            onChange={e => setItemCodeFilter(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '170px' }}
                        />
                    </div>
                    {/* 품목 검색 돋보기 버튼 */}
                    <div style={{ alignSelf: 'flex-end', marginBottom: '2px' }}>
                        <button
                            type="button"
                            onClick={() => setIsProductSearchOpen(true)}
                            title="품목 상세 검색"
                            style={{
                                padding: '6px 12px',
                                backgroundColor: '#f1f5f9',
                                border: '1px solid #cbd5e1',
                                borderRadius: '6px',
                                cursor: 'pointer',
                                fontSize: '14px',
                                display: 'flex',
                                alignItems: 'center',
                                justifyContent: 'center',
                                height: '34px'
                            }}
                            onMouseEnter={e => e.currentTarget.style.backgroundColor = '#e2e8f0'}
                            onMouseLeave={e => e.currentTarget.style.backgroundColor = '#f1f5f9'}
                        >
                            🔍
                        </button>
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>📦 품목명</label>
                        <input
                            type="text"
                            placeholder="품목명 검색 (예: 수분크림)"
                            value={productNameFilter}
                            onChange={e => setProductNameFilter(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '190px' }}
                        />
                    </div>
                    {!isManufacturer && (
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>🏭 제조사명</label>
                            <input
                                type="text"
                                placeholder="제조사 검색"
                                value={manufacturerFilter}
                                onChange={e => setManufacturerFilter(e.target.value)}
                                style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '160px' }}
                            />
                        </div>
                    )}
                </div>
            </DashboardFilterBar>

            {/* 통계 요약 */}
            <SummaryCardRow cards={summaryCards} />

            {/* 차트 */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px' }}>
                <ChartCard 
                    title="제조사별 평균 감리점수"
                    type="bar"
                    data={stats.manufacturerScores}
                    dataKey="평균점수"
                    nameKey="name"
                    emptyThreshold={1}
                />
                <ChartCard 
                    title="진행상태별 비중 분포"
                    type="donut"
                    data={stats.statusDist}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={1}
                    colors={['#f59e0b', '#10b981', '#ef4444']}
                />
            </div>

            {/* 반려 사유 및 미제출 통계 위젯 영역 */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px', marginBottom: '20px' }}>
                <ChartCard 
                    title="감리 반려 사유 유형 분포"
                    type="donut"
                    data={rejectionReasons}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={1}
                />
            </div>

            {/* 생산감리 내역 그리드 */}
            <DashboardDataTable
                title="📋 생산감리 상세 점검 결과"
                rowData={audits}
                columnDefs={columnDefs}
                defaultPageSize={20}
            />

            {/* 품목 검색 팝업 모달 */}
            {isProductSearchOpen && (
                <ProductSearchPopup
                    onClose={() => setIsProductSearchOpen(false)}
                    onSelect={(p) => {
                        if (p.itemCode) setItemCodeFilter(p.itemCode);
                        if (p.productName) setProductNameFilter(p.productName);
                        setIsProductSearchOpen(false);
                    }}
                />
            )}
        </AnalyticsDashboardShell>
    );
};

export default ProductionAuditDashboardPage;
