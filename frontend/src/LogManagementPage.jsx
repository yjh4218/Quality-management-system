/**
 * @fileoverview [기능 정의] 주요 엔티티 변경 감사 로그(`AuditLog`)를 조회하고 조건부 서식·복구/롤백을 수행하는 관리자 감사 페이지입니다.
 * @description
 * - 주요 역할: 감사 로그 목록 조회, 액션별 색상 범례(`GridColorLegendPopover`), 사용자 정의 조건부 서식(`GridConditionalFormattingModal`), JSON Diff 비교, 품목/제조사 복원·영구삭제 및 감사 로그 롤백을 제공합니다.
 * - 날짜 범위 정책: `getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS)`를 통해 기본 3개월 기간 필터를 적용합니다.
 * - 권한: `usePermissions(user)`의 `logs` 삭제 권한(`canDelete('logs')`) 및 관리자(`isAdmin`) 권한으로 복구/영구삭제/롤백 작업을 제어합니다.
 * - 스타일링: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용).
 * @api `getAdminLogs`, `restoreProduct`, `hardDeleteProduct`, `restoreManufacturer`, `hardDeleteManufacturer`, `rollbackAuditLog` (`/api/admin/logs/**`, `/api/admin/trash/**`)
 * @related `usePermissions`, `GridColorLegendPopover`, `GridConditionalFormattingModal`, `useDateRangePreset`
 */
import React, { useState, useEffect, useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { getAdminLogs, restoreProduct, hardDeleteProduct, restoreManufacturer, hardDeleteManufacturer, rollbackAuditLog } from './api';
import { usePermissions } from './usePermissions';
import GridColorLegendPopover from './components/common/GridColorLegendPopover';
import GridConditionalFormattingModal from './components/common/GridConditionalFormattingModal';
import { DEFAULT_RANGE_MONTHS, formatLocalDate, getDefaultDateRangeMonths } from './hooks/useDateRangePreset';

const LOG_LEGENDS = [
    {
        title: '감사 로그 액션 기본 규칙',
        items: [
            { label: 'CREATE (신규 생성)', desc: '신규 품목/제조사/클레임/BOM 등록 이력', bg: '#f6ffed', text: '#389e0d', border: '#b7eb8f' },
            { label: 'UPDATE (정보 수정)', desc: '기존 데이터 변경 및 주석 저장 이력', bg: '#e6f7ff', text: '#096dd9', border: '#91d5ff' },
            { label: 'DELETE (데이터 삭제)', desc: '데이터 삭제 (휴지통 이동) 이력', bg: '#fff1f0', text: '#cf1322', border: '#ffa39e' },
            { label: 'EXPORT (엑셀 다운로드)', desc: '보고서 및 데이터 엑셀 내보내기 이력', bg: '#f9f0ff', text: '#722ed1', border: '#d3adf7' },
            { label: 'LOGIN / LOGOUT', desc: '사용자 로그인 및 로그아웃 접속 이력', bg: '#e6fffb', text: '#08979c', border: '#87e8de' }
        ]
    }
];

const LOG_FORMATTABLE_COLUMNS = [
    { field: 'modifierName', headerName: '변경자 성함' },
    { field: 'modifierUsername', headerName: 'ID (로그인)' },
    { field: 'modifierCompany', headerName: '소속(업체명)' },
    { field: 'entityType', headerName: '유형' },
    { field: 'action', headerName: '액션' },
    { field: 'entityId', headerName: '대상 ID' },
    { field: 'ipAddress', headerName: '접속 IP' }
];

const LogManagementPage = ({ user }) => {
    // 권한 확인 및 조건부 서식 모달/사용자 정의 규칙(localStorage 영속화) 상태
    const { canEdit, canDelete } = usePermissions(user);
    const isAdmin = user?.roles?.some(r => r.authority?.includes('ADMIN')) || user?.role === 'ADMIN';
    const [isFormattingModalOpen, setIsFormattingModalOpen] = useState(false);
    const [customRules, setCustomRules] = useState(() => {
        try {
            const saved = localStorage.getItem('log_grid_custom_rules');
            return saved ? JSON.parse(saved) : [];
        } catch {
            return [];
        }
    });

    /**
     * 사용자 정의 조건부 서식 규칙을 상태와 `localStorage`에 저장합니다.
     * @param {Array<Object>} newRules - 저장할 서식 규칙 배열
     */
    const handleSaveCustomRules = (newRules) => {
        setCustomRules(newRules);
        localStorage.setItem('log_grid_custom_rules', JSON.stringify(newRules));
    };

    const getCellStyle = (field, value, fallbackStyle = null) => {
        if (!customRules || customRules.length === 0) return fallbackStyle;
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
    // 감사 로그 그리드 데이터, 선택된 상세 로그 및 상세 모달 오픈 상태
    const [rowData, setRowData] = useState([]);
    const [selectedLog, setSelectedLog] = useState(null);
    const [isModalOpen, setIsModalOpen] = useState(false);

    const fieldTranslations = {
        'AuditDate': '점검 일자',
        'AuditType': '점검 유형',
        'Auditor': '점검 담당자',
        'TotalScore': '총점 (%)',
        'Grade': '등급',
        'PositiveFeedback': '긍정적 피드백',
        'NegativeFeedback': '부적합 항목',
        'FinalEvaluation': '최종 평가',
        'results': '점검 결과',
        'groupResults': '그룹 총평',
        'Score': '점수',
        'MaxScore': '배점',
        'Status': '상태',
        'Comment': '비고',
        'GroupFeedback': '그룹별 총평',
        'Manufacturer': '제조사'
    };
    
    // 필터 상태 (기본 3개월)
    const [filters, setFilters] = useState(() => {
        const range = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
        return {
            startDate: range.startDate,
            endDate: range.endDate,
            entityType: '',
            entityId: ''
        };
    });

    /**
     * 현재 필터 조건(`filters`)으로 관리자 감사 로그를 최대 1000건까지 조회합니다.
     */
    const fetchLogs = async () => {
        try {
            // 1. 필터 조건 포함하여 감사 로그 API 호출
            const res = await getAdminLogs({ ...filters, size: 1000 });
            // 2. 페이징 응답 content를 그리드 데이터에 반영
            setRowData(res.data.content || []);
        } catch (error) {
            // 3. 조회 실패 시 경고 알림
            alert("로그 정보를 불러오지 못했습니다.");
        }
    };

    // 엔티티 유형 필터 변경 시 감사 로그 자동 재조회 (기간/ID는 조회 버튼으로 수동 실행)
    useEffect(() => {
        fetchLogs();
    }, [filters.entityType]); // Refetch on type change or manually via button

    /**
     * 특정 감사 로그 시점의 이전 데이터 스냅샷으로 엔티티를 롤백(덮어쓰기)합니다.
     * @param {number} logId - 롤백 대상 감사 로그 ID
     */
    const handleRollback = async (logId) => {
        // 1. 롤백 실행 여부 사용자 확인
        if (!window.confirm("선택하신 시점의 이전 데이터 내용으로 항목을 롤백(덮어쓰기)하시겠습니까?")) return;
        try {
            // 2. 롤백 API 호출 및 모달 닫기
            await rollbackAuditLog(logId);
            alert("롤백 성공적으로 처리되었습니다.");
            setIsModalOpen(false);
            // 3. 감사 로그 목록 재조회
            fetchLogs();
        } catch (err) {
            alert(err.response?.data?.message || "롤백 실패");
        }
    };

    /**
     * `DELETE` 액션 로그에 해당하는 소프트 삭제 품목/제조사를 복구합니다.
     * @param {Object} params - AG Grid 셀 렌더러 파라미터 (`params.data`)
     */
    const handleRestore = async (params) => {
        const { entityType, entityId, action } = params.data;
        // 1. DELETE 액션 여부 검증
        if (action !== 'DELETE') {
            alert("복구는 '삭제(DELETE)' 항목에 대해서만 가능합니다.");
            return;
        }

        // 2. 사용자 확인창 검증
        if (!window.confirm(`${entityType} [ID: ${entityId}] 항목을 복구하시겠습니까?`)) return;

        try {
            // 3. 엔티티 유형별 복구 API 분기 호출
            if (entityType === 'PRODUCT') {
                await restoreProduct(entityId);
            } else if (entityType === 'MANUFACTURER') {
                await restoreManufacturer(entityId);
            } else {
                alert("지원하지 않는 엔티티 타입입니다.");
                return;
            }
            // 4. 복구 완료 안내 및 로그 목록 갱신
            alert("복구되었습니다.");
            fetchLogs();
        } catch (err) {
            alert("복구 실패");
        }
    };

    /**
     * 선택된 품목/제조사 엔티티를 DB에서 영구 삭제(Hard Delete)합니다.
     * @param {Object} params - AG Grid 셀 렌더러 파라미터 (`params.data`)
     */
    const handleHardDelete = async (params) => {
        const { entityType, entityId } = params.data;
        // 1. 되돌릴 수 없는 영구 삭제 확인창 검증
        if (!window.confirm(`${entityType} [ID: ${entityId}] 항목을 시스템에서 영구적으로 삭제하시겠습니까? 이 작업은 되돌릴 수 없습니다.`)) return;

        try {
            // 2. 엔티티 유형별 영구 삭제 API 분기 호출
            if (entityType === 'PRODUCT') {
                await hardDeleteProduct(entityId);
            } else if (entityType === 'MANUFACTURER') {
                await hardDeleteManufacturer(entityId);
            } else {
                alert("지원하지 않는 엔티티 타입입니다.");
                return;
            }
            // 3. 영구 삭제 완료 안내 및 로그 목록 갱신
            alert("영구 삭제되었습니다.");
            fetchLogs();
        } catch (err) {
            alert("영구 삭제 실패");
        }
    };

    const ActionsRenderer = (params) => {
        const { action } = params.data;
        const disabled = !canDelete('logs');
        return (
            <div style={{ display: 'flex', gap: '8px', alignItems: 'center', height: '100%', opacity: disabled ? 0.5 : 1 }}>
                {action === 'DELETE' && (
                    <button
                        onClick={() => !disabled && handleRestore(params)}
                        disabled={disabled}
                        style={{ fontSize: '11px', padding: '4px 8px', backgroundColor: '#4CAF50', color: 'white', border: 'none', borderRadius: '4px', cursor: disabled ? 'not-allowed' : 'pointer' }}
                    >
                        복구
                    </button>
                )}
                <button
                    onClick={() => !disabled && handleHardDelete(params)}
                    disabled={disabled}
                    style={{ fontSize: '11px', padding: '4px 8px', backgroundColor: '#f44336', color: 'white', border: 'none', borderRadius: '4px', cursor: disabled ? 'not-allowed' : 'pointer' }}
                >
                    영구 삭제
                </button>
            </div>
        );
    };

    const colDefs = useMemo(() => [
        { field: "modifiedAt", headerName: "변경 일시", width: 180, valueFormatter: p => p.value?.replace('T', ' ') },
        { field: "modifierName", headerName: "변경자 성함", width: 120, cellStyle: p => getCellStyle('modifierName', p.value) },
        { field: "modifierUsername", headerName: "ID (로그인)", width: 120, cellStyle: p => getCellStyle('modifierUsername', p.value) },
        { field: "modifierCompany", headerName: "소속(업체명)", width: 150, cellStyle: p => getCellStyle('modifierCompany', p.value) },
        {
            field: "entityType", headerName: "유형", width: 110, cellStyle: p => {
                const fallback = (() => {
                    if (p.value === 'PRODUCT') return { color: '#003366', fontWeight: 'bold' };
                    if (p.value === 'CLAIM') return { color: '#e67e22', fontWeight: 'bold' };
                    if (p.value === 'INBOUND') return { color: '#27ae60', fontWeight: 'bold' };
                    if (p.value === 'MANUFACTURER') return { color: '#2c3e50', fontWeight: 'bold' };
                    if (p.value === 'BRAND') return { color: '#8e44ad', fontWeight: 'bold' };
                    if (p.value === 'ACCESS') return { color: '#3498db', fontWeight: 'bold' };
                    if (p.value === 'VIEW') return { color: '#1abc9c', fontWeight: 'bold' };
                    return null;
                })();
                return getCellStyle('entityType', p.value, fallback);
            }
        },
        {
            field: "action", headerName: "액션", width: 110, cellStyle: p => {
                const fallback = (() => {
                    if (p.value === 'CREATE') return { color: 'green', fontWeight: 'bold' };
                    if (p.value === 'UPDATE') return { color: 'blue', fontWeight: 'bold' };
                    if (p.value === 'DELETE') return { color: 'red', fontWeight: 'bold' };
                    if (p.value === 'EXPORT') return { color: '#8e44ad', fontWeight: 'bold' };
                    if (p.value === 'LOGIN') return { color: '#2980b9', fontWeight: 'bold' };
                    if (p.value === 'LOGOUT') return { color: '#7f8c8d', fontWeight: 'bold' };
                    if (p.value === 'OPEN') return { color: '#16a085', fontWeight: 'bold' };
                    return null;
                })();
                return getCellStyle('action', p.value, fallback);
            }
        },
        { field: "description", headerName: "변경 상세 정보", flex: 1 },
        {
            headerName: "시스템 제어",
            cellRenderer: ActionsRenderer,
            width: 180,
            sortable: false,
            filter: false
        }
    ], [canDelete, customRules]);

    const JsonDiffViewer = ({ oldStr, newStr }) => {
        if (!oldStr || oldStr === '-' || oldStr === 'HARD_DELETED' || oldStr.startsWith('{"warning"')) {
            return <div style={{ padding: '10px', color: '#555' }}>{oldStr || '데이터 없음'} <br/> ➡️ <br/> {newStr}</div>;
        }

        const fieldTranslations = {
            'productName': '제품명(한글)', 'englishProductName': '제품명(영문)', 'brand': '브랜드', 'manufacturer': '제조사',
            'capacity': '용량', 'weight': '중량', 'recycleGrade': '재활용 등급', 'recycleEvalNo': '재활용 평가번호',
            'recycleMaterial': '재활용 재질분류', 'parentItemCode': '부모 품목코드', 'isParent': '모품목 여부',
            'isMaster': '마스터 제품 여부', 'isPlanningSet': '기획세트 여부', 'ingredients': '전성분', 'imagePath': '제품 이미지',
            'dimensions': '제품 체적', 'width': '가로', 'length': '세로', 'height': '높이',
            'widthInch': '가로(inch)', 'lengthInch': '세로(inch)', 'heightInch': '높이(inch)',
            'volume': '부피', 'capacityFlOz': '용량(fl.oz)', 'weightOz': '중량(oz)',
            'certStandard': '제품표준서', 'certMsds': 'MSDS', 'certFunction': '기능성보고서', 'certExpiry': '유통기한설정서류',
            'inboxInfo': '인박스 정보', 'outboxInfo': '아웃박스 정보', 'palletInfo': '팔레트 정보', 'channels': '유통국가',
            'components': '구성품', 'packagingCertificates': '사양서/성적서', 'active': '상태',
            'itemCode': '품목코드', 'createdAt': '생성일시', 'status': '상태', 'description': '설명',
            'hasInbox': '인박스 유무', 'inboxWidth': '인박스 가로', 'inboxLength': '인박스 세로', 'inboxHeight': '인박스 높이',
            'inboxWidthInch': '인박스 가로(inch)', 'inboxLengthInch': '인박스 세로(inch)', 'inboxHeightInch': '인박스 높이(inch)',
            'inboxQuantity': '인박스 수량', 'inboxWeight': '중량(kg)', 'inboxWeightLbs': '중량(lbs)',
            'outboxWidth': '가로(mm)', 'outboxLength': '세로(mm)', 'outboxHeight': '높이(mm)',
            'outboxWidthInch': '가로(in)', 'outboxLengthInch': '세로(in)', 'outboxHeightInch': '높이(in)',
            'outboxQuantity': '수량(ea)', 'outboxWeight': '중량(kg)', 'outboxWeightLbs': '중량(lbs)',
            'palletWidth': '가로(mm)', 'palletLength': '세로(mm)', 'palletHeight': '높이(mm)',
            'palletWidthInch': '가로(in)', 'palletLengthInch': '세로(in)', 'palletHeightInch': '높이(in)',
            'palletQuantity': '적재수량(ea)',
            'productType': '제품구분',
            'productionDate': '생산일자', 'containerImages': '용기 사진', 'boxImages': '단상자 사진',
            'loadImages': '적재 사진', 'rejectionReason': '반려사유', 'isDisclosed': '제조사 공개여부',
            'id': '고유 ID', 'name': '이름', 'category': '분류', 'identificationCode': '식별코드',
            'packagingMaterial': '포장재질 정보',
            'manufacturerContainer': '제조사(용기)', 'manufacturerLabel': '제조사(라벨)', 'manufacturerOuterBox': '제조사(단상자)', 'manufacturerEtc': '제조사(기타)',
            'materialBody': '재질(본체)', 'weightBody': '중량(본체)', 'materialCap': '재질(캡)', 'weightCap': '중량(캡)',
            'materialPump': '재질(펌프)', 'weightPump': '중량(펌프)', 'materialSealing': '재질(실링)', 'weightSealing': '중량(실링)',
            'materialLabel': '재질(라벨)', 'weightLabel': '중량(라벨)', 'materialTool': '재질(어플리케이터)', 'weightTool': '중량(어플리케이터)',
            'materialPacking': '재질(포장재)', 'weightPacking': '중량(포장재)', 'materialOuterBox': '재질(아웃박스)', 'weightOuterBox': '중량(아웃박스)',
            'materialEtc': '재질(기타)', 'weightEtc': '중량(기타)', 'materialRemarks': '재질/부자재 비고',
            // Claim fields
            'receiptDate': '접수일', 'claimNumber': '클레임 번호', 'lotNumber': 'LOT 번호', 'occurrenceQty': '발생 수량',
            'qualityStatus': '상시 상태', 'mfrStatus': '제조사 상태', 'terminationDate': '품질 종결일', 'mfrTerminationDate': '제조사 종결일',
            'claimContent': '클레임 내용', 'primaryCategory': '대분류', 'secondaryCategory': '중분류', 'tertiaryCategory': '소분류',
            'sharedWithManufacturer': '제조사 공유 여부', 'qualityRemarks': '품질 비고', 'mfrRemarks': '제조사 비고',
            'rootCauseAnalysis': '원인 분석(품질)', 'preventativeAction': '재발 방지(품질)',
            'mfrRootCauseAnalysis': '원인 분석(제조사)', 'mfrPreventativeAction': '재발 방지(제조사)',
            'registrationDate': '등록일',
            // Manufacturer Audit fields
            'auditDate': '점검일자', 'auditType': '점검구분', 'auditor': '점검자', 'totalScore': '총점', 'grade': '등급',
            'positiveFeedback': '긍정적 부분', 'negativeFeedback': '부적합 항목', 'finalEvaluation': '최종평가'
        };

        const formatFriendly = (val, key) => {
            if (val === null || val === undefined || val === '') return '없음';
            if (typeof val === 'boolean') return val ? '예(O)' : '아니오(X)';
            if (Array.isArray(val)) {
                if (val.length === 0) return '없음';
                return val.map(v => formatFriendly(v, null)).join(', ');
            }
            if (typeof val === 'object') {
                if (val.name) return val.name; // For brand/manufacturer objects
                if (val.fileName) return val.fileName; // For file objects
                return Object.entries(val)
                    .filter(([k, v]) => v !== null && v !== '' && v !== false)
                    .map(([k, v]) => `${fieldTranslations[k] || k}: ${formatFriendly(v, k)}`)
                    .join(' | ');
            }
            // If it's a URL path, get the filename
            if (typeof val === 'string' && (val.startsWith('http') || val.startsWith('/uploads'))) {
                let fileName = decodeURIComponent(val.split('/').pop());
                const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_/;
                const shortUuidRegex = /_[0-9a-f]{8}(\.[a-zA-Z0-9]+)$/;
                return fileName.replace(uuidRegex, '').replace(shortUuidRegex, '$1');
            }
            return String(val);
        };

        let oldObj = {}, newObj = {};
        try { oldObj = JSON.parse(oldStr); } catch(e) { oldObj = { value: oldStr }; }
        try { newObj = JSON.parse(newStr); } catch(e) { newObj = { value: newStr }; }

        if (typeof oldObj !== 'object' || typeof newObj !== 'object' || Array.isArray(oldObj)) {
            return (
                <div style={{ padding: '10px', fontSize: '13px' }}>
                    <div style={{ color: '#e74c3c', textDecoration: 'line-through' }}>{oldStr}</div>
                    <div style={{ color: '#2ecc71', fontWeight: 'bold', marginTop: '5px' }}>{newStr}</div>
                </div>
            );
        }

        const allKeys = Array.from(new Set([...Object.keys(oldObj), ...Object.keys(newObj)]));

        return (
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12px' }}>
                <thead>
                    <tr style={{ backgroundColor: '#f1f8f5', borderBottom: '2px solid #28a745' }}>
                        <th style={{ padding: '10px', textAlign: 'left', width: '20%', color: '#155724' }}>항목 (Field)</th>
                        <th style={{ padding: '10px', textAlign: 'left', width: '40%', color: '#155724' }}>변경 전 (Old Value)</th>
                        <th style={{ padding: '10px', textAlign: 'left', width: '40%', color: '#155724' }}>변경 후 (New Value)</th>
                    </tr>
                </thead>
                <tbody>
                    {allKeys.map(key => {
                        const oldV = oldObj[key];
                        const newV = newObj[key];
                        const oldS = formatFriendly(oldV, key);
                        const newS = formatFriendly(newV, key);
                        
                        // Ignore unchanged fields for cleaner UI, unless creating/deleting
                        if (oldS === newS) return null;
                        
                        const displayKey = fieldTranslations[key] || key;

                        return (
                            <tr key={key} style={{ borderBottom: '1px solid #e9ecef', backgroundColor: '#fff8e1' }}>
                                <td style={{ padding: '8px', fontWeight: 'bold', color: '#555' }}>{displayKey}</td>
                                <td style={{ padding: '8px', color: '#e74c3c', wordBreak: 'break-all', textDecoration: (oldS && oldS !== '없음') ? 'line-through' : 'none' }}>
                                    {oldS}
                                </td>
                                <td style={{ padding: '8px', color: '#2ecc71', wordBreak: 'break-all', fontWeight: 'bold' }}>
                                    {newS}
                                </td>
                            </tr>
                        );
                    })}
                </tbody>
            </table>
        );
    };

    return (
        <div style={{ padding: '20px', height: '100%', display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>
            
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
                            📜 시스템 변경 및 감사 이력 (Global Audit Log)
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button 
                            onClick={fetchLogs} 
                            className="secondary" 
                            style={{ padding: '8px 16px', fontSize: '13px', fontWeight: 'bold' }}
                        >
                            🔄 로그 새로고침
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
                    <div style={{ color: '#64748b', fontSize: '13px' }}>
                        시스템 내 모든 변경 사항을 추적합니다. (더블 클릭 시 상세 데이터 확인)
                    </div>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        {/* 🎨 색상 범례 팝오버 */}
                        <GridColorLegendPopover 
                            legends={LOG_LEGENDS}
                            customRules={customRules}
                            onDeleteCustomRule={(idx) => {
                                handleSaveCustomRules(customRules.filter((_, i) => i !== idx));
                            }}
                        />

                        {/* ⚙️ 조건부 서식 설정 (관리자 전용) */}
                        {isAdmin && (
                            <button
                                type="button"
                                className="outline"
                                onClick={() => setIsFormattingModalOpen(true)}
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

                        <button 
                            className="outline" 
                            onClick={() => alert("로그 내역 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                        <button 
                            className="primary" 
                            onClick={fetchLogs} 
                            style={{ backgroundColor: '#2563eb', padding: '10px 24px', fontWeight: 'bold', fontSize: '14px' }}
                        >
                            🔍 조회
                        </button>
                        <button 
                            className="outline" 
                            onClick={() => {
                                const range = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
                                setFilters({ startDate: range.startDate, endDate: range.endDate, entityType: '', entityId: '' });
                            }} 
                            style={{ padding: '10px 16px', fontSize: '14px' }}
                        >
                            ♻️ 초기화
                        </button>
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    
                    {/* 1. 기간 (날짜 + ⚡빠른선택) */}
                    <div style={{ gridColumn: 'span 2', minWidth: '420px' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                            <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'flex', alignItems: 'center', gap: '4px', margin: 0 }}>🗓️ 변경 기간</label>
                            <div style={{ display: 'flex', gap: '4px' }}>
                                {[
                                    { label: '오늘', days: 0 },
                                    { label: '1주일', days: 7 },
                                    { label: '1개월', months: 1 },
                                    { label: '3개월', months: 3 },
                                    { label: '1년', years: 1 }
                                ].map((p, idx) => (
                                    <button
                                        key={idx}
                                        type="button"
                                        onClick={() => {
                                            const end = new Date();
                                            const start = new Date();
                                            if (p.days !== undefined) start.setDate(end.getDate() - p.days);
                                            else if (p.months !== undefined) start.setMonth(end.getMonth() - p.months);
                                            else if (p.years !== undefined) start.setFullYear(end.getFullYear() - p.years);
                                            setFilters(prev => ({ ...prev, startDate: formatLocalDate(start), endDate: formatLocalDate(end) }));
                                        }}
                                        style={{
                                            padding: '2px 8px',
                                            fontSize: '11px',
                                            fontWeight: '600',
                                            borderRadius: '4px',
                                            border: '1px solid #cbd5e1',
                                            backgroundColor: '#f8fafc',
                                            color: '#475569',
                                            cursor: 'pointer'
                                        }}
                                    >
                                        {p.label}
                                    </button>
                                ))}
                            </div>
                        </div>
                        <div style={{ display: 'flex', gap: '5px', alignItems: 'center' }}>
                            <input type="date" value={filters.startDate} onChange={e => setFilters({...filters, startDate: e.target.value})} style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} />
                            <span style={{ color: '#94a3b8' }}>~</span>
                            <input type="date" value={filters.endDate} onChange={e => setFilters({...filters, endDate: e.target.value})} style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} />
                        </div>
                    </div>

                    {/* 2. 섹터/유형 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📂 변경 유형</label>
                        <select value={filters.entityType} onChange={e => setFilters({...filters, entityType: e.target.value})} style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff', height: '38px' }}>
                            <option value="">전체 유형</option>
                            <option value="PRODUCT">제품 관리</option>
                            <option value="CLAIM">클레임 관리</option>
                            <option value="INBOUND">입고 품질</option>
                            <option value="MANUFACTURER">제조사 관리</option>
                            <option value="BRAND">브랜드 관리</option>
                            <option value="ROLE_PERMISSIONS_UPDATE">역할 권한 변경 (Diff)</option>
                            <option value="DOCUMENT_RE_REQUEST">서류 독촉 및 재발송</option>
                            <option value="MANUFACTURER_INVITE_CREATE">제조사 초대 생성</option>
                            <option value="USER_APPROVE">사용자 계정 승인</option>
                            <option value="ACCESS">시스템 접속</option>
                            <option value="VIEW">페이지 열람</option>
                        </select>
                    </div>

                    {/* 3. 검색어/ID */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔍 대상 ID/검색</label>
                        <input 
                            placeholder="ID 또는 품목코드 검색" 
                            value={filters.entityId} 
                            onChange={e => setFilters({...filters, entityId: e.target.value})} 
                            onKeyDown={e => e.key === 'Enter' && fetchLogs()}
                            style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} 
                        />
                    </div>
                </div>
            </div>

            <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', minHeight: 0 }}>
                <AgGridReact theme="legacy"
                    rowData={rowData}
                    columnDefs={colDefs}
                    pagination={true}
                    paginationPageSize={50}
                    animateRows={true}
                    onRowDoubleClicked={(e) => {
                        setSelectedLog(e.data);
                        setIsModalOpen(true);
                    }}
                    getRowStyle={params => {
                        if (!params.data) return null;
                        if (params.data.action === 'DELETE') return { backgroundColor: '#fff5f5' };
                        return null;
                    }}
                />
            </div>

            {/* 변경 이력 상세 모달 */}
            {isModalOpen && selectedLog && (
                <div style={{
                    position: 'fixed', top: 0, left: 0, width: '100%', height: '100%',
                    backgroundColor: 'rgba(0,0,0,0.5)', display: 'flex', justifyContent: 'center', alignItems: 'center', zIndex: 1000
                }}>
                    <div style={{
                        backgroundColor: 'white', padding: '25px', borderRadius: '12px', width: '800px', maxHeight: '80vh', border: '1px solid #ccc',
                        display: 'flex', flexDirection: 'column',
                    }}>
                        <h3 style={{ margin: '0 0 15px 0', borderBottom: '2px solid #eee', paddingBottom: '10px' }}>
                            🔍 변경 상세 내역 [{selectedLog.action}]
                        </h3>
                        <div style={{ fontSize: '13px', marginBottom: '15px' }}>
                            <strong>대상:</strong> {selectedLog.entityType} (ID: {selectedLog.entityId}) <br/>
                            <strong>변경자:</strong> {selectedLog.modifierName || selectedLog.modifier} (ID: {selectedLog.modifierUsername || '-'}, 소속: {selectedLog.modifierCompany || '시스템'}) <br/>
                            <strong>변경일시:</strong> {selectedLog.modifiedAt?.replace('T', ' ')} <br/>
                            <strong>설명:</strong> {selectedLog.description}
                        </div>
                        
                        <div style={{ flex: 1, overflowY: 'auto', border: '1px solid #ddd', borderRadius: '8px', backgroundColor: '#fafafa' }}>
                            {selectedLog.changeDetail && selectedLog.changeDetail !== '[]' ? (
                                <div style={{ padding: '15px' }}>
                                    <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '13px' }}>
                                        <thead>
                                            <tr style={{ background: '#f8fafc', borderBottom: '2px solid #3b82f6' }}>
                                                <th style={{ padding: '10px', textAlign: 'left', width: '30%' }}>항목</th>
                                                <th style={{ padding: '10px', textAlign: 'left', width: '35%' }}>변경 전</th>
                                                <th style={{ padding: '10px', textAlign: 'left', width: '35%' }}>변경 후</th>
                                            </tr>
                                        </thead>
                                        <tbody>
                                            {JSON.parse(selectedLog.changeDetail).map((c, i) => (
                                                <tr key={i} style={{ borderBottom: '1px solid #f1f5f9' }}>
                                                    <td style={{ padding: '10px', fontWeight: 'bold' }}>{fieldTranslations[c.field] || c.field}</td>
                                                    <td style={{ padding: '10px', color: '#ef4444', textDecoration: 'line-through' }}>{c.oldValue || '-'}</td>
                                                    <td style={{ padding: '10px', color: '#10b981', fontWeight: 'bold' }}>{c.newValue || '-'}</td>
                                                </tr>
                                            ))}
                                        </tbody>
                                    </table>
                                </div>
                            ) : (
                                <JsonDiffViewer oldStr={selectedLog.oldValue} newStr={selectedLog.newValue} />
                            )}
                        </div>

                        <div className="modal-footer" style={{ display: 'flex', justifyContent: 'flex-end', marginTop: '20px', paddingTop: '15px', borderTop: '1px solid #edf2f7', gap: '10px' }}>
                            <button onClick={() => setIsModalOpen(false)} className="secondary" style={{ minWidth: '80px' }}>닫기</button>
                            {['PRODUCT', 'CLAIM', 'INBOUND'].includes(selectedLog.entityType) && selectedLog.oldValue !== '-' && selectedLog.oldValue !== 'HARD_DELETED' && !selectedLog.oldValue?.startsWith('{"warning"') && (
                                <button 
                                    onClick={() => handleRollback(selectedLog.id)} 
                                    disabled={!canEdit('logs')}
                                    className="primary"
                                    style={{ 
                                        padding: '10px 20px', 
                                        backgroundColor: '#d97706', 
                                        color: 'white', 
                                        border: 'none', 
                                        borderRadius: '4px', 
                                        cursor: canEdit('logs') ? 'pointer' : 'not-allowed', 
                                        fontWeight: 'bold',
                                        opacity: canEdit('logs') ? 1 : 0.5,
                                        minWidth: '150px'
                                    }}
                                >
                                    🔄 이 시점으로 복원(롤백)
                                </button>
                            )}
                        </div>
                    </div>
                </div>
            )}

            {/* 조건부 서식 설정 모달 (관리자 전용) */}
            <GridConditionalFormattingModal
                isOpen={isFormattingModalOpen}
                onClose={() => setIsFormattingModalOpen(false)}
                columns={LOG_FORMATTABLE_COLUMNS}
                rules={customRules}
                legends={LOG_LEGENDS}
                gridId="log_management"
                user={user}
                onSave={handleSaveCustomRules}
            />
        </div>
    );
};

export default LogManagementPage;
