import { useState, useEffect, useRef } from 'react';
import { toast } from 'react-toastify';
import { usePermissions } from '../usePermissions';
import { splitSearchTokens, matchesAllTokens } from '../utils/searchUtils';
import { finishLoadingAfterPaint } from './useDataLoading';
import api, {
    getInboundData,
    updateInboundData,
    batchUpdateInboundData,
    getInboundHistory,
    uploadCoaFile,
    triggerWmsFetch,
    getManufacturers,
    importInboundExcel,
    downloadInboundTemplate,
    requestCoaEmails,
    getCoaRequestPreview,
    getNonConformingStats
} from '../api';

export const useQualityManagement = (user, navigationData, onNavigated) => {
    const gridRef = useRef();
    const [rowData, setRowData] = useState([]);
    const [isDrawerOpen, setIsDrawerOpen] = useState(false);
    const [selectedInbound, setSelectedInbound] = useState(null);
    const [history, setHistory] = useState([]);
    const [isUploading, setIsUploading] = useState(false);
    const [uploadingCoaKey, setUploadingCoaKey] = useState(null);
    const [isLoading, setIsLoading] = useState(false);
    const [isMailLoading, setIsMailLoading] = useState(false);
    const [activeTab, setActiveTab] = useState('info');
    const [isCoaPreviewOpen, setIsCoaPreviewOpen] = useState(false);
    const [coaPreviewData, setCoaPreviewData] = useState([]);
    const [isLabelModalOpen, setIsLabelModalOpen] = useState(false);
    const [labelInboundId, setLabelInboundId] = useState(null);
    const [nonConformingStats, setNonConformingStats] = useState(null);
    const [tightenedOnlyFilter, setTightenedOnlyFilter] = useState(false);

    const handleOpenLabelModal = (inboundId) => {
        setLabelInboundId(inboundId);
        setIsLabelModalOpen(true);
    };

    const { canEdit: canEditPerm, isAdmin: isPermAdmin } = usePermissions(user);
    const canEdit = canEditPerm('inboundInspection');
    const isAdmin = isPermAdmin;
    const isInternalQuality = canEdit;
    const isManufacturer = user?.roles?.some(r => r.authority === 'ROLE_MANUFACTURER');

    const getInitialDates = () => {
        const today = new Date();
        const lastWeek = new Date();
        lastWeek.setFullYear(today.getFullYear() - 1); // 1년으로 확장
        const format = d => {
            const y = d.getFullYear();
            const m = String(d.getMonth() + 1).padStart(2, '0');
            const day = String(d.getDate()).padStart(2, '0');
            return `${y}-${m}-${day}`;
        };
        return { start: format(lastWeek), end: format(today) };
    };

    // 검색 필터 상태
    const [searchParams, setSearchParams] = useState({
        startDate: getInitialDates().start,
        endDate: getInitialDates().end,
        itemCode: '',
        productName: '',
        lotNumber: '',
        manufacturer: '',
        excludeStatus: 'STEP5_FINAL_COMPLETE' // 초기값: 완료건 제외
    });

    const [manufacturers, setManufacturers] = useState([]);
    const [changedRows, setChangedRows] = useState(new Set());

    const overallStatusMap = {
        'STEP1_WAITING': '1. 입고 검사 대기 중',
        'STEP2_INBOUND_COMPLETE': '2. 입고 검사 완료',
        'STEP3_CONTROL_CHECKING': '3. 관리품 확인 중',
        'STEP4_CONTROL_COMPLETE': '4. 관리품 완료',
        'STEP5_FINAL_COMPLETE': '5. 최종 검사 완료'
    };

    const getFullUrl = (url) => url?.startsWith('http') ? url : `${api.defaults.baseURL.replace('/api', '')}${url}`;

    const getCleanFileName = (path) => {
        if (!path) return '';
        let fileName = decodeURIComponent(path.split('/').pop());

        // Handle OLD format: UUID_OriginalName.pdf
        const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_/;
        if (uuidRegex.test(fileName)) {
            return fileName.replace(uuidRegex, '');
        }

        // Handle NEW format: Prefix_shortUUID.ext
        const shortUuidRegex = /_[0-9a-f]{8}(\.[a-zA-Z0-9]+)$/;
        if (shortUuidRegex.test(fileName)) {
            return fileName.replace(shortUuidRegex, '$1');
        }

        return fileName;
    };

    const hasFetchedOnMount = useRef(false);
    useEffect(() => {
        if (hasFetchedOnMount.current) return;
        hasFetchedOnMount.current = true;
        fetchInboundData();
        loadManufacturers();
        fetchNonConformingStats();
    }, []);

    const fetchNonConformingStats = async () => {
        try {
            const res = await getNonConformingStats();
            setNonConformingStats(res.data || null);
        } catch {
            // Silently fail
        }
    };

    const loadManufacturers = async () => {
        try {
            const res = await getManufacturers();
            setManufacturers(res.data || []);
        } catch (error) {
            // Silently fail
        }
    };

    useEffect(() => {
        if (navigationData && navigationData.id && rowData.length > 0) {
            const target = rowData.find(item => item.id === navigationData.id);
            if (target) {
                handleRowAction(target);
            }
            if (onNavigated) onNavigated();
        }
    }, [navigationData, rowData]);

    const fetchInboundData = async () => {
        setIsLoading(true);
        try {
            const itemCodeTokens = splitSearchTokens(searchParams.itemCode);
            const nameTokens = splitSearchTokens(searchParams.productName);
            const lotTokens = splitSearchTokens(searchParams.lotNumber);
            const mfrTokens = splitSearchTokens(searchParams.manufacturer);

            const queryParams = {
                ...searchParams,
                itemCode: itemCodeTokens.length > 0 ? itemCodeTokens[0] : undefined,
                productName: nameTokens.length > 0 ? nameTokens[0] : undefined,
                lotNumber: lotTokens.length > 0 ? lotTokens[0] : undefined,
                manufacturer: mfrTokens.length > 0 ? mfrTokens[0] : undefined
            };

            const response = await getInboundData(queryParams);
            let data = response.data || [];

            // excludeStatus 필터값에 따른 입고검사 상태 필터링
            if (searchParams.excludeStatus) {
                const statusFilter = searchParams.excludeStatus;
                if (statusFilter === 'STEP5_FINAL_COMPLETE') {
                    data = data.filter(item => item.overallStatus !== 'STEP5_FINAL_COMPLETE');
                } else {
                    data = data.filter(item => {
                        const currentStatus = item.inboundInspectionStatus || '검사 대기';
                        return currentStatus === statusFilter;
                    });
                }
            }

            // 다중 키워드(쉼표/공백 구분 AND 조건) 정밀 필터링
            data = data.filter(item => {
                if (searchParams.itemCode?.trim() && !matchesAllTokens(item.itemCode, searchParams.itemCode)) return false;
                if (searchParams.productName?.trim() && !matchesAllTokens(item.productName, searchParams.productName)) return false;
                if (searchParams.lotNumber?.trim() && !matchesAllTokens(item.lotNumber, searchParams.lotNumber)) return false;
                if (searchParams.manufacturer?.trim() && !matchesAllTokens(item.manufacturer, searchParams.manufacturer)) return false;
                return true;
            });

            setRowData(data);
        } catch (error) {
            toast.error("입고 데이터를 불러오지 못했습니다.");
        } finally {
            finishLoadingAfterPaint(setIsLoading);
        }
    };

    const handleSync = async () => {
        try {
            await triggerWmsFetch();
            toast.success("WMS 데이터 동기화 완료!");
            fetchInboundData();
        } catch (error) {
            toast.error("데이터 동기화에 실패했습니다.");
        }
    };

    const onCellValueChanged = (params) => {
        params.node.setSelected(true); // 수정 시 자동 체크
        setChangedRows(prev => new Set(prev).add(params.data.id));
    };

    const handleBatchSave = async () => {
        if (!gridRef.current) return;
        const selectedNodes = gridRef.current.api.getSelectedNodes();
        if (selectedNodes.length === 0) {
            toast.warning("저장할 수정사항이 없습니다.");
            return;
        }

        const updates = selectedNodes.map(node => node.data);
        let successCount = 0;

        try {
            // [일괄 배치 저장 최적화] 다중 개별 HTTP 요청 대신 단일 배치 API로 통합 전송
            await batchUpdateInboundData(updates);
            successCount = updates.length;
            toast.success(`${successCount}건의 수정사항이 일괄 저장되었습니다.`);
            setChangedRows(new Set());
            gridRef.current.api.deselectAll();
            fetchInboundData();
        } catch (error) {
            toast.error("일괄 저장 실패: " + (error.response?.data?.message || error.message));
            fetchInboundData();
        }
    };

    const handleRowAction = async (data) => {
        setSelectedInbound(data);
        setActiveTab('info');
        setIsDrawerOpen(true);
        try {
            const res = await getInboundHistory(data.id);
            setHistory(res.data);
        } catch (error) {
            // Silently fail
        }
    };

    const handleFileUpload = async (e, record, field = 'coaFileUrl', options = {}) => {
        const file = e?.target?.files?.[0] || e?.dataTransfer?.files?.[0] || (e instanceof File ? e : null);
        if (!file) return;

        const resetInput = () => {
            if (e?.target && 'value' in e.target) {
                e.target.value = '';
            }
        };

        const lowerName = file.name.toLowerCase();
        const isAllowedType = file.type === 'application/pdf' || file.type.startsWith('image/') ||
            /\.(pdf|png|jpe?g|webp|gif)$/i.test(lowerName);
        if (!isAllowedType) {
            toast.error("PDF 또는 이미지 파일만 업로드 가능합니다.");
            resetInput();
            return;
        }

        // Validation: File Size (10MB limit)
        const MAX_SIZE = 10 * 1024 * 1024;
        if (file.size > MAX_SIZE) {
            toast.error("파일 크기는 10MB를 초과할 수 없습니다.");
            resetInput();
            return;
        }

        const cellKey = `${record.id}:${field}`;
        setUploadingCoaKey(cellKey);
        setIsUploading(true);
        const toastId = toast.loading("파일을 업로드 중입니다...");
        try {
            const res = await uploadCoaFile(file, record.productName);
            const fileUrl = res.data;

            const existingUrls = record[field] && typeof record[field] === 'string'
                ? record[field].split(',').map(u => u.trim()).filter(Boolean)
                : [];
            let nextUrls;
            if (typeof options.replaceIndex === 'number' && options.replaceIndex >= 0 && options.replaceIndex < existingUrls.length) {
                nextUrls = existingUrls.map((u, i) => (i === options.replaceIndex ? fileUrl : u));
            } else {
                nextUrls = [...existingUrls, fileUrl];
            }
            const newCoaFileUrl = nextUrls.join(',');
            const updated = { ...record, [field]: newCoaFileUrl };
            await updateInboundData(record.id, updated);

            setRowData(prev => prev.map(row => row.id === record.id ? updated : row));
            const gridApi = gridRef.current?.api;
            if (gridApi) {
                const node = gridApi.getRowNode(String(record.id));
                if (node) node.setSelected(true);
            }

            if (selectedInbound?.id === record.id) setSelectedInbound(updated);

            toast.update(toastId, { render: "COA 파일이 성공적으로 업로드되었습니다.", type: "success", isLoading: false, autoClose: 3000 });
        } catch (error) {
            toast.update(toastId, { render: "업로드 실패: " + (error.response?.data?.message || error.response?.data || error.message), type: "error", isLoading: false, autoClose: 5000 });
        } finally {
            setUploadingCoaKey(null);
            setIsUploading(false);
            resetInput();
        }
    };

    const handleExcelImport = async (e) => {
        const file = e.target.files[0];
        if (!file) return;

        const toastId = toast.loading("엑셀 데이터를 업로드 중입니다...");
        try {
            const res = await importInboundExcel(file);
            toast.update(toastId, { render: res.data, type: "success", isLoading: false, autoClose: 3000 });
            fetchInboundData();
        } catch (error) {
            toast.update(toastId, { render: "엑셀 업로드 실패: " + (error.response?.data?.message || error.response?.data || error.message), type: "error", isLoading: false, autoClose: 5000 });
        } finally {
            e.target.value = '';
        }
    };

    const handleDownloadTemplate = async () => {
        try {
            const response = await downloadInboundTemplate();
            const url = window.URL.createObjectURL(new Blob([response.data]));
            const link = document.createElement('a');
            link.href = url;
            link.setAttribute('download', 'InboundImport_Template.xlsx');
            document.body.appendChild(link);
            link.click();
            link.remove();
        } catch (error) {
            toast.error("양식 다운로드에 실패했습니다.");
        }
    };

    const handleRequestCoa = async () => {
        if (!searchParams.startDate || !searchParams.endDate) {
            toast.error("조회 기간(시작일, 종료일)이 입력되어야 합니다.");
            return;
        }

        setIsMailLoading(true);
        const toastId = toast.loading("성적서 미제출 건 미리보기를 수집 중입니다...");
        try {
            const res = await getCoaRequestPreview(searchParams.startDate, searchParams.endDate);
            if (!res.data || res.data.length === 0) {
                toast.update(toastId, { render: "해당 기간 내 성적서 미제출 건이 없습니다.", type: "info", isLoading: false, autoClose: 4000 });
                return;
            }
            setCoaPreviewData(res.data);
            setIsCoaPreviewOpen(true);
            toast.dismiss(toastId);
        } catch (error) {
            toast.update(toastId, { render: "미리보기 조회 실패: " + (error.response?.data?.message || error.message), type: "error", isLoading: false, autoClose: 5000 });
        } finally {
            setIsMailLoading(false);
        }
    };

    const handleCoaSend = async (customEmails = {}) => {
        setIsCoaPreviewOpen(false);
        setIsMailLoading(true);
        const toastId = toast.loading("이메일을 순차 발송 중입니다...");
        try {
            const res = await requestCoaEmails(searchParams.startDate, searchParams.endDate, customEmails);
            const { successCount, failureCount, noEmailManufacturers, message } = res.data;

            let msg = message || `메일 발송 완료: 성공 ${successCount}건`;
            if (!message && failureCount > 0) {
                msg += `, 실패 ${failureCount}건`;
            }
            toast.update(toastId, {
                render: msg,
                type: failureCount > 0 && successCount === 0 ? "error" : "success",
                isLoading: false,
                autoClose: 5000
            });

            if (noEmailManufacturers && noEmailManufacturers.length > 0) {
                toast.warning(`이메일 주소 미등록 제조사: ${noEmailManufacturers.join(", ")}`, { autoClose: 8000 });
            }
        } catch (error) {
            toast.update(toastId, { render: "이메일 발송 실패: " + (error.response?.data?.message || error.message), type: "error", isLoading: false, autoClose: 5000 });
        } finally {
            setIsMailLoading(false);
        }
    };

    return {
        gridRef,
        rowData,
        setRowData,
        isDrawerOpen,
        setIsDrawerOpen,
        selectedInbound,
        setSelectedInbound,
        history,
        setHistory,
        isUploading,
        uploadingCoaKey,
        isLoading,
        isMailLoading,
        activeTab,
        setActiveTab,
        searchParams,
        setSearchParams,
        manufacturers,
        isAdmin,
        isQuality: canEdit,
        isInternalQuality: canEdit,
        isManufacturer,
        canEdit,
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
        handleExcelImport,
        handleDownloadTemplate,
        handleRequestCoa,
        handleCoaSend,
        isCoaPreviewOpen,
        setIsCoaPreviewOpen,
        coaPreviewData,
        isLabelModalOpen,
        setIsLabelModalOpen,
        labelInboundId,
        handleOpenLabelModal,
        nonConformingStats,
        fetchNonConformingStats,
        tightenedOnlyFilter,
        setTightenedOnlyFilter
    };
};
