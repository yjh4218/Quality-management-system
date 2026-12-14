/**
 * @fileoverview 제조사 Audit 종합 분석 대시보드 컴포넌트
 * @description 제조사별 품질 점검(Audit) 이력을 조회하고 총 점검 건수, 전체 평균 점수, 최근 1개월 점검 건수 KPI와
 * 월별 점검 추이(라인 차트), 등급별 비중(도넛 차트), D-7 이내 점검 도래 제조사 및 등급 하락 제조사 위젯, 상세 AG-Grid 테이블을 제공합니다.
 * 조회 기간은 `AUDIT_RANGE_YEARS` 기반 기본 1년(`getDefaultDateRangeYears`) 정책을 따르며,
 * 스타일은 Tailwind CSS 미사용 정책에 따라 `index.css` 및 인라인 `style`만 사용합니다.
 * @api searchManufacturerAudits
 * @related AnalyticsDashboardShell, DashboardFilterBar, SummaryCardRow, ChartCard, DashboardDataTable, StatusBadgeRenderer, ManufacturerSearchModal, useDateRangePreset
 * @compliance ISO 22716 / ISO 13485 공급자(제조사) 정기 품질평가·등급 관리 및 주기적 재평가(D-7 모니터링) 기준 준수
 */
import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { searchManufacturerAudits } from './api';
import { toast } from 'react-toastify';
import ManufacturerSearchModal from './ManufacturerSearchModal';
import AnalyticsDashboardShell from './components/dashboard/AnalyticsDashboardShell';
import DashboardFilterBar from './components/dashboard/DashboardFilterBar';
import SummaryCardRow from './components/dashboard/SummaryCardRow';
import ChartCard from './components/dashboard/ChartCard';
import DashboardDataTable from './components/dashboard/DashboardDataTable';
import StatusBadgeRenderer from './components/dashboard/StatusBadgeRenderer';
import { AUDIT_RANGE_YEARS, getDefaultDateRangeYears } from './hooks/useDateRangePreset';

const COLORS = ['#6366f1', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#06b6d4', '#ec4899'];

const ManufacturerAuditDashboard = ({ user, onNavigate }) => {
    // 그리드 참조, Audit 목록, 로딩 및 제조사 검색 모달 상태
    const gridRef = useRef();
    const [audits, setAudits] = useState([]);
    const [loading, setLoading] = useState(false);
    const [showSearchModal, setShowSearchModal] = useState(false);
    const [manufacturerCode, setManufacturerCode] = useState('');
    
    // Filter State (기본 1년)
    const initialRange = useMemo(() => getDefaultDateRangeYears(AUDIT_RANGE_YEARS), []);
    const [startDate, setStartDate] = useState(initialRange.startDate);
    const [endDate, setEndDate] = useState(initialRange.endDate);
    const [manufacturerName, setManufacturerName] = useState('');
    const [grade, setGrade] = useState('');

    // 대시보드 KPI 및 차트 집계 통계 상태
    const [stats, setStats] = useState({
        total: 0,
        avgScore: 0,
        gradeDist: [],
        trendData: []
    });

    /**
     * 필터 조건(시작일, 종료일, 제조사명, 등급)에 따라 제조사 Audit 목록을 조회하고 대시보드 통계(`calculateStats`)를 갱신합니다.
     * @returns {Promise<void>}
     */
    const loadData = useCallback(async () => {
        // 1. 로딩 상태 활성화 및 조회 파라미터 구성
        setLoading(true);
        try {
            const params = {
                startDate,
                endDate,
                manufacturerName,
                grade
            };
            // 2. 제조사 Audit 목록 조회 후 그리드 데이터 및 통계 지표 갱신
            const data = await searchManufacturerAudits(params);
            const auditList = data || [];
            setAudits(auditList);
            calculateStats(auditList);
        } catch (error) {
            toast.error('데이터를 불러오는데 실패했습니다.');
        } finally {
            // 3. 로딩 상태 해제
            setLoading(false);
        }
    }, [startDate, endDate, manufacturerName, grade]);

    /**
     * `loadData` 콜백 변경(필터 상태 초기화 및 갱신) 시 제조사 Audit 데이터를 자동 로드합니다.
     */
    useEffect(() => {
        loadData();
    }, [loadData]);

    /**
     * 최근 점검일 기준 1년 후 만료일이 오늘로부터 0~7일 이내로 임박한 제조사 목록(D-7)을 산출합니다.
     */
    // 예정일 도래 D-7 제조사 목록 산출 (최근 점검일 기준 1년 뒤가 7일 이내 도래)
    const upcomingAudits = useMemo(() => {
        const today = new Date();
        const nextWeek = new Date();
        nextWeek.setDate(today.getDate() + 7);

        // 제조사별 가장 마지막 점검내역 추출
        const lastAudits = {};
        audits.forEach(a => {
            const mName = a.manufacturer?.name;
            if (!mName) return;
            if (!lastAudits[mName] || new Date(a.auditDate) > new Date(lastAudits[mName].auditDate)) {
                lastAudits[mName] = a;
            }
        });

        return Object.values(lastAudits).map(a => {
            const lastDate = new Date(a.auditDate);
            const nextDate = new Date(lastDate);
            nextDate.setFullYear(lastDate.getFullYear() + 1); // 1년 후
            
            const diffTime = nextDate - today;
            const diffDays = Math.ceil(diffTime / (1000 * 60 * 60 * 24));
            
            return {
                mfrName: a.manufacturer?.name,
                nextDateStr: nextDate.toISOString().split('T')[0],
                dDay: diffDays
            };
        }).filter(item => item.dDay >= 0 && item.dDay <= 7);
    }, [audits]);

    /**
     * 제조사별 점검 이력을 날짜순으로 비교하여 직전 점검 대비 등급이 하락한 제조사 목록을 추출합니다.
     */
    // 등급 변동 이력 (등급 하락 제조사 감지)
    const downgradedMfrs = useMemo(() => {
        const mfrAudits = {};
        // 날짜순 오름차순 정렬하여 순차 비교
        const sorted = [...audits].sort((a,b) => new Date(a.auditDate) - new Date(b.auditDate));
        
        const downgrades = [];
        const gradeMap = { A: 4, B: 3, C: 2, D: 1 };

        sorted.forEach(a => {
            const mName = a.manufacturer?.name;
            if (!mName) return;
            
            const prev = mfrAudits[mName];
            if (prev) {
                const prevLevel = gradeMap[prev.grade] || 0;
                const currLevel = gradeMap[a.grade] || 0;
                if (currLevel < prevLevel) {
                    // 강등 발생
                    downgrades.push({
                        mfrName: mName,
                        prevGrade: prev.grade,
                        currGrade: a.grade,
                        date: a.auditDate
                    });
                }
            }
            mfrAudits[mName] = a;
        });
        return downgrades.reverse(); // 최신순 정렬
    }, [audits]);

    /**
     * 조회된 제조사 Audit 목록으로부터 총 건수, 전체 평균 점수, 등급별 분포 및 월별 평균 점수 추이를 집계합니다.
     * @param {Array<Object>} data - 제조사 Audit 레코드 배열
     */
    const calculateStats = (data) => {
        // 1. 조회 건수가 없으면 모든 통계 지표를 0/빈 배열로 초기화
        let total = data.length;
        if (total === 0) {
            setStats({ total: 0, avgScore: 0, gradeDist: [], trendData: [] });
            return;
        }
        
        // 2. 건별 총점 합산, 등급 분포 카운트, 월별 평균 점수 집계
        let sumScore = 0;
        let distMap = { A: 0, B: 0, C: 0, D: 0 };
        let monthlyTrend = {};
        
        data.forEach(a => {
            sumScore += a.totalScore || 0;
            if (a.grade && distMap[a.grade] !== undefined) {
                distMap[a.grade]++;
            }
            
            // Trend by month
            if (a.auditDate) {
                const month = a.auditDate.substring(0, 7);
                if (!monthlyTrend[month]) monthlyTrend[month] = { count: 0, sum: 0 };
                monthlyTrend[month].count++;
                monthlyTrend[month].sum += a.totalScore || 0;
            }
        });
        
        // 3. 차트 렌더링용 배열 변환 및 대시보드 상태 업데이트
        const gradeDist = Object.entries(distMap).map(([name, value]) => ({ name, value }));
        const trendData = Object.keys(monthlyTrend).sort().map(month => ({
            name: month,
            평균점수: (monthlyTrend[month].sum / monthlyTrend[month].count).toFixed(1),
            점검건수: monthlyTrend[month].count
        }));

        setStats({
            total,
            avgScore: (sumScore / total).toFixed(1),
            gradeDist,
            trendData
        });
    };

    /**
     * 현재 필터 조건으로 제조사 Audit 데이터 조회를 실행합니다.
     */
    const handleSearch = () => {
        loadData();
    };

    /**
     * 제조사 검색 모달에서 선택한 제조사명과 코드를 필터 상태에 반영합니다.
     * @param {{name: string, manufacturerCode?: string}} m - 선택된 제조사 객체
     */
    const handleSelectManufacturer = (m) => {
        setManufacturerName(m.name);
        setManufacturerCode(m.manufacturerCode || '');
        setShowSearchModal(false);
    };
    /**
     * 조회 기간(기본 1년) 및 제조사·등급 필터 상태를 초기값으로 되돌립니다.
     */
    const handleReset = () => {
        const range = getDefaultDateRangeYears(AUDIT_RANGE_YEARS);
        setStartDate(range.startDate);
        setEndDate(range.endDate);
        setManufacturerName('');
        setManufacturerCode('');
        setGrade('');
    };

    const colDefs = useMemo(() => [
        { field: 'manufacturer.name', headerName: '제조사', flex: 1, cellClass: 'text-left' },
        { field: 'auditDate', headerName: '점검일자', width: 130, cellClass: 'text-center' },
        { field: 'modifierInfo', headerName: '점검자', width: 110, cellClass: 'text-center' },
        { 
            field: 'totalScore', 
            headerName: '총점(%)', 
            width: 100, 
            cellClass: 'text-right',
            valueFormatter: (params) => params.value !== undefined ? `${params.value}%` : '-'
        },
        { 
            field: 'grade', 
            headerName: '등급', 
            width: 90,
            cellClass: 'text-center',
            cellRenderer: (params) => <StatusBadgeRenderer value={params.value} />
        }
    ], []);

    const filterFields = [
        { label: '조회 시작일', type: 'date', value: startDate, onChange: e => setStartDate(e.target.value), icon: '🗓️' },
        { label: '조회 종료일', type: 'date', value: endDate, onChange: e => setEndDate(e.target.value), icon: '🗓️' },
        { label: '등급', type: 'select', value: grade, onChange: e => setGrade(e.target.value), icon: '🏆', options: [
            { label: '전체', value: '' },
            { label: 'A', value: 'A' },
            { label: 'B', value: 'B' },
            { label: 'C', value: 'C' },
            { label: 'D', value: 'D' }
        ]},
        { label: '제조사명', type: 'text', value: manufacturerName, onChange: e => setManufacturerName(e.target.value), icon: '🏭', placeholder: '제조사명 입력' }
    ];

    const summaryCards = [
        { icon: '📋', label: '총 점검 건수', value: `${stats.total}건` },
        { icon: '🎯', label: '전체 평균 점수', value: `${stats.avgScore}점` },
        { icon: '📈', label: '최근 1개월 점검', value: `${audits.filter(a => new Date(a.auditDate) > new Date(Date.now() - 30 * 24 * 60 * 60 * 1000)).length}건`, valueColor: '#d46b08' }
    ];

    return (
        <AnalyticsDashboardShell
            icon="📊"
            title="제조사 Audit 종합 대시보드"
            subtitle="제조사별 품질 등급 및 점검 이력 분석 데이터를 통합 제공합니다."
            backTo="manufacturerAudits"
            backLabel="제조사 Audit 관리로 돌아가기"
            onDownloadReport={() => alert("대시보드 통계 엑셀 다운로드 기능 준비 중입니다.")}
            onNavigate={onNavigate}
        >
            {/* 필터 바 */}
            <DashboardFilterBar 
                fields={filterFields}
                onSearch={handleSearch}
                onReset={handleReset}
            />

            {/* 수치 요약 */}
            <SummaryCardRow cards={summaryCards} />

            {/* 차트 영역 */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px' }}>
                <ChartCard 
                    title="월별 점검 추이 및 건수"
                    type="line"
                    data={stats.trendData}
                    dataKey="평균점수"
                    nameKey="name"
                    emptyThreshold={3}
                />
                <ChartCard 
                    title="등급별 비중 분포"
                    type="donut"
                    data={stats.gradeDist}
                    dataKey="value"
                    nameKey="name"
                    emptyThreshold={3}
                    colors={['#10b981', '#6366f1', '#f59e0b', '#ef4444']}
                />
            </div>

            {/* D-7 이내 점검예정 제조사 및 등급하락 위젯 */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px', marginBottom: '20px' }}>
                <div style={{ padding: '24px 28px', backgroundColor: '#ffffff', borderRadius: '20px', border: '1px solid #e2e8f0', boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.03)', boxSizing: 'border-box' }}>
                    <h3 style={{ margin: '0 0 16px 0', fontSize: '15px', fontWeight: '700', color: '#1e293b' }}>
                        📅 점검 기한 7일 이내 임박 제조사 (D-7)
                    </h3>
                    {upcomingAudits.length === 0 ? (
                        <div style={{ color: '#94a3b8', fontSize: '13px', textAlign: 'center', padding: '20px' }}>
                            7일 이내 만료 예정인 제조사가 없습니다.
                        </div>
                    ) : (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                            {upcomingAudits.map((item, index) => (
                                <div key={index} style={{ display: 'flex', justifyContent: 'space-between', padding: '12px 16px', borderRadius: '10px', backgroundColor: '#fffbeb', border: '1px solid #fef3c7' }}>
                                    <span style={{ fontSize: '13.5px', fontWeight: '600', color: '#b45309' }}>{item.mfrName}</span>
                                    <span style={{ fontSize: '13.5px', fontWeight: '700', color: '#d97706' }}>{item.nextDateStr} (D-{item.dDay})</span>
                                </div>
                            ))}
                        </div>
                    )}
                </div>

                <div style={{ padding: '24px 28px', backgroundColor: '#ffffff', borderRadius: '20px', border: '1px solid #e2e8f0', boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.03)', boxSizing: 'border-box' }}>
                    <h3 style={{ margin: '0 0 16px 0', fontSize: '15px', fontWeight: '700', color: '#1e293b' }}>
                        📉 직전 검사 대비 등급 강등 제조사
                    </h3>
                    {downgradedMfrs.length === 0 ? (
                        <div style={{ color: '#94a3b8', fontSize: '13px', textAlign: 'center', padding: '20px' }}>
                            최근 등급이 강등된 제조사가 없습니다.
                        </div>
                    ) : (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                            {downgradedMfrs.map((item, index) => (
                                <div key={index} style={{ display: 'flex', justifyContent: 'space-between', padding: '12px 16px', borderRadius: '10px', backgroundColor: '#fff5f5', border: '1px solid #fed7d7' }}>
                                    <span style={{ fontSize: '13.5px', fontWeight: '600', color: '#c53030' }}>{item.mfrName}</span>
                                    <span style={{ fontSize: '13.5px', fontWeight: '700', color: '#9b2c2c' }}>
                                        {item.prevGrade}등급 → {item.currGrade}등급 ({item.date})
                                    </span>
                                </div>
                            ))}
                        </div>
                    )}
                </div>
            </div>

            {/* 데이터 테이블 영역 */}
            <DashboardDataTable
                title="📋 상세 점검 내역"
                rowData={audits}
                columnDefs={colDefs}
                defaultPageSize={20}
            />

            {showSearchModal && (
                <ManufacturerSearchModal 
                    onClose={() => setShowSearchModal(false)}
                    onSelect={handleSelectManufacturer}
                />
            )}
        </AnalyticsDashboardShell>
    );
};

export default ManufacturerAuditDashboard;
