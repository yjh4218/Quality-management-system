/**
 * @fileoverview 제조사 현장 Audit(품질 점검) 내역 조회, 등록, 수정, 사진 업로드, 엑셀 보고서 출력 및 전자결재 상신을 관리하는 페이지 컴포넌트입니다.
 * @description
 * - 주요 역할 및 워크플로우: 제조사별 Audit 목록 조회(AG-Grid), 신규/수정 모달 내 점검 양식(form) 탭 및 변경 이력(history) 탭 전환, 그룹/세부항목 점수 산정, 현장 증빙 사진(긍정/부적합) 최적화 업로드, 조건부 서식 규칙 관리 및 전자결재(MFR_AUDIT) 연동을 수행합니다.
 * - 날짜 범위 정책: `useDateRangePreset` 훅(`AUDIT_RANGE_YEARS`)을 통해 기본 1년(오늘 - 1년 ~ 오늘) 기간을 초기값으로 적용합니다.
 * - 권한 및 MDI 제어: `usePermissions` 훅(`canEdit`, `canDelete`, `canApproveMfgAudit`) 및 관리자 여부(`isAdmin`)로 수정/삭제/결재/조건부 서식 설정 권한을 제어하며, 조건부 서식 규칙은 `localStorage('mfr_audit_grid_custom_rules')`에 영속화됩니다.
 * - 스타일링 정책: Tailwind CSS 미사용 — `index.css` 클래스 및 인라인 `style` 전용으로 구성되어 있습니다.
 * @api
 * - `searchManufacturerAudits` (`GET /api/manufacturer-audits`) : 조건별 제조사 Audit 목록 조회
 * - `getAuditTemplates` / `getAuditTemplate` (`GET /api/audit-templates`, `GET /api/audit-templates/{id}`) : 점검 템플릿 목록 및 상세 항목 조회
 * - `saveManufacturerAudit` (`POST /api/manufacturer-audits`, `PUT /api/manufacturer-audits/{id}`) : Audit 신규 등록 및 수정 저장
 * - `deleteManufacturerAudit` (`DELETE /api/manufacturer-audits/{id}`) : Audit 내역 삭제(휴지통 이동)
 * - `uploadAuditPhoto` (`POST /api/audit-templates/upload-photo` 등 `api.jsx` 업로드 엔드포인트) : WebP/압축 이미지 업로드
 * - `exportAuditToExcel` (`GET /api/manufacturer-audits/{id}/export/excel`) : 개별 Audit 엑셀 보고서 다운로드
 * - `getManufacturerAuditHistory` (`GET /api/manufacturer-audits/{id}/history`) : Audit 변경 이력 조회
 * - `fetchApprovalDocTypes` (`GET /api/approval-doc-types`) : 전자결재 양식(`MFR_AUDIT`) 활성화 여부 확인
 * @related
 * - 모달/팝업: `ManufacturerSearchModal`, `ApprovalSubmitModal`, `GridConditionalFormattingModal`, `CommonFilePreviewModal`
 * - 공통 컴포넌트/훅: `GridColorLegendPopover`, `usePermissions`, `useDateRangePreset` (`AUDIT_RANGE_YEARS`, `formatLocalDate`, `getDefaultDateRangeYears`), `imageCompressor` (`optimizeImage`, `runWithConcurrency`)
 * @compliance ISO 22716(화장품 GMP), ISO 13485 및 식약처(MFDS) 제조업체 현장 품질 Audit·시정조치(CAPA) 증빙 관리 기준을 준수합니다.
 */
import React, { useState, useEffect, useRef, useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import {
    searchManufacturerAudits,
    deleteManufacturerAudit,
    getAuditTemplates,
    getAuditTemplate,
    saveManufacturerAudit,
    uploadAuditPhoto,
    exportAuditToExcel,
    getManufacturerAuditHistory,
    getBaseURL,
    getFileUrl,
    fetchApprovalDocTypes
} from './api';
import { optimizeImage, runWithConcurrency, MAX_CONCURRENT_UPLOADS } from './utils/imageCompressor';
import { toast } from 'react-toastify';
import ManufacturerSearchModal from './ManufacturerSearchModal';
import { usePermissions } from './usePermissions';
import GridColorLegendPopover from './components/common/GridColorLegendPopover';
import GridConditionalFormattingModal from './components/common/GridConditionalFormattingModal';
import CommonFilePreviewModal from './components/common/CommonFilePreviewModal';
import ApprovalSubmitModal from './ApprovalSubmitModal';
import { AUDIT_RANGE_YEARS, formatLocalDate, getDefaultDateRangeYears } from './hooks/useDateRangePreset';

const MFR_AUDIT_LEGENDS = [
    {
        title: '제조사 Audit 기본 평가 등급',
        items: [
            { label: 'A 등급 (우수/적합)', desc: '총점 90% 이상 우수 평가 제조사', bg: '#f6ffed', text: '#389e0d', border: '#b7eb8f' },
            { label: 'B 등급 (보통/보완)', desc: '총점 70% ~ 89% 보통 / 보완 권고 제조사', bg: '#e6f7ff', text: '#096dd9', border: '#91d5ff' },
            { label: 'C 등급 (부적합/시정)', desc: '총점 70% 미만 시정 조치 필요 제조사', bg: '#fff1f0', text: '#cf1322', border: '#ffa39e' }
        ]
    }
];

const MFR_AUDIT_FORMATTABLE_COLUMNS = [
    { field: 'manufacturerCode', headerName: '제조사 코드' },
    { field: 'manufacturerName', headerName: '제조사명' },
    { field: 'classificationName', headerName: '분류' },
    { field: 'auditDate', headerName: '점검일자' },
    { field: 'modifierInfo', headerName: '작성자' },
    { field: 'totalScore', headerName: '총점(%)' },
    { field: 'grade', headerName: '등급' }
];

const ManufacturerAuditPage = ({ user }) => {
    // 권한, 관리자 여부 및 그리드 조건부 서식 규칙 상태 (localStorage 영속화)
    const { canEdit, canDelete, canApproveMfgAudit } = usePermissions(user);
    const isAdmin = user?.roles?.some(r => r.authority?.includes('ADMIN')) || user?.role === 'ADMIN';
    const [isFormattingModalOpen, setIsFormattingModalOpen] = useState(false);
    const [customRules, setCustomRules] = useState(() => {
        try {
            const saved = localStorage.getItem('mfr_audit_grid_custom_rules');
            return saved ? JSON.parse(saved) : [];
        } catch {
            return [];
        }
    });

    /**
     * 사용자 지정 그리드 조건부 서식 규칙을 상태와 `localStorage`에 저장합니다.
     * @param {Array<Object>} newRules - 저장할 조건부 서식 규칙 배열
     */
    const handleSaveCustomRules = (newRules) => {
        setCustomRules(newRules);
        localStorage.setItem('mfr_audit_grid_custom_rules', JSON.stringify(newRules));
    };

    /**
     * 특정 셀의 필드명과 값에 일치하는 조건부 서식 규칙을 찾아 스타일 객체를 반환합니다.
     * @param {string} field - AG-Grid 컬럼 필드명
     * @param {*} value - 셀 데이터 값
     * @param {Object|null} [fallbackStyle=null] - 일치 규칙이 없을 때 반환할 기본 스타일
     * @returns {Object|null} 적용할 셀 스타일 객체
     */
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
    // 그리드 참조 및 조회된 Audit 목록 데이터
    const gridRef = useRef(null);
    const [rowData, setRowData] = useState([]);
    // 초기 검색 기간 설정 (기본 1년: 오늘 - 1년 ~ 오늘)
    const getInitialSearchDates = () => getDefaultDateRangeYears(AUDIT_RANGE_YEARS);

    const initialDates = getInitialSearchDates();

    // 검색 필터 상태 (제조사명, 제조사코드, 점검기간, 등급)
    const [searchFields, setSearchFields] = useState({
        manufacturerName: '',
        manufacturerCode: '',
        startDate: initialDates.startDate,
        endDate: initialDates.endDate,
        grade: ''
    });

    // 상세/등록 모달, 전자결재 모달, 템플릿 및 이미지 미리보기 상태
    const [isModalOpen, setIsModalOpen] = useState(false);
    const [selectedAudit, setSelectedAudit] = useState(null);
    const [isApprovalModalOpen, setIsApprovalModalOpen] = useState(false);
    const [isMfgAuditDocTypeActive, setIsMfgAuditDocTypeActive] = useState(false);
    const [templates, setTemplates] = useState([]);
    const [fullTemplate, setFullTemplate] = useState(null);
    const [showSearchModal, setShowSearchModal] = useState(false);
    const [previewImage, setPreviewImage] = useState(null);
    const [activeTab, setActiveTab] = useState('form');
    const [auditHistory, setAuditHistory] = useState([]);

    /**
     * 전자결재 문서 유형(`MFR_AUDIT`) 활성화 여부를 조회하여 결재 상신 버튼 노출을 제어합니다.
     */
    useEffect(() => {
        fetchApprovalDocTypes(true)
            .then(res => {
                const list = res.data || [];
                setIsMfgAuditDocTypeActive(list.some(dt => dt.code === 'MFR_AUDIT'));
            })
            .catch(() => setIsMfgAuditDocTypeActive(false));
    }, []);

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
        'groupResults': '그룹 총평'
    };

    // Audit 등록/수정 모달 폼 데이터 상태
    const [formData, setFormData] = useState({
        auditDate: formatLocalDate(),
        manufacturer: null,
        template: null,
        auditType: '정기',
        positiveFeedback: '',
        negativeFeedback: '',
        positivePhotos: [],
        negativePhotos: [],
        results: [],
        groupResults: [],
        finalEvaluation: '',
        auditor: user?.name || ''
    });

    // 제조사 코드/명칭 보조 입력 상태
    const [manufacturerCode, setManufacturerCode] = useState('');
    const [manufacturerNameSearch, setManufacturerNameSearch] = useState('');

    /**
     * 초기 마운트 시 제조사 Audit 목록과 점검 템플릿 목록을 병렬로 로드합니다.
     */
    useEffect(() => {
        loadAudits();
        loadTemplates();
    }, []);

    /**
     * 검색 조건(`searchFields`)에 따라 제조사 Audit 목록을 조회하여 그리드 상태를 갱신합니다.
     * @returns {Promise<void>}
     */
    const loadAudits = async () => {
        try {
            const data = await searchManufacturerAudits(searchFields);
            setRowData(data || []);
        } catch (error) {
            toast.error('데이터를 불러오는데 실패했습니다.');
        }
    };

    /**
     * 등록된 제조사 Audit 점검 템플릿 목록을 조회합니다.
     * @returns {Promise<void>}
     */
    const loadTemplates = async () => {
        try {
            const data = await getAuditTemplates();
            setTemplates(data || []);
        } catch (error) {
            toast.error('템플릿 목록을 불러오는데 실패했습니다.');
        }
    };

    /**
     * 현재 검색 조건으로 제조사 Audit 목록 조회를 실행합니다.
     */
    const handleSearch = () => loadAudits();

    /**
     * 신규 Audit 등록 모달을 초기화하고 폼 상태로 엽니다.
     */
    const handleCreateNew = () => {
        // 1. 기존 선택 Audit 및 템플릿 구조 초기화
        setSelectedAudit(null);
        setFullTemplate(null);
        // 2. 기본 입력 폼 상태 재설정 및 'form' 탭으로 모달 오픈
        setFormData({
            manufacturer: null,
            auditDate: new Date().toISOString().split('T')[0],
            auditType: '정기',
            template: null,
            totalScore: 0,
            grade: '',
            finalEvaluation: '',
            positiveFeedback: '',
            negativeFeedback: '',
            positivePhotos: [],
            negativePhotos: [],
            results: [],
            groupResults: [],
            auditor: user?.name || ''
        });
        setActiveTab('form');
        setIsModalOpen(true);
    };

    /**
     * 선택한 Audit 건의 상세 정보, 템플릿 구조 및 변경 이력을 불러와 수정 모달을 엽니다.
     * @param {Object} audit - 수정할 Audit 행 데이터
     * @returns {Promise<void>}
     */
    const handleEditAudit = async (audit) => {
        // 1. 선택된 Audit 및 제조사 코드 설정
        setSelectedAudit(audit);
        const mCode = audit.manufacturer?.manufacturerCode || audit.manufacturer?.identificationCode || '';
        setManufacturerCode(mCode);

        // 2. 사진 경로 정규화 및 그룹 총평 내 점수 태그 제거 후 폼 상태 반영
        setFormData({
            ...audit,
            template: audit.template || null,
            positivePhotos: (audit.positivePhotos || []).map(u => u.startsWith('http') ? u : getBaseURL() + u),
            negativePhotos: (audit.negativePhotos || []).map(u => u.startsWith('http') ? u : getBaseURL() + u),
            groupResults: (audit.groupResults || []).map(gr => ({
                ...gr,
                feedback: (gr.feedback || '').replace(/\[그룹 점수: \d+ \/ \d+\]/g, '').trim()
            }))
        });

        // 3. 연결된 점검 템플릿 상세 구조 조회
        if (audit.template && audit.template.id) {
            try {
                const templateData = await getAuditTemplate(audit.template.id);
                setFullTemplate(templateData);
            } catch (e) {
                toast.error('템플릿 정보를 가져오지 못했습니다.');
            }
        }

        // 4. Audit 변경 이력 조회 후 모달 오픈
        try {
            const history = await getManufacturerAuditHistory(audit.id);
            setAuditHistory(history || []);
        } catch (e) {
            console.error('History load fail', e);
        }

        setActiveTab('form');
        setIsModalOpen(true);
    };

    /**
     * 제조사 검색 모달에서 선택된 제조사를 검색 필터 또는 등록/수정 폼에 반영하고, 분류에 맞는 템플릿을 자동 매핑합니다.
     * @param {Object} m - 선택된 제조사 객체
     */
    const handleSelectManufacturer = (m) => {
        const mCode = m.manufacturerCode || m.identificationCode || '';

        // 1. 모달이 열려 있으면 등록/수정 폼에 제조사 및 매칭 템플릿 반영
        if (selectedAudit || isModalOpen) {
            setManufacturerCode(mCode);
            let matchedTemplate = null;
            if (m.category) {
                const safeTemplates = templates || [];
                matchedTemplate = safeTemplates.find(t => t.targetCategory === m.category);
                if (!matchedTemplate) {
                    matchedTemplate = safeTemplates.find(t => t.classificationName === `${m.category} 제조사 Audit`) ||
                        safeTemplates.find(t => t.classificationName?.includes(m.category));
                }
            }

            setFormData(prev => ({
                ...prev,
                manufacturer: m,
                template: matchedTemplate || prev.template
            }));

            if (matchedTemplate) {
                handleTemplateChange(matchedTemplate.id);
            }
        } else {
            // 2. 목록 검색 필터 모드에서는 제조사명/코드 검색 조건에 반영
            setSearchFields(prev => ({
                ...prev,
                manufacturerName: m.name,
                manufacturerCode: mCode
            }));
        }
        setShowSearchModal(false);
    };

    /**
     * 점검 템플릿 변경 시 상세 점검항목/그룹 구조를 조회하여 기본 점수(5점) 및 비고 입력 구조를 초기화합니다.
     * @param {number|string} templateId - 선택한 점검 템플릿 ID
     * @returns {Promise<void>}
     */
    const handleTemplateChange = async (templateId) => {
        // 1. 빈 템플릿 선택 시 구조 초기화
        if (!templateId) {
            setFullTemplate(null);
            setFormData(prev => ({ ...prev, template: null, results: [] }));
            return;
        }

        try {
            // 2. 템플릿 상세 조회 및 세부항목별 기본 점수(5점) 배열 생성
            const templateData = await getAuditTemplate(templateId);
            setFullTemplate(templateData);
            const newResults = [];
            templateData.groups.forEach(group => {
                group.items.forEach(item => {
                    newResults.push({
                        item: { id: item.id, itemContent: item.itemContent },
                        score: 5,
                        remarks: ''
                    });
                });
            });

            // 3. 폼 상태에 선택 템플릿, 세부항목 결과, 그룹 총평 슬롯 반영
            setFormData(prev => ({
                ...prev,
                template: { id: templateId, classificationName: templateData.classificationName },
                results: newResults,
                groupResults: templateData.groups.map(g => ({ group: { id: g.id }, feedback: '' }))
            }));
        } catch (error) {
            toast.error('템플릿 상세 정보를 불러오지 못했습니다.');
        }
    };

    /**
     * 특정 세부 점검항목의 평가 점수를 갱신합니다.
     * @param {number|string} itemId - 세부 점검항목 ID
     * @param {number|string} score - 선택한 점수(1~5)
     */
    const handleScoreChange = (itemId, score) => {
        setFormData(prev => {
            const updatedResults = prev.results.map(r =>
                r.item.id === itemId ? { ...r, score: parseInt(score) } : r
            );
            return { ...prev, results: updatedResults };
        });
    };

    /**
     * 특정 세부 점검항목의 비고/소견 텍스트를 갱신합니다.
     * @param {number|string} itemId - 세부 점검항목 ID
     * @param {string} remarks - 입력된 비고 내용
     */
    const handleRemarksChange = (itemId, remarks) => {
        setFormData(prev => {
            const updatedResults = prev.results.map(r =>
                r.item.id === itemId ? { ...r, remarks } : r
            );
            return { ...prev, results: updatedResults };
        });
    };

    /**
     * 현장 점검 사진(긍정/부적합)을 이미지 최적화 후 동시성 제한을 적용해 서버에 업로드합니다.
     * @param {React.ChangeEvent<HTMLInputElement>} e - 파일 입력 변경 이벤트
     * @param {'positive'|'negative'} type - 사진 구분
     * @returns {Promise<void>}
     */
    const handleFileUpload = async (e, type) => {
        // 1. 선택 파일 확인 및 최대 업로드 수량(20장) 검증
        const files = Array.from(e.target.files);
        if (!files.length) return;

        const currentPhotos = type === 'positive' ? formData.positivePhotos : formData.negativePhotos;
        if (currentPhotos.length + files.length > 20) {
            toast.warning('최대 20장까지 업로드 가능합니다.');
            return;
        }

        try {
            // 2. 동시성 제한(`MAX_CONCURRENT_UPLOADS`) 하에 이미지 압축 최적화 및 순차 업로드 실행
            const results = await runWithConcurrency(
                files,
                async (file) => {
                    const optimized = await optimizeImage(file);
                    const res = await uploadAuditPhoto(optimized);
                    return res.data;
                },
                MAX_CONCURRENT_UPLOADS,
                (curr, tot) => {
                    if (tot > 1) toast.info(`사진 압축 및 업로드 중... (${curr}/${tot})`, { autoClose: 1000 });
                }
            );

            // 3. 업로드 성공 URL을 폼 사진 배열에 추가
            const newUrls = results.filter(r => r && !r.error);
            if (newUrls.length > 0) {
                setFormData(prev => ({
                    ...prev,
                    [type === 'positive' ? 'positivePhotos' : 'negativePhotos']: [
                        ...prev[type === 'positive' ? 'positivePhotos' : 'negativePhotos'],
                        ...newUrls
                    ]
                }));
                toast.success(`${newUrls.length}장의 사진이 최적화 업로드되었습니다.`);
            }
        } catch (error) {
            toast.error('사진 업로드 실패');
        } finally {
            e.target.value = null;
        }
    };

    /**
     * 첨부된 현장 점검 사진 목록에서 특정 인덱스의 이미지를 제거합니다.
     * @param {number} index - 삭제할 사진 인덱스
     * @param {'positive'|'negative'} type - 사진 구분
     */
    const removePhoto = (index, type) => {
        setFormData(prev => {
            const key = type === 'positive' ? 'positivePhotos' : 'negativePhotos';
            const updated = [...prev[key]];
            updated.splice(index, 1);
            return { ...prev, [key]: updated };
        });
    };

    /**
     * 작성 또는 수정한 제조사 Audit 폼 데이터를 검증 후 저장하고 목록을 새로고침합니다.
     * @returns {Promise<void>}
     */
    const handleSave = async () => {
        // 1. 필수 선택 항목(제조사, 점검 템플릿) 검증
        if (!formData.manufacturer) return toast.warning('제조사를 선택해주세요.');
        if (!formData.template) return toast.warning('분류(템플릿)를 선택해주세요.');

        try {
            // 2. Audit 저장 API 호출 후 모달 닫기 및 목록 재조회
            await saveManufacturerAudit(formData);
            toast.success('저장되었습니다.');
            setIsModalOpen(false);
            loadAudits();
        } catch (error) {
            toast.error('저장에 실패했습니다.');
        }
    };

    /**
     * 선택한 제조사 Audit 내역을 사용자 확인 후 삭제(휴지통 이동) 처리합니다.
     * @param {number|string} id - 삭제할 Audit ID
     * @returns {Promise<void>}
     */
    const handleDelete = async (id) => {
        // 1. 삭제 확인 대화상자 승인 시 삭제 API 호출
        if (window.confirm('정말 이 Audit 내역을 삭제하시겠습니까? 삭제된 데이터는 휴지통에서 확인 가능합니다.')) {
            try {
                // 2. 삭제 후 모달 닫기 및 목록 새로고침
                await deleteManufacturerAudit(id);
                toast.success('삭제되었습니다.');
                setIsModalOpen(false);
                loadAudits();
            } catch (error) {
                toast.error('삭제에 실패했습니다.');
            }
        }
    };

    /**
     * 특정 제조사 Audit 건의 상세 평가 결과를 Excel 파일(`.xlsx`)로 다운로드합니다.
     * @param {number|string} id - 내보낼 Audit ID
     * @returns {Promise<void>}
     */
    const handleExportExcel = async (id) => {
        try {
            // 1. 엑셀 바이너리 응답 조회 및 Blob URL 생성
            const res = await exportAuditToExcel(id);
            const url = window.URL.createObjectURL(new Blob([res]));
            // 2. 임시 다운로드 링크 생성·클릭으로 파일 저장 트리거
            const link = document.createElement('a');
            link.href = url;
            link.setAttribute('download', `Audit_Report_${id}.xlsx`);
            document.body.appendChild(link);
            link.click();
            link.parentNode.removeChild(link);
        } catch (error) {
            toast.error('Excel 다운로드 실패');
        }
    };

    const colDefs = useMemo(() => [
        { field: 'id', headerName: 'ID', width: 70 },
        {
            headerName: '제조사 코드',
            width: 130,
            valueGetter: params => params.data.manufacturer?.manufacturerCode || params.data.manufacturer?.identificationCode || '-',
            cellStyle: params => getCellStyle('manufacturerCode', params.value)
        },
        {
            headerName: '제조사명',
            field: 'manufacturer.name',
            filter: true,
            width: 180,
            sortable: true,
            cellStyle: params => getCellStyle('manufacturerName', params.value)
        },
        {
            field: 'template.classificationName',
            headerName: '분류',
            width: 150,
            cellStyle: params => getCellStyle('classificationName', params.value)
        },
        {
            field: 'auditDate',
            headerName: '점검일자',
            width: 110,
            cellStyle: params => getCellStyle('auditDate', params.value)
        },
        {
            field: 'modifierInfo',
            headerName: '작성자',
            width: 100,
            cellStyle: params => getCellStyle('modifierInfo', params.value)
        },
        {
            field: 'totalScore',
            headerName: '총점(%)',
            width: 90,
            cellStyle: params => getCellStyle('totalScore', params.value)
        },
        {
            field: 'grade',
            headerName: '등급',
            width: 80,
            cellStyle: params => getCellStyle('grade', params.value),
            cellRenderer: (p) => <b style={{ color: p.value === 'A' ? '#389e0d' : p.value === 'B' ? '#096dd9' : '#cf1322' }}>{p.value}</b>
        },
        { field: 'updatedAt', headerName: '최종 수정일자', width: 160, valueFormatter: p => p.value ? p.value.replace('T', ' ').substring(0, 19) : '' },
        {
            headerName: '관리',
            width: 140,
            sortable: false,
            filter: false,
            cellRenderer: (p) => (
                <div style={{ display: 'flex', gap: '5px', alignItems: 'center', height: '100%' }}>
                    <button onClick={() => handleEditAudit(p.data)} className="secondary" style={{ padding: '2px 8px', fontSize: '11px' }}>수정</button>
                    <button onClick={() => handleExportExcel(p.data.id)} className="outline" style={{ padding: '2px 8px', fontSize: '11px' }}>Excel</button>
                    {canDelete('manufacturerAudits') && (
                        <button onClick={() => handleDelete(p.data.id)} className="danger" style={{ padding: '2px 8px', fontSize: '11px', backgroundColor: '#fff5f5', color: '#c53030', border: '1px solid #feb2b2' }}>삭제</button>
                    )}
                </div>
            )
        }
    ], [canDelete, customRules]);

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
                            📋 제조사 Audit 관리
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px' }}>
                        <button
                            className="primary"
                            onClick={handleCreateNew}
                            style={{ padding: '10px 24px', fontWeight: 'bold', backgroundColor: '#4f46e5' }}
                        >
                            + 신규 Audit 등록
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
                        제조사별 현장 점검 결과 및 등급을 관리합니다.
                    </div>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        {/* 🎨 색상 범례 팝오버 */}
                        <GridColorLegendPopover
                            legends={MFR_AUDIT_LEGENDS}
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
                            onClick={() => toast.info('검색 결과 엑셀 다운로드 기능 준비 중입니다.')}
                            style={{ fontSize: '14px', padding: '10px 20px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                        <button
                            className="primary"
                            onClick={handleSearch}
                            style={{ backgroundColor: '#2563eb', padding: '10px 24px', fontWeight: 'bold', fontSize: '14px' }}
                        >
                            🔍 조회
                        </button>
                        <button
                            className="outline"
                            onClick={() => setSearchFields({ ...getInitialSearchDates(), manufacturerName: '', manufacturerCode: '', grade: '' })}
                            style={{ padding: '10px 16px', fontSize: '14px' }}
                        >
                            ♻️ 초기화
                        </button>
                    </div>
                </div>
            </div>

            {/* 필터 그리드 - 날짜 우선 순위 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>

                    {/* 1. 날짜 (시작일/종료일) - 넓게 배치하여 겹침 방지 */}
                    <div style={{ gridColumn: 'span 2', minWidth: '400px' }}>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'flex', alignItems: 'center', gap: '4px', marginBottom: '6px' }}>🗓️ 점검 기간</label>
                        <div style={{ display: 'flex', gap: '5px', alignItems: 'center' }}>
                            <input type="date" value={searchFields.startDate} onChange={e => setSearchFields({ ...searchFields, startDate: e.target.value })} style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} />
                            <span style={{ color: '#94a3b8' }}>~</span>
                            <input type="date" value={searchFields.endDate} onChange={e => setSearchFields({ ...searchFields, endDate: e.target.value })} style={{ flex: 1, padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }} />
                        </div>
                    </div>

                    {/* 2. 제조사 정보 */}
                    <div style={{ gridColumn: 'span 2' }}>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'flex', alignItems: 'center', gap: '4px', marginBottom: '6px' }}>🏭 제조사 정보</label>
                        <div style={{ display: 'flex', gap: '5px', alignItems: 'center' }}>
                            <input
                                type="text"
                                readOnly
                                placeholder="코드"
                                value={searchFields.manufacturerCode}
                                style={{ width: '100px', padding: '8px', background: '#f8fafc', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                            <div
                                onClick={() => {
                                    setSelectedAudit(null);
                                    setShowSearchModal(true);
                                }}
                                style={{ cursor: 'pointer', fontSize: '18px', padding: '0 5px', backgroundColor: '#f1f5f9', borderRadius: '4px', border: '1px solid #cbd5e1' }}
                                title="제조사 검색"
                            >
                                🔍
                            </div>
                            <input
                                type="text"
                                readOnly
                                placeholder="제조사명 (검색 버튼 이용)"
                                value={searchFields.manufacturerName}
                                style={{ flex: 1, padding: '8px', background: '#f8fafc', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                            />
                        </div>
                    </div>
                    {/* 3. 등급 */}
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏆 등급</label>
                        <select
                            value={searchFields.grade}
                            onChange={e => setSearchFields({ ...searchFields, grade: e.target.value })}
                            style={{ width: '100%', padding: '10px', border: '1px solid #d1d5db', borderRadius: '8px', fontSize: '14px', height: '42px' }}
                        >
                            <option value="">전체</option>
                            <option value="A">A</option>
                            <option value="B">B</option>
                            <option value="C">C</option>
                            <option value="D">D</option>
                        </select>
                    </div>
                </div>
            </div>

            <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', background: 'white', borderRadius: '8px', overflow: 'hidden', boxShadow: '0 1px 3px rgba(0,0,0,0.1)' }}>
                <AgGridReact
                    theme="legacy"
                    ref={gridRef}
                    rowData={rowData}
                    columnDefs={colDefs}
                    pagination={true}
                    paginationPageSize={20}
                    onRowDoubleClicked={(p) => handleEditAudit(p.data)}
                />
            </div>

            {isModalOpen && (
                <div className="drawer-overlay" style={{ zIndex: 10000 }} onClick={(e) => e.target === e.currentTarget && setIsModalOpen(false)}>
                    <div className="drawer" onClick={(e) => e.stopPropagation()}>
                        {/* 1. Modal Top Bar (ui-ux-guide.md 표준 헤더) */}
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '14px 24px', borderBottom: '1px solid #e2e8f0', background: '#fff' }}>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                <span style={{ fontSize: '20px' }}>🏭</span>
                                <h3 style={{ margin: 0, fontSize: '18px', fontWeight: 'bold', color: '#0f172a' }}>
                                    {selectedAudit ? '제조사 현장 Audit 점검 상세 / 수정' : '신규 제조사 현장 Audit 점검 등록'}
                                </h3>
                            </div>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                                {formData.manufacturer?.name && (
                                    <span style={{ fontSize: '13px', background: '#eff6ff', color: '#1e40af', padding: '4px 10px', borderRadius: '6px', fontWeight: 'bold' }}>
                                        {formData.manufacturer?.name} | {formData.auditDate}
                                    </span>
                                )}
                                {selectedAudit && canApproveMfgAudit && isMfgAuditDocTypeActive && (
                                    <button
                                        type="button"
                                        className="outline"
                                        onClick={() => setIsApprovalModalOpen(true)}
                                        style={{ padding: '6px 14px', borderColor: '#6366f1', color: '#4f46e5', fontWeight: 'bold', display: 'inline-flex', alignItems: 'center', gap: '6px', borderRadius: '6px', fontSize: '13px' }}
                                        title="이 제조사 Audit 건을 전자결재로 상신합니다."
                                    >
                                        📝 전자결재 상신
                                    </button>
                                )}
                                <button onClick={() => setIsModalOpen(false)} style={{ fontSize: '22px', background: 'none', border: 'none', cursor: 'pointer', color: '#64748b', lineHeight: 1 }} title="닫기">&times;</button>
                            </div>
                        </div>

                        {/* 2. Modal Sub Tab Bar */}
                        <div style={{ padding: '0 24px', borderBottom: '1px solid #e2e8f0', display: 'flex', justifyContent: 'space-between', alignItems: 'center', background: '#f8fafc' }}>
                            <div style={{ display: 'flex', gap: '4px', alignItems: 'flex-end', height: '48px' }}>
                                <button onClick={() => setActiveTab('form')} style={{ padding: '0 24px', height: '48px', fontSize: '14px', fontWeight: 'bold', border: 'none', background: 'transparent', borderBottom: activeTab === 'form' ? '3px solid #2563eb' : 'none', color: activeTab === 'form' ? '#2563eb' : '#64748b', cursor: 'pointer', transition: 'all 0.2s ease', outline: 'none' }}>점검 내용</button>
                                {selectedAudit && <button onClick={() => setActiveTab('history')} style={{ padding: '0 24px', height: '48px', fontSize: '14px', fontWeight: 'bold', border: 'none', background: 'transparent', borderBottom: activeTab === 'history' ? '3px solid #2563eb' : 'none', color: activeTab === 'history' ? '#2563eb' : '#64748b', cursor: 'pointer', transition: 'all 0.2s ease', outline: 'none' }}>변경 이력</button>}
                            </div>
                        </div>

                        {activeTab === 'form' ? (
                            <>
                                <div style={{ flex: 1, overflowY: 'auto', padding: '24px' }}>
                                    {/* 상단 4대 메타 필드 (필수 라벨 * 및 ui-ux-guide.md 표준 폼 스타일) */}
                                    <div style={{ display: 'grid', gridTemplateColumns: '1.4fr 1fr 1fr 0.8fr', gap: '16px', marginBottom: '24px', padding: '16px', background: '#f8fafc', borderRadius: '10px', border: '1px solid #e2e8f0' }}>
                                        <div>
                                            <label style={{ fontSize: '12px', color: '#334155', fontWeight: 'bold', display: 'block', marginBottom: '4px' }}>
                                                제조사 정보 <span style={{ color: '#ef4444' }}>*</span>
                                            </label>
                                            <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
                                                <input type="text" readOnly placeholder="코드" value={manufacturerCode} style={{ width: '90px', padding: '8px', background: '#fff', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', fontFamily: 'monospace' }} />
                                                <button
                                                    type="button"
                                                    onClick={() => setShowSearchModal(true)}
                                                    style={{
                                                        padding: '8px 12px',
                                                        background: '#2563eb',
                                                        color: '#fff',
                                                        border: 'none',
                                                        borderRadius: '6px',
                                                        cursor: 'pointer',
                                                        fontSize: '12px',
                                                        fontWeight: 'bold',
                                                        display: 'flex',
                                                        alignItems: 'center',
                                                        gap: '4px',
                                                        whiteSpace: 'nowrap'
                                                    }}
                                                    title="제조사 검색 모달 열기"
                                                >
                                                    🔍 검색
                                                </button>
                                                <input type="text" readOnly placeholder="제조사명 (검색 버튼 클릭)" value={formData.manufacturer?.name || ''} style={{ flex: 1, padding: '8px', background: '#fff', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', fontWeight: 'bold', color: '#0f172a' }} />
                                            </div>
                                        </div>
                                        <div>
                                            <label style={{ fontSize: '12px', color: '#334155', fontWeight: 'bold', display: 'block', marginBottom: '4px' }}>
                                                점검 분류 (템플릿) <span style={{ color: '#ef4444' }}>*</span>
                                            </label>
                                            <select value={formData.template?.id || ''} onChange={e => handleTemplateChange(e.target.value)} style={{ width: '100%', padding: '8px', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', height: '37px', backgroundColor: '#fff' }}>
                                                <option value="">분류 선택</option>
                                                {templates.map(t => <option key={t.id} value={t.id}>{t.classificationName}</option>)}
                                            </select>
                                        </div>
                                        <div>
                                            <label style={{ fontSize: '12px', color: '#334155', fontWeight: 'bold', display: 'block', marginBottom: '4px' }}>
                                                점검일자 / 유형 <span style={{ color: '#ef4444' }}>*</span>
                                            </label>
                                            <div style={{ display: 'flex', gap: '6px' }}>
                                                <input type="date" value={formData.auditDate} onChange={e => setFormData({ ...formData, auditDate: e.target.value })} style={{ flex: 2, padding: '7px 8px', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff' }} />
                                                <select value={formData.auditType} onChange={e => setFormData({ ...formData, auditType: e.target.value })} style={{ flex: 1, padding: '7px 8px', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff' }}>
                                                    <option value="정기">정기</option>
                                                    <option value="신규">신규</option>
                                                    <option value="비정기">비정기</option>
                                                </select>
                                            </div>
                                        </div>
                                        <div>
                                            <label style={{ fontSize: '12px', color: '#334155', fontWeight: 'bold', display: 'block', marginBottom: '4px' }}>
                                                점검 담당자 <span style={{ color: '#ef4444' }}>*</span>
                                            </label>
                                            <input type="text" value={formData.auditor || ''} onChange={e => setFormData({ ...formData, auditor: e.target.value })} placeholder="담당자 이름" style={{ width: '100%', padding: '8px', border: '1px solid #cbd5e1', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff' }} />
                                        </div>
                                    </div>
                                    {fullTemplate ? (
                                        <div style={{ border: '1px solid #e2e8f0', borderRadius: '8px', overflow: 'hidden' }}>
                                            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '13px' }}>
                                                <thead style={{ background: '#f8fafc', borderBottom: '2px solid #e2e8f0' }}>
                                                    <tr>
                                                        <th style={{ padding: '12px', textAlign: 'left', width: '180px' }}>그룹</th>
                                                        <th style={{ padding: '12px', textAlign: 'left' }}>점검 항목</th>
                                                        <th style={{ padding: '12px', textAlign: 'center', width: '280px' }}>평가 점수 (1~5)</th>
                                                        <th style={{ padding: '12px', textAlign: 'left', width: '250px' }}>비고</th>
                                                    </tr>
                                                </thead>
                                                <tbody>
                                                    {fullTemplate.groups.map(group => (
                                                        <React.Fragment key={group.id}>
                                                            {group.items.map((item, idx) => (
                                                                <tr key={item.id} style={{ borderBottom: '1px solid #f1f5f9' }}>
                                                                    {idx === 0 && (
                                                                        <td rowSpan={group.items.length} style={{ padding: '12px', background: '#f8fafc', fontWeight: 'bold', verticalAlign: 'top', borderRight: '1px solid #f1f5f9' }}>{group.groupName}</td>
                                                                    )}
                                                                    <td style={{ padding: '12px' }}>{item.itemContent}</td>
                                                                    <td style={{ padding: '12px', textAlign: 'center' }}>
                                                                        <div style={{ display: 'flex', justifyContent: 'center', gap: '8px' }}>
                                                                            {[1, 2, 3, 4, 5].map(s => {
                                                                                const isSelected = formData.results.find(r => r.item.id === item.id)?.score === s;
                                                                                return (
                                                                                    <button key={s} type="button" onClick={() => handleScoreChange(item.id, s)} style={{ width: '36px', height: '36px', borderRadius: '6px', border: isSelected ? '2px solid #3b82f6' : '1px solid #ddd', cursor: 'pointer', backgroundColor: isSelected ? '#3b82f6' : 'white', color: isSelected ? 'white' : '#475569', fontWeight: isSelected ? 'bold' : '500', fontSize: '14px' }}>{s}</button>
                                                                                );
                                                                            })}
                                                                        </div>
                                                                    </td>
                                                                    <td style={{ padding: '8px' }}>
                                                                        <input type="text" value={formData.results.find(r => r.item.id === item.id)?.remarks || ''} onChange={(e) => handleRemarksChange(item.id, e.target.value)} style={{ width: '100%', padding: '6px', border: '1px solid #e2e8f0', borderRadius: '4px', fontSize: '12px' }} />
                                                                    </td>
                                                                </tr>
                                                            ))}
                                                            <tr style={{ background: '#f8fafc', borderBottom: '2px solid #e2e8f0' }}>
                                                                <td colSpan={2} style={{ padding: '12px', fontWeight: 'bold', color: '#1e40af', textAlign: 'right' }}>
                                                                    {group.groupName} 그룹 총평
                                                                    {(() => {
                                                                        const groupItems = (formData.results || []).filter(r => {
                                                                            const rid = r.item?.id || r.itemId;
                                                                            return group.items.some(gi => gi.id === rid);
                                                                        });
                                                                        const score = groupItems.reduce((acc, curr) => acc + (curr.score || 0), 0);
                                                                        const max = (group.items || []).length * 5;
                                                                        const percent = max > 0 ? Math.round(score / max * 100) : 0;
                                                                        return (
                                                                            <div style={{ display: 'flex', gap: '10px', justifyContent: 'flex-end', marginTop: '4px' }}>
                                                                                <span style={{ color: '#1e40af', fontWeight: 'bold' }}>그룹 점수: {score} / {max}</span>
                                                                                <span style={{ color: percent >= 80 ? '#059669' : percent >= 60 ? '#d97706' : '#dc2626' }}>({percent}%)</span>
                                                                            </div>
                                                                        );
                                                                    })()}
                                                                </td>
                                                                <td colSpan={2} style={{ padding: '8px' }}>
                                                                    <textarea value={formData.groupResults.find(gr => gr.group.id === group.id)?.feedback || ''} onChange={(e) => { const val = e.target.value; setFormData(prev => { const existing = prev.groupResults.find(gr => gr.group.id === group.id); let newGroupResults; if (existing) { newGroupResults = prev.groupResults.map(gr => gr.group.id === group.id ? { ...gr, feedback: val } : gr); } else { newGroupResults = [...prev.groupResults, { group: { id: group.id }, feedback: val }]; } return { ...prev, groupResults: newGroupResults }; }); }} placeholder={`${group.groupName} 점검 결과에 대한 전반적인 의견을 입력하세요.`} style={{ width: '100%', padding: '8px', border: '1px solid #bfdbfe', borderRadius: '4px', fontSize: '12px', minHeight: '50px' }} />
                                                                </td>
                                                            </tr>
                                                        </React.Fragment>
                                                    ))}
                                                </tbody>
                                            </table>
                                        </div>
                                    ) : (
                                        <div style={{ textAlign: 'center', padding: '50px', color: '#94a3b8', border: '2px dashed #e2e8f0', borderRadius: '12px' }}>점검 분류를 먼저 선택하시면 해당 항목이 나타납니다.</div>
                                    )}
                                    <div style={{ marginTop: '25px', display: 'flex', flexDirection: 'column', gap: '20px' }}>
                                        <div style={{ background: '#f0fdf4', padding: '15px', borderRadius: '8px', border: '1px solid #bbf7d0' }}>
                                            <label style={{ fontSize: '14px', fontWeight: 'bold', display: 'block', marginBottom: '8px', color: '#166534' }}>👍 긍정적인 부분</label>
                                            <textarea value={formData.positiveFeedback || ''} onChange={e => setFormData({ ...formData, positiveFeedback: e.target.value })} rows={3} style={{ width: '100%', padding: '10px', border: '1px solid #86efac', borderRadius: '6px', fontSize: '13px', marginBottom: '10px' }} placeholder="현장 점검 시 확인된 우수한 점을 기록하세요." />
                                            <div>
                                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '5px' }}>
                                                    <span style={{ fontSize: '12px', color: '#666' }}>사진 첨부 ({formData.positivePhotos.length}/20)</span>
                                                    <label className="secondary" style={{ padding: '4px 10px', fontSize: '11px', cursor: 'pointer', backgroundColor: '#fff', border: '1px solid #ddd', borderRadius: '4px' }}>파일 선택<input type="file" multiple accept="image/*" onChange={e => handleFileUpload(e, 'positive')} style={{ display: 'none' }} /></label>
                                                </div>
                                                <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                                                    {formData.positivePhotos.map((url, idx) => (
                                                        <div key={idx} style={{ position: 'relative', width: '120px', height: '120px' }}>
                                                            <img
                                                                src={getFileUrl(url)}
                                                                alt="pos"
                                                                onClick={() => setPreviewImage(getFileUrl(url))}
                                                                style={{ width: '100%', height: '100%', objectFit: 'cover', borderRadius: '4px', border: '1px solid #eee', cursor: 'pointer' }}
                                                                onError={(e) => {
                                                                    e.target.onerror = null;
                                                                    e.target.src = 'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100" viewBox="0 0 24 24" fill="none" stroke="%2394a3b8" stroke-width="1.5"><rect x="3" y="3" width="18" height="18" rx="2" ry="2"/><line x1="2" y1="2" x2="22" y2="22" stroke="%23ef4444" stroke-width="2"/></svg>';
                                                                }}
                                                            />
                                                            <button onClick={() => removePhoto(idx, 'positive')} style={{ position: 'absolute', top: '0', right: '0', background: 'rgba(255,0,0,0.8)', color: 'white', border: 'none', width: '20px', height: '20px', fontSize: '14px', cursor: 'pointer', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>&times;</button>
                                                        </div>
                                                    ))}
                                                </div>
                                            </div>
                                        </div>
                                        <div style={{ background: '#fef2f2', padding: '15px', borderRadius: '8px', border: '1px solid #fecaca' }}>
                                            <label style={{ fontSize: '14px', fontWeight: 'bold', display: 'block', marginBottom: '8px', color: '#991b1b' }}>⚠️ 부적합 항목</label>
                                            <textarea value={formData.negativeFeedback || ''} onChange={e => setFormData({ ...formData, negativeFeedback: e.target.value })} rows={3} style={{ width: '100%', padding: '10px', border: '1px solid #fca5a5', borderRadius: '6px', fontSize: '13px', marginBottom: '10px' }} placeholder="현장 점검 시 확인된 부적합 및 개선이 필요한 항목을 기록하세요." />
                                            <div>
                                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '5px' }}>
                                                    <span style={{ fontSize: '12px', color: '#666' }}>사진 첨부 ({formData.negativePhotos.length}/20)</span>
                                                    <label className="secondary" style={{ padding: '4px 10px', fontSize: '11px', cursor: 'pointer', backgroundColor: '#fff', border: '1px solid #ddd', borderRadius: '4px' }}>파일 선택<input type="file" multiple accept="image/*" onChange={e => handleFileUpload(e, 'negative')} style={{ display: 'none' }} /></label>
                                                </div>
                                                <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                                                    {formData.negativePhotos.map((url, idx) => (
                                                        <div key={idx} style={{ position: 'relative', width: '120px', height: '120px' }}>
                                                            <img
                                                                src={getFileUrl(url)}
                                                                alt="neg"
                                                                onClick={() => setPreviewImage(getFileUrl(url))}
                                                                style={{ width: '100%', height: '100%', objectFit: 'cover', borderRadius: '4px', border: '1px solid #eee', cursor: 'pointer' }}
                                                                onError={(e) => {
                                                                    e.target.onerror = null;
                                                                    e.target.src = 'data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100" viewBox="0 0 24 24" fill="none" stroke="%2394a3b8" stroke-width="1.5"><rect x="3" y="3" width="18" height="18" rx="2" ry="2"/><line x1="2" y1="2" x2="22" y2="22" stroke="%23ef4444" stroke-width="2"/></svg>';
                                                                }}
                                                            />
                                                            <button onClick={() => removePhoto(idx, 'negative')} style={{ position: 'absolute', top: '0', right: '0', background: 'rgba(255,0,0,0.8)', color: 'white', border: 'none', width: '20px', height: '20px', fontSize: '14px', cursor: 'pointer', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>&times;</button>
                                                        </div>
                                                    ))}
                                                </div>
                                            </div>
                                        </div>
                                    </div>
                                    <div style={{ marginTop: '25px' }}>
                                        <label style={{ fontSize: '14px', fontWeight: 'bold', display: 'block', marginBottom: '8px' }}>최종 평가 및 개선 요청사항</label>
                                        <textarea value={formData.finalEvaluation || ''} onChange={e => setFormData({ ...formData, finalEvaluation: e.target.value })} rows={4} style={{ width: '100%', padding: '12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px' }} placeholder="전반적인 총평과 부적합 항목에 대한 조치 필요사항을 입력하세요." />
                                    </div>
                                </div>
                                <div className="modal-footer" style={{ padding: '16px 25px', borderTop: '1px solid #e5e7eb', background: '#f8fafc' }}>
                                    <div className="footer-left">
                                        {selectedAudit && <span>📅 점검일: <strong>{formData.auditDate || '-'}</strong></span>}
                                    </div>
                                    <div className="footer-actions" style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                                        {selectedAudit && canDelete('manufacturerAudits') && (
                                            <button
                                                className="outline"
                                                onClick={() => handleDelete(selectedAudit.id)}
                                                style={{ padding: '8px 16px', color: '#dc2626', borderColor: '#fca5a5', marginRight: 'auto', borderRadius: '6px', fontWeight: 'bold' }}
                                            >
                                                🗑️ 삭제
                                            </button>
                                        )}
                                        <button className="secondary" onClick={() => setIsModalOpen(false)} style={{ minWidth: '80px', padding: '9px 18px', borderRadius: '6px', fontWeight: 'bold' }}>
                                            취소
                                        </button>
                                        <button className="primary" onClick={handleSave} style={{ minWidth: '150px', background: '#2563eb', color: '#fff', border: 'none', borderRadius: '6px', fontWeight: 'bold', padding: '9px 22px' }}>
                                            💾 데이터 저장 및 분석
                                        </button>
                                    </div>
                                </div>
                            </>
                        ) : (
                            <>
                                <div style={{ flex: 1, overflowY: 'auto', padding: '25px' }}>
                                    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
                                        {(() => {
                                            const groups = [];
                                            auditHistory.forEach(rec => {
                                                const time = rec.modifiedAt?.substring(0, 19);
                                                const modifier = rec.modifier;
                                                let g = groups.find(x => x.time === time && x.modifier === modifier);
                                                if (!g) {
                                                    g = { time, modifier, records: [] };
                                                    groups.push(g);
                                                }
                                                g.records.push(rec);
                                            });
                                            if (groups.length === 0) return <div style={{ textAlign: 'center', padding: '100px 0', color: '#94a3b8' }}>변경 이력이 없습니다.</div>;
                                            return groups.map((g, idx) => (
                                                <div key={idx} className="card" style={{ padding: '20px', background: '#fff', borderRadius: '12px', border: '1px solid #e2e8f0', boxShadow: '0 2px 4px rgba(0,0,0,0.02)' }}>
                                                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '15px', borderBottom: '1px solid #f1f5f9', paddingBottom: '10px' }}>
                                                        <span style={{ fontSize: '16px' }}>🕒</span>
                                                        <span style={{ fontWeight: 'bold', color: '#1e293b', fontSize: '14px' }}>{g.modifier}</span>
                                                        <span style={{ color: '#94a3b8', fontSize: '13px' }}>| {g.time?.replace('T', ' ')}</span>
                                                    </div>
                                                    <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                                                        {g.records.map(rec => {
                                                            const formatVal = (v, field) => { if (!v) return '없음'; if (field.startsWith('GroupFeedback')) return v.replace(/\[그룹 점수: \d+ \/ \d+\]/g, '').trim() || '점수만 입력됨'; return v; };
                                                            const fieldName = rec.fieldName.startsWith('GroupFeedback:') ? `[그룹총평] ${rec.fieldName.split(':')[1]}` : (fieldTranslations[rec.fieldName] || rec.fieldName);
                                                            return (
                                                                <div key={rec.id} style={{ display: 'grid', gridTemplateColumns: '150px 1fr', gap: '20px', alignItems: 'start', fontSize: '13px' }}>
                                                                    <div style={{ color: '#64748b', fontWeight: '500' }}>{fieldName}</div>
                                                                    <div style={{ display: 'flex', alignItems: 'center', gap: '15px' }}>
                                                                        <span style={{ color: '#94a3b8', textDecoration: 'line-through', maxWidth: '300px', overflow: 'hidden', textOverflow: 'ellipsis' }}>{formatVal(rec.oldValue, rec.fieldName)}</span>
                                                                        <span style={{ color: '#3b82f6' }}>→</span>
                                                                        <span style={{ color: '#1e293b', fontWeight: '600', maxWidth: '400px' }}>{formatVal(rec.newValue, rec.fieldName)}</span>
                                                                    </div>
                                                                </div>
                                                            );
                                                        })}
                                                    </div>
                                                </div>
                                            ));
                                        })()}
                                    </div>
                                </div>
                                <div className="modal-footer" style={{ padding: '16px 25px', borderTop: '1px solid #e5e7eb', background: '#f8fafc' }}>
                                    <div className="footer-left">
                                        <span>총 <strong>{auditHistory.length}</strong>건의 변경 이력</span>
                                    </div>
                                    <div className="footer-actions">
                                        <button className="secondary" onClick={() => setIsModalOpen(false)} style={{ minWidth: '80px' }}>닫기</button>
                                    </div>
                                </div>
                            </>
                        )}
                    </div>
                </div>
            )}

            {showSearchModal && <ManufacturerSearchModal onClose={() => setShowSearchModal(false)} onSelect={handleSelectManufacturer} />}
            <CommonFilePreviewModal
                isOpen={Boolean(previewImage)}
                file={{ url: previewImage, title: '제조사 심사 사진 미리보기', type: 'IMAGE' }}
                onClose={() => setPreviewImage(null)}
            />

            {/* 조건부 서식 설정 모달 (관리자 전용) */}
            <GridConditionalFormattingModal
                isOpen={isFormattingModalOpen}
                onClose={() => setIsFormattingModalOpen(false)}
                columns={MFR_AUDIT_FORMATTABLE_COLUMNS}
                rules={customRules}
                legends={MFR_AUDIT_LEGENDS}
                gridId="manufacturer_audit"
                user={user}
                onSave={handleSaveCustomRules}
            />

            {/* Electronic Approval Submit Modal */}
            {isApprovalModalOpen && (
                <ApprovalSubmitModal
                    isOpen={isApprovalModalOpen}
                    onClose={() => setIsApprovalModalOpen(false)}
                    initialDocTypeCode="MFR_AUDIT"
                    initialSourceRecordId={selectedAudit?.id}
                    initialTitle={`[제조사Audit] ${formData.manufacturer?.name || ''} ${formData.auditDate || ''} 점검 품의`}
                    initialContent={[
                        '■ 1. 제조사 Audit 점검 개요',
                        '--------------------------------------------------------------------------------',
                        `• 제 조 사 : ${formData.manufacturer?.name || '-'}`,
                        `• 점 검 일 : ${formData.auditDate || '-'} | 점검자: ${formData.auditor || user?.name || '-'}`,
                        `• 점검분류 : ${formData.auditType || '정기'} 점검 (${formData.template?.name || '표준 Audit 체크리스트'})`,
                        '',
                        '■ 2. 종합 평가 및 판정 결과',
                        '--------------------------------------------------------------------------------',
                        `• 종합점수 : ${formData.totalScore != null ? formData.totalScore + '점' : '-'} | 평가등급: ${formData.grade ? formData.grade + '등급' : '-'}`,
                        `• 점검항목수 : 총 ${formData.results?.length || 0}개 세부 점검 항목`,
                        '',
                        '■ 3. 우수 사례 (Best Practices)',
                        '--------------------------------------------------------------------------------',
                        formData.positiveFeedback || '특이 우수 사항 없음.',
                        '',
                        '■ 4. 부적합 및 개선 필요 항목 (Negative Findings)',
                        '--------------------------------------------------------------------------------',
                        formData.negativeFeedback || '특이 부적합 및 개선 지적사항 없음.',
                        '',
                        '■ 5. 최종 종합 평가 및 개선 요청사항',
                        '--------------------------------------------------------------------------------',
                        formData.finalEvaluation || '제조사 품질 시스템 현장 감사 결과에 따라 위와 같이 품의를 상신합니다.'
                    ].join('\n')}
                    currentUser={user}
                    onSubmitted={() => {
                        setIsApprovalModalOpen(false);
                        toast.success("제조사 Audit 전자결재 상신이 완료되었습니다.");
                        if (window.confirm("제조사 Audit 전자결재가 정상 상신되었습니다.\n기안 문서함으로 이동하여 진행 상태를 확인하시겠습니까?")) {
                            window.__QMS_NAVIGATE__?.('approvalSubmitted');
                        }
                    }}
                />
            )}
        </div>
    );
};

export default ManufacturerAuditPage;
