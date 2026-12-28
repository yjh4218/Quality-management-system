/**
 * @fileoverview 입고 품질 검사 및 CoA 승인 현황 분석 대시보드 페이지 컴포넌트
 * @description 총 입고 검사 건수, 적합 판정 건수, 검사 대기 건수(50% 초과 시 경고 강조), 부적합 판정 건수 KPI와
 * 제조사별 입고 점검 분포(바 차트), 적격 판정 비중(도넛 차트), 부적합 주요 사유 Top 5, 상세 AG-Grid를 제공합니다.
 * 차트 클릭 시 `InboundListModal` 드릴다운 팝업을 표시하고, 항목 선택 시 `QualityDetailDrawer`로 입고 이력 조회 및 판정 수정을 지원합니다.
 * 조회 기간은 `DEFAULT_RANGE_MONTHS` 기반 기본 3개월(`getDefaultDateRangeMonths`) 프리셋을 사용하며, `ROLE_MANUFACTURER` 권한 시 자사 데이터만 조회합니다.
 * 스타일은 Tailwind CSS 미사용 정책에 따라 `index.css` 및 인라인 `style`만 사용합니다.
 * @api getInboundData, getManufacturers, updateInboundData, getInboundHistory, uploadCoaFile
 * @related AnalyticsDashboardShell, DashboardFilterBar, SummaryCardRow, ChartCard, DashboardDataTable, StatusBadgeRenderer, InboundListModal, QualityDetailDrawer, ProductSearchPopup, useDateRangePreset
 * @compliance ISO 22716(화장품 GMP) 원자재·완제품 입고검사, 시험성적서(CoA) 검증 및 부적합 판정 사유 추적 기준 준수
 */
import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { getInboundData, getManufacturers, updateInboundData, getInboundHistory, uploadCoaFile } from './api';
import AnalyticsDashboardShell from './components/dashboard/AnalyticsDashboardShell';
import DashboardFilterBar from './components/dashboard/DashboardFilterBar';
import SummaryCardRow from './components/dashboard/SummaryCardRow';
import ChartCard from './components/dashboard/ChartCard';
import DashboardDataTable from './components/dashboard/DashboardDataTable';
import StatusBadgeRenderer from './components/dashboard/StatusBadgeRenderer';
import ProductSearchPopup from './ProductSearchPopup';
import useDateRangePreset, { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';
import InboundListModal from './components/dashboard/InboundListModal';
import QualityDetailDrawer from './components/QualityDetailDrawer';
import { pickCoaFile, addCoaUrl } from './utils/coaUpload';
import { usePermissions } from './usePermissions';
import { toast } from 'react-toastify';
import { fileNameOf } from './utils/fileNames';

const QualityDashboardPage = ({ user, onNavigate }) => {
    // AG-Grid 참조, 입고 데이터, 제조사 옵션, 로딩 및 품목 검색 팝업 상태
    const gridRef = useRef();
    const [inbounds, setInbounds] = useState([]);
    const [manufacturers, setManufacturers] = useState([]);
    const [loading, setLoading] = useState(false);
    const [isProductSearchOpen, setIsProductSearchOpen] = useState(false);

    // Drilldown Popup Modal States
    const [isListModalOpen, setIsListModalOpen] = useState(false);
    const [listModalTitle, setListModalTitle] = useState('');
    const [listModalInbounds, setListModalInbounds] = useState([]);
    const [selectedInboundDetail, setSelectedInboundDetail] = useState(null);
    const [activeDrawerTab, setActiveDrawerTab] = useState('info');
    const [history, setHistory] = useState([]);

    const overallStatusMap = useMemo(() => ({
        'STEP1_WAITING': '1. 입고 검사 대기 중',
        'STEP2_INSPECTION_IN_PROGRESS': '2. 입고 검사 진행 중',
        'STEP3_COA_CHECK': '3. CoA 검수',
        'STEP4_FINAL_APPROVAL': '4. 품질 적합 승인 대기',
        'STEP5_FINAL_COMPLETE': '5. 입고 검수 최종 완료',
        'REJECTED': '부적합'
    }), []);

    /**
     * 드릴다운 상세 모달에서 입고 건을 선택하면 해당 건의 입고 품질 변경 이력을 조회합니다.
     */
    // Load Inbound History when a detail item is selected
    useEffect(() => {
        if (selectedInboundDetail?.id) {
            getInboundHistory(selectedInboundDetail.id)
                .then(res => setHistory(res.data || []))
                .catch(() => setHistory([]));
        } else {
            setHistory([]);
        }
    }, [selectedInboundDetail?.id]);

    // 업로드가 끝날 때 상세 창이 보여 주는 건
    const openInboundIdRef = useRef(null);
    openInboundIdRef.current = selectedInboundDetail?.id;
    // 성적서를 올리는 중인 입고 건
    const uploadingIdsRef = useRef([]);

    /** 상세 창의 성적서 첨부. DB 반영은 상세 창의 저장 버튼에서 한다. */
    const handleFileUpload = async (e, record, field = 'coaFileUrl') => {
        const picked = pickCoaFile(e);
        if (!picked) return;
        uploadingIdsRef.current.push(record.id);
        try {
            const res = await uploadCoaFile(picked.file, record.productName);
            if (openInboundIdRef.current !== record.id) {
                toast.warn('상세 창의 입고 건이 바뀌어 파일을 첨부하지 않았습니다.');
                return;
            }
            setSelectedInboundDetail(prev => prev?.id === record.id
                ? { ...prev, [field]: addCoaUrl(prev[field], res.data) }
                : prev);
            toast.info('파일이 업로드되었습니다. [변경 사항 저장]을 눌러 최종 반영하세요.', { autoClose: 3500 });
        } catch (error) {
            toast.error('업로드 실패: ' + (error.response?.data?.message || error.response?.data || error.message));
        } finally {
            uploadingIdsRef.current.splice(uploadingIdsRef.current.indexOf(record.id), 1);
            picked.resetInput();
        }
    };

    // Filter States
    const initialRange = useMemo(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS), []);
    const [startDate, setStartDate] = useState(initialRange.startDate);
    const [endDate, setEndDate] = useState(initialRange.endDate);
    const [itemCode, setItemCode] = useState('');
    const [productName, setProductName] = useState('');
    const [selectedManufacturer, setSelectedManufacturer] = useState('');

    const { renderPresetButtons } = useDateRangePreset(setStartDate, setEndDate);

    // 대시보드 KPI 및 차트 분포 상태
    const [stats, setStats] = useState({
        total: 0,
        completedCount: 0, // 판정 완료
        pendingCount: 0,   // 검사 대기
        unfitCount: 0,     // 부적합
        manufacturerDist: [],
        statusDist: []
    });

    const isManufacturer = user?.roles?.some(r => r.authority === 'ROLE_MANUFACTURER');
    const { canEdit } = usePermissions(user);

    /**
     * 내부 품질 담당자 권한일 때 제조사 필터 드롭다운용 제조사 목록을 조회합니다.
     */
    // Load Filter Options
    useEffect(() => {
        const fetchFilters = async () => {
            try {
                const manuRes = await getManufacturers();
                setManufacturers(manuRes.data || []);
            } catch (err) {
                console.error("Filter loading failed", err);
            }
        };
        if (!isManufacturer) {
            fetchFilters();
        }
    }, [isManufacturer]);

    /**
     * 조회된 입고 검사 목록으로부터 적합·부적합·판정대기 건수와 제조사별/판정상태별 차트 분포 데이터를 집계합니다.
     * @param {Array<Object>} list - 입고 검사 레코드 배열
     */
    const calculateStats = (list) => {
        // 1. 판정 상태별 건수 및 제조사 분포 맵 초기화
        const total = list.length;
        let completedCount = 0;
        let pendingCount = 0;
        let unfitCount = 0;

        const manuMap = {};
        const statusMap = { '판정대기': 0, '적합': 0, '부적합': 0 };

        // 2. 입고 검사 목록을 순회하며 검사결과(적합/부적합/대기) 및 제조사별 건수 집계
        list.forEach(item => {
            // 판정 상태 집계 (검사 적합여부)
            const result = item.inspectionResult || '대기';
            if (result === '적합' || result === 'PASS') {
                completedCount++;
                statusMap['적합']++;
            } else if (result === '부적합' || result === 'FAIL') {
                unfitCount++;
                statusMap['부적합']++;
            } else {
                pendingCount++;
                statusMap['판정대기']++;
            }

            // 제조사 분포
            const mName = item.manufacturer || '기타';
            manuMap[mName] = (manuMap[mName] || 0) + 1;
        });

        // 3. 차트 렌더링용 배열 변환 후 대시보드 통계 상태 반영
        const manufacturerDist = Object.entries(manuMap).map(([name, value]) => ({ name, value }));
        const statusDist = Object.entries(statusMap).map(([name, value]) => ({ name, value }));

        setStats({
            total,
            completedCount,
            pendingCount,
            unfitCount,
            manufacturerDist,
            statusDist
        });
    };

    /**
     * 조회 기간, 품목, 제조사 조건으로 입고 품질 데이터를 조회하고 대시보드 통계를 갱신합니다.
     * @returns {Promise<void>}
     */
    const loadData = useCallback(async () => {
        setLoading(true);
        try {
            // 1. 조회 기간, 품목, 제조사 권한(ROLE_MANUFACTURER) 조건 파라미터 구성
            const params = {
                startDate,
                endDate,
                itemCode,
                productName,
                manufacturer: isManufacturer ? user?.companyName : selectedManufacturer
            };
            // 2. 입고 검사 데이터 조회 후 목록 및 통계 상태 갱신
            const res = await getInboundData(params);
            const list = res.data || [];
            setInbounds(list);
            calculateStats(list);
            return list;
        } catch (error) {
            console.error("Failed to load quality dashboard data", error);
        } finally {
            // 3. 로딩 상태 해제
            setLoading(false);
        }
    }, [startDate, endDate, itemCode, productName, selectedManufacturer, isManufacturer, user]);

    /**
     * `loadData` 콜백 갱신 시 입고 품질 데이터를 자동 조회합니다.
     */
    useEffect(() => {
        loadData();
    }, [loadData]);

    /**
     * 현재 필터 조건으로 입고 품질 데이터 재조회를 실행합니다.
     */
    const handleSearch = () => loadData();
    /**
     * 조회 기간(기본 3개월) 및 품목·제조사 필터 상태를 초기값으로 되돌립니다.
     */
    const handleReset = () => {
        // 1. 기본 3개월 조회 기간 복원
        const range = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
        setStartDate(range.startDate);
        setEndDate(range.endDate);
        // 2. 품목코드·품목명·제조사 필터 초기화
        setItemCode('');
        setProductName('');
        setSelectedManufacturer('');
    };

    const columnDefs = useMemo(() => [
        { field: 'grnNumber', headerName: '입고번호', width: 140, cellClass: 'text-center' },
        { field: 'itemCode', headerName: '품목코드', width: 120, cellClass: 'text-center' },
        { field: 'productName', headerName: '품목명', flex: 1.5, cellClass: 'text-left' },
        { field: 'lotNumber', headerName: 'Lot 번호', width: 130, cellClass: 'text-center' },
        { field: 'manufacturer', headerName: '제조사', width: 130, cellClass: 'text-left' },
        { 
            field: 'inboundQuantity', 
            headerName: '입고수량', 
            width: 100,
            cellClass: 'text-right',
            valueFormatter: (params) => params.value ? params.value.toLocaleString() : '-'
        },
        { field: 'inboundDate', headerName: '입고일자', width: 120, cellClass: 'text-center' },
        { 
            field: 'inspectionResult', 
            headerName: '검사결과', 
            width: 100,
            cellClass: 'text-center',
            cellRenderer: (params) => <StatusBadgeRenderer value={params.value} />
        }
    ], []);

    // 전체 대비 대기 비중 계산 및 50% 초과 여부
    const isPendingOverHalf = stats.total > 0 && (stats.pendingCount / stats.total) > 0.5;

    // 입고 불합격/부적합 사유 집계 (remark, finalInspectionRemarks 분석)
    const unfitReasons = useMemo(() => {
        const reasons = {};
        inbounds.forEach(item => {
            if (item.inboundInspectionResult === '부적합' || item.finalInspectionResult === '부적합') {
                const text = item.remark || item.finalInspectionRemarks || '기타 규격 미달';
                const reasonKey = text.length > 20 ? text.substring(0, 17) + '...' : text;
                reasons[reasonKey] = (reasons[reasonKey] || 0) + 1;
            }
        });
        return Object.entries(reasons)
            .map(([reason, count]) => ({ reason, count }))
            .sort((a, b) => b.count - a.count)
            .slice(0, 5);
    }, [inbounds]);

    const summaryCards = [
        { icon: '🚚', label: '총 입고 검사 건수', value: `${stats.total}건` },
        { icon: '🟢', label: '적합 판정 건수', value: `${stats.completedCount}건`, valueColor: '#10b981' },
        { 
            icon: '⏳', 
            label: '검사 대기 건수', 
            value: `${stats.pendingCount}건`, 
            valueColor: '#f59e0b',
            border: isPendingOverHalf ? '2px solid #f59e0b' : undefined,
            style: isPendingOverHalf ? { boxShadow: '0 0 8px rgba(245, 158, 11, 0.4)', animation: 'pulse 2s infinite' } : undefined
        },
        { icon: '🔴', label: '부적합 판정 건수', value: `${stats.unfitCount}건`, valueColor: '#ef4444' }
    ];

    return (
        <AnalyticsDashboardShell
            icon="🚚"
            title="입고 품질 검사 대시보드"
            subtitle="창고 입고 제품 검수/CoA 승인 및 판정 현황 요약"
            backTo="quality"
            backLabel="입고 품질 관리로 돌아가기"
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
                        <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>📅 조회 시작일</label>
                        <input
                            type="date"
                            value={startDate}
                            onChange={e => setStartDate(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '150px' }}
                        />
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>📅 조회 종료일</label>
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
                            value={itemCode}
                            onChange={e => setItemCode(e.target.value)}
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
                            value={productName}
                            onChange={e => setProductName(e.target.value)}
                            style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '190px' }}
                        />
                    </div>
                    {!isManufacturer && (
                        <div>
                            <label style={{ fontSize: '12px', fontWeight: 600, color: '#475569', display: 'block', marginBottom: '4px' }}>🏭 제조사</label>
                            <select
                                value={selectedManufacturer}
                                onChange={e => setSelectedManufacturer(e.target.value)}
                                style={{ padding: '6px 12px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', width: '160px', backgroundColor: '#fff', cursor: 'pointer' }}
                            >
                                <option value="">전체 제조사</option>
                                {manufacturers.map((m, idx) => (
                                    <option key={idx} value={m.name}>{m.name}</option>
                                ))}
                            </select>
                        </div>
                    )}
                </div>
            </DashboardFilterBar>

            {/* 통계 요약 카드 */}
            <SummaryCardRow cards={summaryCards} />

            {/* 차트 */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '16px' }}>
                <ChartCard 
                    title="제조사별 입고 점검 분포"
                    type="bar"
                    data={stats.manufacturerDist}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={1}
                    onClickItem={(entry) => {
                        const mName = entry?.name || entry?.activePayload?.[0]?.payload?.name;
                        if (!mName) return;
                        const filtered = inbounds.filter(item => (item.manufacturer || '기타') === mName);
                        setListModalTitle(`[${mName}] 입고 검수 및 판정 목록`);
                        setListModalInbounds(filtered);
                        setIsListModalOpen(true);
                    }}
                />
                <ChartCard 
                    title="입고 검사 적격 판정 비중"
                    type="donut"
                    data={stats.statusDist}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={1}
                    colors={['#f59e0b', '#10b981', '#ef4444']}
                    onClickItem={(entry) => {
                        const sName = entry?.name || entry?.activePayload?.[0]?.payload?.name;
                        if (!sName) return;
                        const filtered = inbounds.filter(item => {
                            const res = item.inspectionResult || item.inboundInspectionResult || '대기';
                            if (sName === '적합') return res === '적합' || res === 'PASS';
                            if (sName === '부적합') return res === '부적합' || res === 'FAIL';
                            return res !== '적합' && res !== 'PASS' && res !== '부적합' && res !== 'FAIL';
                        });
                        setListModalTitle(`[${sName}] 판정 입고 검수 목록`);
                        setListModalInbounds(filtered);
                        setIsListModalOpen(true);
                    }}
                />
            </div>

            {/* 부적합 사유 위젯 추가 */}
            <div style={{
                padding: '20px 24px',
                backgroundColor: '#ffffff',
                borderRadius: '16px',
                border: '1px solid #e2e8f0',
                boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.05)',
                boxSizing: 'border-box',
                marginBottom: '16px'
            }}>
                <h3 style={{ margin: '0 0 12px 0', fontSize: '15px', fontWeight: '700', color: '#1e293b' }}>
                    🚨 부적합 판정 주요 사유 (Top 5)
                </h3>
                {unfitReasons.length === 0 ? (
                    <div style={{ color: '#94a3b8', fontSize: '13px', textAlign: 'center', padding: '20px' }}>
                        최근 발생한 부적합 내역이 없습니다.
                    </div>
                ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                        {unfitReasons.map((item, index) => (
                            <div key={index} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px 14px', borderRadius: '8px', backgroundColor: '#fff5f5', border: '1px solid #fed7d7' }}>
                                <span style={{ fontSize: '13.5px', color: '#c53030', fontWeight: '600' }}>{index + 1}. {item.reason}</span>
                                <span style={{ fontSize: '13.5px', fontWeight: '800', color: '#9b2c2c' }}>{item.count}건</span>
                            </div>
                        ))}
                    </div>
                )}
            </div>

            {/* 입고 검사 그리드 */}
            <DashboardDataTable
                title="📋 입고 검수 및 판정 내역"
                rowData={inbounds}
                columnDefs={columnDefs}
                defaultPageSize={20}
            />

            {/* 드릴다운 목록 팝업 모달 */}
            {isListModalOpen && (
                <InboundListModal
                    title={listModalTitle}
                    inbounds={listModalInbounds}
                    onClose={() => setIsListModalOpen(false)}
                    onSelectInbound={(item) => {
                        setSelectedInboundDetail(item);
                    }}
                />
            )}

            {/* 원본 입고 품질 검사 상세 모달 (QualityDetailDrawer) */}
            <QualityDetailDrawer
                isOpen={Boolean(selectedInboundDetail)}
                onClose={() => setSelectedInboundDetail(null)}
                user={user}
                selectedInbound={selectedInboundDetail}
                setSelectedInbound={setSelectedInboundDetail}
                activeTab={activeDrawerTab}
                setActiveTab={setActiveDrawerTab}
                history={history}
                manufacturers={manufacturers}
                isInternalQuality={canEdit('quality') && !isManufacturer}
                isAdmin={user?.roles?.some(r => r.authority === 'ROLE_ADMIN')}
                isManufacturer={isManufacturer}
                overallStatusMap={overallStatusMap}
                getFullUrl={(path) => {
                    if (!path) return '';
                    if (path.startsWith('http://') || path.startsWith('https://')) return path;
                    const baseURL = import.meta.env.VITE_API_BASE_URL || (typeof window !== 'undefined' && (window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1') ? 'http://localhost:8080' : '');
                    return `${baseURL}${path.startsWith('/') ? path : '/' + path}`;
                }}
                getCleanFileName={fileNameOf}
                handleFileUpload={handleFileUpload}
                handleSave={async () => {
                    // false 를 돌려주면 이탈 확인 창이 상세 창을 닫지 않는다
                    if (uploadingIdsRef.current.includes(selectedInboundDetail.id)) {
                        toast.warn('성적서를 올리는 중입니다. 첨부가 끝난 뒤 저장해 주세요.');
                        return false;
                    }
                    try {
                        const { data: saved } = await updateInboundData(selectedInboundDetail.id, selectedInboundDetail);
                        import('react-toastify').then(({ toast }) => toast.success("상세 품질 정보가 성공적으로 저장되었습니다."));
                        setSelectedInboundDetail(null);
                        // 목록에서 같은 건을 다시 열 수 있으므로 저장 응답을 먼저 넣고, 응답에 없는 검수 이력 값은 다시 조회해 채운다
                        setListModalInbounds(rows => rows.map(row => row.id === saved.id ? { ...row, ...saved } : row));
                        loadData().then(list => setListModalInbounds(rows => rows.map(row => list?.find(fresh => fresh.id === row.id) || row)));
                    } catch (err) {
                        // 실패 알림은 api 공통 처리가 띄운다. 창과 입력값은 그대로 둔다.
                        console.error('Failed to save inbound detail:', err);
                        return false;
                    }
                }}
            />

            {/* 품목 검색 팝업 모달 */}
            {isProductSearchOpen && (
                <ProductSearchPopup
                    onClose={() => setIsProductSearchOpen(false)}
                    onSelect={(p) => {
                        if (p.itemCode) setItemCode(p.itemCode);
                        if (p.productName) setProductName(p.productName);
                        setIsProductSearchOpen(false);
                    }}
                />
            )}
        </AnalyticsDashboardShell>
    );
};

export default QualityDashboardPage;
