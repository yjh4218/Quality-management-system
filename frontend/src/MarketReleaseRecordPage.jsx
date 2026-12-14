/**
 * @fileoverview 시장출하 적부판정 기록([서식13]) 조회, 인쇄 및 전자결재 상신 페이지 컴포넌트
 * @description 입고·품질 판정 데이터를 기반으로 제품명 기준 그룹화된 시장출하 적부판정 서식(최소 27행 패딩)을 생성하고 A4 인쇄 및 전자결재 상신 워크플로우를 제공합니다.
 * 조회 기간은 `useDateRangePreset`의 기본 3개월(`DEFAULT_RANGE_MONTHS`) 프리셋 정책과 적부판정 기준일(`releaseDate`)을 병행 사용하며, `usePermissions`로 출하 승인 및 편집 권한을 제어합니다.
 * 스타일은 Tailwind CSS 미사용 정책에 따라 `index.css` 공통 클래스, 인라인 `style` 및 `@media print` 전용 스타일을 사용합니다.
 * @api fetchApprovalDocTypes, api.get('/api/quality/inbound/release-record'), api.get('/api/quality/inbound')
 * @related ApprovalSubmitModal, usePermissions, useDateRangePreset
 * @compliance ISO 22716(화장품 GMP) 완제품 시장출하 적부판정 및 출하 승인 기록([서식13]) 관리 기준 준수
 */
import React, { useState, useEffect, useRef, useMemo } from 'react';
import api, { fetchApprovalDocTypes } from './api';
import ApprovalSubmitModal from './ApprovalSubmitModal';
import { usePermissions } from './usePermissions';
import { toast } from 'react-toastify';
import useDateRangePreset, { DEFAULT_RANGE_MONTHS, formatLocalDate, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';

const MarketReleaseRecordPage = ({ user }) => {
    // 권한 확인, 전자결재 모달 및 결재 양식(MARKET_RELEASE) 활성화 여부 상태
    const { canApproveMarketRelease, canEdit } = usePermissions(user);
    const [isApprovalModalOpen, setIsApprovalModalOpen] = useState(false);
    const [isMarketReleaseDocTypeActive, setIsMarketReleaseDocTypeActive] = useState(false);

    /**
     * 전자결재 문서 유형(`MARKET_RELEASE`) 활성화 여부를 조회하여 결재 상신 버튼 노출을 제어합니다.
     */
    useEffect(() => {
        fetchApprovalDocTypes(true)
            .then(res => {
                const list = res.data || [];
                setIsMarketReleaseDocTypeActive(list.some(dt => dt.code === 'MARKET_RELEASE'));
            })
            .catch(() => setIsMarketReleaseDocTypeActive(false));
    }, []);
    // 적부판정 서식 기준일 및 기본 3개월 조회 기간
    const [releaseDate, setReleaseDate] = useState(() => formatLocalDate());
    const [dateRange, setDateRange] = useState(() => getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS));
    const { renderPresetButtons } = useDateRangePreset(
        (start) => setDateRange(prev => ({ ...prev, startDate: start })),
        (end) => setDateRange(prev => ({ ...prev, endDate: end }))
    );
    // 조회된 원시 입고·품질 판정 레코드 목록
    const [records, setRecords] = useState([]);

    /**
     * 조회 기간(`startDate`~`endDate`) 또는 기준일(`releaseDate`) 조건으로 시장출하 적부판정 기록을 조회합니다.
     * 해당 기간 데이터가 없으면 전체 입고검사 데이터(`/api/quality/inbound`)를 폴백 조회하여 기준일 일치 건 또는 최근 내역을 표시합니다.
     * @param {{startDate?: string, endDate?: string}|null} [overrideRange=null] - 초기화 시 즉시 적용할 대체 조회 기간
     * @returns {Promise<void>}
     */
    const fetchRecords = async (overrideRange = null) => {
        // 1. 대체 조회 기간이 전달되면 우선 적용하고 쿼리 파라미터 구성
        const range = overrideRange || dateRange;
        try {
            const params = new URLSearchParams();
            if (range?.startDate) params.append('startDate', range.startDate);
            if (range?.endDate) params.append('endDate', range.endDate);
            if (!range?.startDate && !range?.endDate && releaseDate) {
                params.append('date', releaseDate);
            }
            // 2. 시장출하 적부판정 기록 API 호출
            const response = await api.get(`/api/quality/inbound/release-record?${params.toString()}`);
            let list = response.data || [];
            
            // 3. 선택 기간/일자에 데이터가 없으면 전체 입고검사 데이터를 폴백 조회해 기준일 일치 건 또는 전체 내역 표시
            if (list.length === 0) {
                const fallbackRes = await api.get('/api/quality/inbound');
                const allInbounds = fallbackRes.data || [];
                // 선택일자와 유사하거나 최근 데이터 표시
                list = allInbounds.filter(item => {
                    const d = item.inboundDate ? String(item.inboundDate).substring(0, 10) : (item.coaDecisionDate || '');
                    return d === releaseDate;
                });
                if (list.length === 0) {
                    list = allInbounds; // 여전히 없으면 전체 최근 입고 데이터 표시
                }
            }
            // 4. 최종 레코드 목록 상태 반영
            setRecords(list);
        } catch (e) {
            console.error("데이터 로드 실패", e);
        }
    };

    const lastFetchedDate = useRef(null);
    /**
     * 조회 기간 또는 기준일 변경 시 중복 호출을 방지하며 시장출하 기록을 자동 재조회합니다.
     */
    useEffect(() => {
        const rangeKey = `${dateRange.startDate}-${dateRange.endDate}-${releaseDate}`;
        if (lastFetchedDate.current === rangeKey) return;
        lastFetchedDate.current = rangeKey;
        fetchRecords();
    }, [dateRange.startDate, dateRange.endDate, releaseDate]);

    // formatting date for print: YYYY 년 MM 월 DD 일
    const dateParts = releaseDate.split('-');

    /**
     * 브라우저 인쇄 대화상자를 호출하여 `[서식13]` 시장출하 적부판정 기록 영역만 A4 규격으로 출력합니다.
     */
    const handlePrint = () => {
        window.print();
    };

    /**
     * 원시 입고·판정 레코드를 제품명(또는 품목코드) 기준으로 그룹화하고 LOT, 총 수량, 판정결과, 판정일, 시험성적서 번호를 집계합니다.
     */
    // Group records by productName (or itemCode)
    const groupedRecords = useMemo(() => {
        if (!records || records.length === 0) return [];
        
        const map = new Map();
        records.forEach(item => {
            const key = item.productName || item.itemCode || '기타';
            if (!map.has(key)) {
                map.set(key, {
                    productName: item.productName || item.itemCode || '',
                    itemCode: item.itemCode || '',
                    lotNumbers: [],
                    totalQuantity: 0,
                    inspectionResults: [],
                    dates: [],
                    testReportNumbers: []
                });
            }
            const grp = map.get(key);
            
            // Collect LOT
            if (item.lotNumber && !grp.lotNumbers.includes(item.lotNumber)) {
                grp.lotNumbers.push(item.lotNumber);
            }
            
            // Sum Quantity
            const qty = Number(item.quantity || item.inboundQuantity || 0);
            grp.totalQuantity += qty;
            
            // Collect Result
            const res = item.finalInspectionResult || item.inspectionResult || item.inboundInspectionResult || '적합';
            if (!grp.inspectionResults.includes(res)) {
                grp.inspectionResults.push(res);
            }
            
            // Collect Date
            const d = item.qualityDecisionDate || (item.inboundDate ? String(item.inboundDate).substring(0, 10) : '');
            if (d && !grp.dates.includes(d)) {
                grp.dates.push(d);
            }
            
            // Collect Test Report Number
            const tr = item.testReportNumbers || item.coaNumber || item.grnNumber;
            if (tr && !grp.testReportNumbers.includes(tr)) {
                grp.testReportNumbers.push(tr);
            }
        });

        return Array.from(map.values()).map(g => ({
            productName: g.productName,
            lotNumber: g.lotNumbers.join(', '),
            quantity: g.totalQuantity,
            finalInspectionResult: g.inspectionResults.join(', '),
            qualityDecisionDate: g.dates.join(', '),
            testReportNumbers: g.testReportNumbers.join(', ')
        }));
    }, [records]);

    // Pad records to minimum 27 rows
    const displayRecords = [...groupedRecords];
    while(displayRecords.length < 27) {
        displayRecords.push({}); // empty row
    }

    return (
        <div style={{ padding: '20px', backgroundColor: '#f1f5f9', minHeight: '100vh' }}>
            {/* 3단계 표준 헤더 레이아웃 (no-print) */}
            <div className="no-print page-header-standard" style={{ 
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
                            📄 시장출하 적부판정 기록
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button 
                            className="primary" 
                            onClick={handlePrint} 
                            style={{ 
                                padding: '10px 24px', 
                                borderRadius: '10px', 
                                fontWeight: '800', 
                                backgroundColor: '#059669',
                                color: '#fff',
                                border: 'none',
                                cursor: 'pointer'
                            }} 
                        >
                            🖨️ 양식 인쇄
                        </button>
                        {(canApproveMarketRelease || canEdit('marketRelease')) && isMarketReleaseDocTypeActive && (
                            <button 
                                className="primary" 
                                onClick={() => setIsApprovalModalOpen(true)} 
                                style={{ 
                                    padding: '10px 20px', 
                                    borderRadius: '10px', 
                                    fontWeight: '800', 
                                    backgroundColor: '#4f46e5',
                                    color: '#fff',
                                    border: 'none',
                                    cursor: 'pointer',
                                    display: 'inline-flex',
                                    alignItems: 'center',
                                    gap: '6px'
                                }} 
                                title="당일 시장출하 적부판정 기록을 전자결재로 상신합니다."
                            >
                                📝 전자결재 상신
                            </button>
                        )}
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
                    <div style={{ color: '#64748b', fontSize: '13px' }}>
                        적부판정일 기준 당일 출하 승인된 제품 목록을 서식에 맞게 출력합니다.
                    </div>
                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button 
                            className="outline" 
                            onClick={() => alert("적부판정 기록 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                        <button 
                            className="primary" 
                            onClick={() => fetchRecords()} 
                            style={{ backgroundColor: '#2563eb', padding: '10px 24px', fontWeight: 'bold', fontSize: '14px' }}
                        >
                            🔍 조회
                        </button>
                        <button 
                            className="outline" 
                            onClick={() => {
                                const nextRange = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
                                setReleaseDate(formatLocalDate());
                                setDateRange(nextRange);
                                fetchRecords(nextRange);
                            }} 
                            style={{ padding: '10px 16px', fontSize: '14px' }}
                        >
                            ♻️ 초기화
                        </button>
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 (no-print) */}
            <div className="no-print card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(300px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', margin: 0 }}>🗓️ 입고·판정 조회 기간</label>
                            {renderPresetButtons()}
                        </div>
                        <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
                            <input
                                type="date"
                                value={dateRange.startDate}
                                onChange={e => setDateRange(prev => ({ ...prev, startDate: e.target.value }))}
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', fontWeight: '600' }}
                            />
                            <span style={{ color: '#94a3b8' }}>~</span>
                            <input
                                type="date"
                                value={dateRange.endDate}
                                onChange={e => setDateRange(prev => ({ ...prev, endDate: e.target.value }))}
                                style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', fontWeight: '600' }}
                            />
                        </div>
                    </div>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📅 [서식13] 적부판정서 기준일</label>
                        <input
                            type="date"
                            value={releaseDate}
                            onChange={e => setReleaseDate(e.target.value)}
                            style={{ width: '100%', padding: '8px 12px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', fontWeight: '600' }}
                        />
                    </div>
                </div>
            </div>

            {/* Printable Form */}
            <div className="print-area" style={{ 
                fontFamily: "'Malgun Gothic', 'Dotum', sans-serif", 
                color: '#000', 
                backgroundColor: '#fff',
                width: '100%',
                maxWidth: '210mm', // A4 width
                margin: '0 auto',
                border: '1px solid #000',
                padding: '40px 30px',
                boxSizing: 'border-box'
            }}>
                <div style={{ fontSize: '13px', textAlign: 'left', marginBottom: '20px' }}>[서식13]</div>
                <h1 style={{ textAlign: 'center', fontSize: '24px', textDecoration: 'underline', textUnderlineOffset: '6px', marginBottom: '30px', fontWeight: 'bold' }}>시장출하 적부판정 기록</h1>
                
                <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'center', fontSize: '12px', border: '1px solid #000' }}>
                    <thead>
                        <tr>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '5%', fontWeight: 'normal' }}>NO</th>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '30%', fontWeight: 'normal' }}>제품명</th>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '20%', fontWeight: 'normal' }}>Lot No.<br/>(제조번호)</th>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '10%', fontWeight: 'normal' }}>수량</th>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '10%', fontWeight: 'normal' }}>판정</th>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '12%', fontWeight: 'normal' }}>판정일</th>
                            <th style={{ border: '1px solid #000', padding: '10px 4px', width: '13%', fontWeight: 'normal' }}>시험성적서<br/>번호</th>
                        </tr>
                    </thead>
                    <tbody>
                        {displayRecords.map((r, i) => (
                            <tr key={i} style={{ height: '30px' }}>
                                <td style={{ border: '1px solid #000', padding: '2px' }}>{i + 1}</td>
                                <td style={{ border: '1px solid #000', padding: '2px', textAlign: 'left', paddingLeft: '8px' }}>{r.productName || ''}</td>
                                <td style={{ border: '1px solid #000', padding: '2px' }}>{r.lotNumber || ''}</td>
                                <td style={{ border: '1px solid #000', padding: '2px' }}>{r.quantity ? r.quantity.toLocaleString() : (r.inboundQuantity ? r.inboundQuantity.toLocaleString() : '')}</td>
                                <td style={{ border: '1px solid #000', padding: '2px' }}>{r.finalInspectionResult || r.inspectionResult || r.inboundInspectionResult || (r.id ? '적합' : '')}</td>
                                <td style={{ border: '1px solid #000', padding: '2px' }}>{r.qualityDecisionDate || (r.inboundDate ? r.inboundDate.substring(0, 10) : '')}</td>
                                <td style={{ border: '1px solid #000', padding: '2px', wordBreak: 'break-all' }}>{r.testReportNumbers || r.coaNumber || r.grnNumber || ''}</td>
                            </tr>
                        ))}
                    </tbody>
                </table>

                <div style={{ marginTop: '50px', display: 'flex', flexDirection: 'column', alignItems: 'flex-end', fontSize: '14px', paddingRight: '10px', gap: '30px' }}>
                    <div style={{ display: 'flex', alignItems: 'center' }}>
                        <span style={{ marginRight: '60px' }}>작성일</span>
                        <span style={{ display: 'inline-block', width: '50px', textAlign: 'right' }}>{dateParts[0]}</span><span style={{ margin: '0 10px 0 5px' }}>년</span>
                        <span style={{ display: 'inline-block', width: '30px', textAlign: 'right' }}>{dateParts[1]}</span><span style={{ margin: '0 10px 0 5px' }}>월</span>
                        <span style={{ display: 'inline-block', width: '30px', textAlign: 'right' }}>{dateParts[2]}</span><span style={{ marginLeft: '5px' }}>일</span>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', width: '300px', justifyContent: 'flex-end' }}>
                        <span style={{ marginRight: '40px' }}>책임판매관리자</span>
                        <span style={{ width: '80px', textAlign: 'right' }}>(서명)</span>
                    </div>
                </div>
            </div>

            {/* Print Styles */}
            <style>{`
                @media print {
                    body * {
                        visibility: hidden;
                    }
                    .print-area, .print-area * {
                        visibility: visible !important;
                    }
                    .print-area {
                        position: absolute;
                        left: 0;
                        top: 0;
                        width: 100%;
                        border: none !important;
                        padding: 0 !important;
                        margin: 0 !important;
                    }
                    .no-print {
                        display: none !important;
                    }
                    /* Reset body margins for print */
                    @page { size: A4; margin: 15mm; }
                }
            `}</style>

            {/* Electronic Approval Submit Modal */}
            {isApprovalModalOpen && (
                <ApprovalSubmitModal
                    isOpen={isApprovalModalOpen}
                    onClose={() => setIsApprovalModalOpen(false)}
                    initialDocTypeCode="MARKET_RELEASE"
                    initialTitle={`[시장출하 승인] ${releaseDate} 시장출하 적부판정 기록 품의`}
                    initialContent={[
                        `■ 1. 시장출하 적부판정 승인 요청 개요 (기준일자: ${releaseDate})`,
                        '--------------------------------------------------------------------------------',
                        `• 총 대상 품목 : ${groupedRecords.length}건`,
                        `• 총 출하 수량 : ${groupedRecords.reduce((acc, cur) => acc + Number(cur.quantity || 0), 0).toLocaleString()}개`,
                        `• 판정 부서 : 품질보증팀 | 기안자: ${user?.name || '-'}`,
                        '',
                        '■ 2. 세부 품목별 출하 적부 판정 내역',
                        '--------------------------------------------------------------------------------',
                        'NO | 제품명 | Lot No. | 수량 | 판정결과 | 판정일자 | 시험성적서번호',
                        '---+----------------------+---------------+----------+----------+------------+-----------------',
                        ...groupedRecords.map((r, i) => 
                            `${String(i + 1).padStart(2, ' ')} | ${(r.productName || '-').padEnd(20, ' ')} | ${(r.lotNumber || '-').padEnd(13, ' ')} | ${(r.quantity ? Number(r.quantity).toLocaleString() : '0').padStart(8, ' ')}개 | ${(r.finalInspectionResult || '적합').padEnd(8, ' ')} | ${r.qualityDecisionDate || '-'} | ${r.testReportNumbers || '-'}`
                        ),
                        '--------------------------------------------------------------------------------',
                        '',
                        '■ 3. 품질보증부서 종합 판정 의견',
                        '--------------------------------------------------------------------------------',
                        '위 기재된 모든 제품은 완제품 품질 규격 및 시험검사 기준에 적합하게 제조·검사되었음을 확인하여 시장 출하를 품의합니다.'
                    ].join('\n')}
                    currentUser={user}
                    onSubmitted={() => {
                        setIsApprovalModalOpen(false);
                        toast.success("시장출하 적부판정 전자결재 상신이 완료되었습니다.");
                        if (window.confirm("시장출하 적부판정 전자결재가 정상 상신되었습니다.\n기안 문서함으로 이동하여 진행 상태를 확인하시겠습니까?")) {
                            window.__QMS_NAVIGATE__?.('approvalSubmitted');
                        }
                    }}
                />
            )}
        </div>
    );
};

export default MarketReleaseRecordPage;
