/**
 * @fileoverview 입고 품질 검사 관리(QualityManagement) 화면 비즈니스 로직 및 상태 통합 훅
 * @description 입고 검사 목록 조회, 다중 토큰 정밀 필터링, AG-Grid 셀 편집 변경행(`changedRows`) 추적,
 * COA 성적서 업로드/삭제 스테이징, 일괄 저장, WMS 동기화, 엑셀 입출력, 미제출 성적서 일괄 이메일 발송,
 * 부적합 통계 조회 및 탭 상태(`tabStateStore`)·이탈 방지 가드(`NavigationGuard`)를 통합 관리합니다.
 * @api getInboundData, updateInboundData, batchUpdateInboundData, getInboundHistory, uploadCoaFile,
 * triggerWmsFetch, getManufacturers, importInboundExcel, downloadInboundTemplate,
 * requestCoaEmails, getCoaRequestPreview, getNonConformingStats
 * @related useDataLoading.js, useDateRangePreset.jsx, tabStateStore.js, searchUtils.js
 */

import { useState, useEffect, useRef, useCallback, useMemo } from 'react';
import { toast } from 'react-toastify';
import { usePermissions } from '../usePermissions';
import { splitSearchTokens, matchesAllTokens } from '../utils/searchUtils';
import { finishLoadingAfterPaint } from './useDataLoading';
import { DEFAULT_RANGE_MONTHS, getDefaultDateRangeMonths } from './useDateRangePreset';
import { getTabState, setTabState } from '../utils/tabStateStore';
import { useNavigationGuard } from '../context/NavigationGuardContext';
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

/**
 * 입고 품질 검사 관리 화면의 전체 상태와 핸들러를 제공하는 커스텀 훅입니다.
 *
 * @param {Object} user - 현재 로그인한 사용자 정보 객체
 * @param {Object|null} navigationData - 딥링크/화면 전환 시 전달된 대상 입고건 정보 (`{ id }`)
 * @param {Function|null} onNavigated - `navigationData` 처리 완료 후 호출되는 콜백
 * @returns {Object} 그리드 참조, 조회 데이터, 필터 상태, 업로드/저장/메일/모달 제어 핸들러 일체
 */
export const useQualityManagement = (user, navigationData, onNavigated) => {
    // 1. MDI 탭 전환 복귀 시 저장된 입고품질 검색·페이지 상태 복원
    const savedQualityState = useMemo(() => getTabState('quality'), []);
    const { registerGuard, unregisterGuard } = useNavigationGuard() || {};
    const gridRef = useRef();
    const [rowData, setRowData] = useState(() => savedQualityState?.rowData || []);
    const [isDrawerOpen, setIsDrawerOpen] = useState(false);
    const [selectedInbound, setSelectedInbound] = useState(null);
    const [history, setHistory] = useState([]);
    const [isUploading, setIsUploading] = useState(false);
    const [uploadingCoaKey, setUploadingCoaKey] = useState(null);
    const [uploadProgress, setUploadProgress] = useState(0);
    const uploadProgressRef = useRef(0);
    const [isLoading, setIsLoading] = useState(false);
    const [isMailLoading, setIsMailLoading] = useState(false);
    const [activeTab, setActiveTab] = useState('info');
    const [isCoaPreviewOpen, setIsCoaPreviewOpen] = useState(false);
    const [coaPreviewData, setCoaPreviewData] = useState([]);
    const [isLabelModalOpen, setIsLabelModalOpen] = useState(false);
    const [labelInboundId, setLabelInboundId] = useState(null);
    const [nonConformingStats, setNonConformingStats] = useState(() => savedQualityState?.stats || null);
    const [tightenedOnlyFilter, setTightenedOnlyFilter] = useState(() => Boolean(savedQualityState?.tightenedOnlyFilter));

    const handleOpenLabelModal = useCallback((inboundId) => {
        setLabelInboundId(inboundId);
        setIsLabelModalOpen(true);
    }, []);

    const { canEdit: canEditPerm, isAdmin: isPermAdmin } = usePermissions(user);
    const canEdit = canEditPerm('inboundInspection');
    const isAdmin = isPermAdmin;
    const isInternalQuality = canEdit;
    const isManufacturer = user?.roles?.some(r => r.authority === 'ROLE_MANUFACTURER');

    const getInitialDates = () => {
        const range = getDefaultDateRangeMonths(DEFAULT_RANGE_MONTHS);
        return { start: range.startDate, end: range.endDate };
    };

    // 검색 필터 상태
    const [searchParams, setSearchParams] = useState(() => savedQualityState?.filters || {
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
    const changedRowsRef = useRef(changedRows);
    changedRowsRef.current = changedRows;

    // 변경된 행 Set 갱신 시 AG-Grid 행 스타일(변경 표시 등) 즉시 재렌더링
    useEffect(() => {
        if (gridRef.current?.api) {
            gridRef.current.api.redrawRows();
        }
    }, [changedRows]);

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

    // 2. 최초 마운트 시 복원된 검색 결과가 없을 때만 기본 목록 1회 조회
    const hasFetchedOnMount = useRef(false);
    useEffect(() => {
        if (hasFetchedOnMount.current) return;
        hasFetchedOnMount.current = true;
        // [MDI 복귀 보호] 이미 조회한 탭으로 돌아온 경우 서버 재호출 생략
        if (!savedQualityState?.hasSearched) {
            fetchInboundData();
        }
        loadManufacturers();
        if (!savedQualityState?.stats) {
            fetchNonConformingStats();
        }
    }, []);

    useEffect(() => {
        if (!registerGuard || !unregisterGuard) return;
        const guardId = 'quality-management-dirty';
        registerGuard({
            id: guardId,
            targetName: '입고 품질 검사 관리',
            isDirty: () => {
                const count = changedRowsRef.current.size;
                return count > 0
                    ? { isDirty: true, changedFields: [`미저장 수정 항목 ${count}건`] }
                    : false;
            }
        });
        return () => unregisterGuard(guardId);
    }, [registerGuard, unregisterGuard]);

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

    /**
     * 검색 조건을 기반으로 입고 품질 검사 목록을 서버에서 조회하고,
     * 상태 필터 및 다중 토큰 AND 조건으로 정밀 필터링한 뒤 `tabStateStore`에 저장합니다.
     *
     * @returns {Promise<void>}
     */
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
            setTabState('quality', {
                filters: searchParams,
                rowData: data,
                totalCount: data.length,
                hasSearched: true
            });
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

    /**
     * AG-Grid 셀 값 변경 시 해당 행을 선택 처리하고 `changedRows`에 등록한 뒤 행을 재렌더링합니다.
     *
     * @param {Object} params - AG-Grid `onCellValueChanged` 이벤트 파라미터
     * @returns {void}
     */
    const onCellValueChanged = useCallback((params) => {
        if (params?.node && typeof params.node.setSelected === 'function') {
            params.node.setSelected(true);
        }
        const rowId = params?.data?.id;
        if (rowId == null) return;
        setChangedRows(prev => {
            const next = new Set(prev);
            next.add(rowId);
            return next;
        });
        if (gridRef.current?.api && params?.node) {
            gridRef.current.api.redrawRows({ rowNodes: [params.node] });
        }
    }, []);

    /**
     * `changedRows` 및 체크박스 선택된 행들을 모아 서버에 일괄 저장하고 변경 추적 상태를 초기화합니다.
     *
     * @returns {Promise<void>}
     */
    const handleBatchSave = async () => {
        const selectedNodes = gridRef.current?.api?.getSelectedNodes?.() || [];
        const selectedIds = selectedNodes.map(n => n.data?.id).filter(Boolean);
        const dirtyIds = Array.from(new Set([...Array.from(changedRows), ...selectedIds]));
        if (dirtyIds.length === 0) {
            toast.warning("저장할 수정사항이 없습니다.");
            return;
        }

        const dirtySet = new Set(dirtyIds);
        const updates = rowData.filter(row => dirtySet.has(row.id));
        if (updates.length === 0) {
            toast.warning("저장할 수정사항이 없습니다.");
            return;
        }

        try {
            await batchUpdateInboundData(updates);
            toast.success(`${updates.length}건의 수정사항이 최종 저장되었습니다.`);
            setChangedRows(new Set());
            if (gridRef.current?.api) {
                gridRef.current.api.deselectAll();
                gridRef.current.api.redrawRows();
            }
            setTabState('quality', {
                filters: searchParams,
                rowData,
                totalCount: rowData.length,
                hasSearched: true
            });
            fetchNonConformingStats();
        } catch (error) {
            toast.error("일괄 저장 실패: " + (error.response?.data?.message || error.message));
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

    /**
     * COA 성적서 파일을 업로드하고, 반환된 URL을 해당 행에 스테이징(추가/교체)한 뒤
     * `changedRows`에 등록 및 대상 행만 선택·재렌더링(`redrawRows`)합니다. (최종 DB 반영은 [저장] 시 수행)
     *
     * @param {Event|File} e - 파일 input change 이벤트, drop 이벤트, 또는 File 객체
     * @param {Object} record - 대상 입고 검사 행 데이터
     * @param {string} [field='coaFileUrl'] - 업로드 URL을 저장할 행 필드명
     * @param {Object} [options={}] - 추가 옵션 (`replaceIndex` 지정 시 기존 URL 인덱스를 교체)
     * @returns {Promise<void>}
     */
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
        setUploadProgress(0);
        uploadProgressRef.current = 0;
        setIsUploading(true);
        try {
            const res = await uploadCoaFile(file, record.productName, (progressEvent) => {
                const pct = progressEvent?.total
                    ? Math.min(99, Math.round((progressEvent.loaded * 100) / progressEvent.total))
                    : 0;
                uploadProgressRef.current = pct;
                setUploadProgress(pct);
                const gridApi = gridRef.current?.api;
                if (gridApi) {
                    const node = gridApi.getRowNode(String(record.id));
                    if (node) gridApi.refreshCells({ rowNodes: [node], columns: [field], force: true });
                }
            });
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

            setRowData(prev => {
                const nextRows = prev.map(row => row.id === record.id ? updated : row);
                setTabState('quality', { filters: searchParams, rowData: nextRows, totalCount: nextRows.length, hasSearched: true });
                return nextRows;
            });
            setChangedRows(prev => {
                const next = new Set(prev);
                next.add(record.id);
                return next;
            });
            const gridApi = gridRef.current?.api;
            if (gridApi) {
                const node = gridApi.getRowNode(String(record.id));
                if (node) {
                    node.setSelected(true);
                    gridApi.redrawRows({ rowNodes: [node] });
                }
            }

            if (selectedInbound?.id === record.id) setSelectedInbound(updated);

            toast.info("파일이 업로드되었습니다. 상단 [저장] 버튼을 눌러 최종 반영하세요.", { autoClose: 3500 });
        } catch (error) {
            toast.error("업로드 실패: " + (error.response?.data?.message || error.response?.data || error.message));
        } finally {
            setUploadingCoaKey(null);
            setUploadProgress(0);
            uploadProgressRef.current = 0;
            setIsUploading(false);
            resetInput();
        }
    };

    /**
     * 스테이징된 COA 성적서 URL 목록에서 지정 인덱스의 파일을 제거하고 `changedRows` 및 행을 재렌더링합니다.
     *
     * @param {Object} record - 대상 입고 검사 행 데이터
     * @param {string} field - COA URL 필드명
     * @param {number} [removeIndex=0] - 제거할 쉼표 구분 URL 인덱스
     * @returns {void}
     */
    const handleRemoveCoaFile = useCallback((record, field, removeIndex = 0) => {
        if (!record) return;
        const existingUrls = record[field] && typeof record[field] === 'string'
            ? record[field].split(',').map(u => u.trim()).filter(Boolean)
            : [];
        const remainingUrls = existingUrls.filter((_, idx) => idx !== removeIndex).join(',');
        const updated = { ...record, [field]: remainingUrls || null };

        setRowData(prev => {
            const nextRows = prev.map(row => row.id === record.id ? updated : row);
            setTabState('quality', { filters: searchParams, rowData: nextRows, totalCount: nextRows.length, hasSearched: true });
            return nextRows;
        });
        setChangedRows(prev => {
            const next = new Set(prev);
            next.add(record.id);
            return next;
        });
        const gridApi = gridRef.current?.api;
        if (gridApi) {
            const node = gridApi.getRowNode(String(record.id));
            if (node) {
                node.setSelected(true);
                gridApi.redrawRows({ rowNodes: [node] });
            }
        }
        if (selectedInbound?.id === record.id) setSelectedInbound(updated);
        toast.info("COA 삭제가 반영 대기 중입니다. 상단 [저장] 버튼을 눌러 확정하세요.");
    }, [searchParams, selectedInbound]);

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
        uploadProgress,
        uploadProgressRef,
        changedRows,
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
        handleRemoveCoaFile,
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
