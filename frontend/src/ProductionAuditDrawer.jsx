/**
 * @fileoverview 생산감리 사진 업로드, 규격 확인, 승인/반려, 메일 발송 및 전자결재 상신 드로어
 * @description
 * - Props 계약: `{ audit, onClose, user, onSaveSuccess }`
 *   - `audit`: 수정/조회 대상 생산감리 객체 (신규/미진행 품목이면 null 또는 id 없음)
 *   - `onClose`: 드로어 닫기 콜백
 *   - `user`: 현재 로그인 사용자 객체 (`usePermissions` 및 역할 기반 상태 결정에 사용)
 *   - `onSaveSuccess`: 저장/승인/반려/삭제/메일발송 완료 후 부모 목록 동기화 콜백
 * - 부모 페이지와의 데이터 동기화 및 미저장 이탈 경고 흐름:
 *   - `audit` prop 변경 시 `formData`를 동기화하고 `api.getProductionAuditPackagingContext(audit.itemCode)`로 포장/채널 가이드를 병합합니다.
 *   - 저장/메일 발송/상태 변경 시 `onSaveSuccess()`를 호출해 부모 목록을 재조회합니다.
 *   - 저장 버튼은 `SaveConfirmModal`로 최종 확인을 거치며, 별도 미저장 이탈 경고 가드는 사용하지 않습니다.
 * - 스타일링: Tailwind CSS 미사용 (`index.css`의 `.drawer-overlay`, `.drawer`, `.badge` 및 인라인 `style` 전용)
 * @api
 * - `createProductionAudit` / `updateProductionAudit` / `deleteProductionAudit`: 생산감리 생성/수정/삭제
 * - `toggleProductDisclosure(itemCode, isDisclosed)`: 감리 데이터 없이 제조사 공개 여부만 단독 토글
 * - `uploadFile(optimized, prefix)`: 이미지 압축(`optimizeImage`) 후 동시성 제어(`runWithConcurrency`) 업로드
 * - `getProductionAuditHistory(id)`: 감리 변경 이력 조회
 * - `api.getProductionAuditPackagingContext(itemCode)`: 품목별 포장/채널 가이드 컨텍스트 조회
 * - `api.getProductionAuditEmailPreview(targetId)` / `api.sendProductionAuditEmail(targetId, emailForm)`: 메일 미리보기 및 발송
 * - `api.getCompanyDepartmentsAndEmails(companyName)` / `api.getActiveMailTemplates('PRODUCTION_AUDIT')` / `fetchApprovalDocTypes(true)`
 * @related
 * - `ProductionAuditPage.jsx` (생산감리 목록 및 드로어 호출)
 * - `ProductSearchPopup.jsx` (품목 검색 팝업)
 * - `ApprovalSubmitModal.jsx` (생산감리 전자결재 상신 모달)
 * - `components/common/ManufacturerRecipientAutocomplete.jsx` (제조사 수신자 자동완성)
 */
import React, { useState, useEffect } from 'react';
import { createPortal } from 'react-dom';
import {
    createProductionAudit,
    updateProductionAudit,
    toggleProductDisclosure,
    uploadFile,
    getProductionAuditHistory,
    deleteProductionAudit,
    fetchApprovalDocTypes,
    getFileUrl
} from './api';
import * as api from './api';
import { toast } from 'react-toastify';
import DOMPurify from 'dompurify';
import ProductSearchPopup from './ProductSearchPopup';
import SaveConfirmModal from './components/SaveConfirmModal';
import { usePermissions } from './usePermissions';
import ApprovalSubmitModal from './ApprovalSubmitModal';
import CommonFilePreviewModal from './components/common/CommonFilePreviewModal';
import ManufacturerRecipientAutocomplete from './components/common/ManufacturerRecipientAutocomplete';
import { optimizeImage, runWithConcurrency, MAX_CONCURRENT_UPLOADS } from './utils/imageCompressor';
import { PRODUCTION_AUDIT_CATEGORIES } from './constants/productionAuditCategories';
import { fileNameOf, useFileNames } from './utils/fileNames';

const ProductionAuditDrawer = ({ audit, onClose, user, onSaveSuccess }) => {
    useFileNames();
    const [formData, setFormData] = useState({
        itemCode: '',
        productName: '',
        manufacturerName: '',
        productionDate: '',
        containerImages: '',
        boxImages: '',
        loadImages: '',
        inboxImages: '',
        outboxImages: '',
        palletImages: '',
        containerNetWeight: '',
        palletTotalHeightMm: '',
        hasInboxOrZipperBag: false,
        hasChannelSticker: false,
        hasCornerPost: false,
        channelCode: '',
        channelName: '',
        channelGuidance: null,
        status: 'SUBMITTED',
        rejectionReason: '',
        isDisclosed: false
    });

    // 모달/권한/이력/메일/업로드 진행 상태
    const [isSearchOpen, setIsSearchOpen] = useState(false);
    const [isConfirmOpen, setIsConfirmOpen] = useState(false);
    const [isQualityUser, setIsQualityUser] = useState(false);
    const [isManufacturer, setIsManufacturer] = useState(false);
    const [activeTab, setActiveTab] = useState('details');
    const [history, setHistory] = useState([]);
    const [permissions, setPermissions] = useState({
        canManageDisclosure: false,
        canViewHistory: false
    });

    // 메일 발송 모달, 부서별 수신자 및 전자결재/파일 업로드 상태
    const [templates, setTemplates] = useState([]);
    const [selectedTemplate, setSelectedTemplate] = useState('');
    const [isSendingEmail, setIsSendingEmail] = useState(false);
    const [isEmailModalOpen, setIsEmailModalOpen] = useState(false);
    const [emailForm, setEmailForm] = useState({ toEmail: '', subject: '', body: '' });
    const [hasCrossVendorEmail, setHasCrossVendorEmail] = useState(false);
    const [initialToEmail, setInitialToEmail] = useState('');
    const [deptEmails, setDeptEmails] = useState({});
    const [selectedDepts, setSelectedDepts] = useState([]);
    const [emailModalTab, setEmailModalTab] = useState('preview');
    const [isApprovalModalOpen, setIsApprovalModalOpen] = useState(false);
    const [isProdAuditDocTypeActive, setIsProdAuditDocTypeActive] = useState(false);
    const [previewModalFile, setPreviewModalFile] = useState(null);
    const [isUploading, setIsUploading] = useState(false);
    const [uploadProgress, setUploadProgress] = useState(null);
    const [brokenImages, setBrokenImages] = useState({});
    const isMobile = typeof window !== 'undefined' && window.innerWidth <= 768;

    const { canEdit, isAdmin, hasPerm, canDelete, canApproveProdAudit, getAccessProps } = usePermissions(user);
    const canRegister = canEdit('qualityPhotoAudit');

    const isManufacturerAccount = user?.department === '제조사' || user?.roles?.some(r => r.authority?.startsWith('ROLE_') && r.authority.includes('MANUFACTURER'));
    // 마운트 시 전자결재 문서유형(PROD_AUDIT) 활성화 여부 확인
    useEffect(() => {
        // 결재 기능은 제조사 계정에 제공하지 않는다
        if (isManufacturerAccount) return;
        fetchApprovalDocTypes(true)
            .then(res => {
                const list = res.data || [];
                setIsProdAuditDocTypeActive(list.some(dt => dt.code === 'PROD_AUDIT'));
            })
            .catch(() => setIsProdAuditDocTypeActive(false));
    }, [isManufacturerAccount]);

    // audit 또는 user 변경 시 권한 플래그 계산, formData 동기화 및 포장 컨텍스트/이력 조회
    useEffect(() => {
        setIsQualityUser(isAdmin || (canEdit('qualityPhotoAudit') && !isManufacturerAccount));
        setIsManufacturer(user?.roles?.some(r => r.authority?.includes('MANUFACTURER')));

        // 세부 기능 권한 기반 플래그
        const canManageDisclosure = isAdmin || hasPerm('AUDIT_DISCLOSE_MANAGE');
        const canViewHistory = isAdmin || (hasPerm('VIEW_CHANGE_HISTORY') && !isManufacturerAccount);
        const canEditApproved = isAdmin || hasPerm('AUDIT_EDIT_APPROVED');

        setPermissions({ canManageDisclosure, canViewHistory, canEditApproved });

        if (audit) {
            setBrokenImages({});
            setFormData({
                ...audit,
                productionDate: audit.productionDate || '',
                inboxImages: audit.inboxImages || '',
                outboxImages: audit.outboxImages || '',
                palletImages: audit.palletImages || audit.loadImages || '',
                containerNetWeight: audit.containerNetWeight ?? '',
                palletTotalHeightMm: audit.palletTotalHeightMm ?? '',
                hasInboxOrZipperBag: !!audit.hasInboxOrZipperBag,
                hasChannelSticker: !!audit.hasChannelSticker,
                hasCornerPost: !!audit.hasCornerPost,
                channelCode: audit.channelCode || '',
                channelName: audit.channelName || '',
                channelGuidance: audit.channelGuidance || null,
                rejectionReason: audit.rejectionReason || '',
                status: audit.status || 'SUBMITTED',
                isDisclosed: !!audit.isDisclosed
            });
            if (audit.itemCode) {
                api.getProductionAuditPackagingContext(audit.itemCode)
                    .then(res => {
                        if (res?.data) {
                            setFormData(prev => ({
                                ...prev,
                                hasInboxOrZipperBag: !!res.data.hasInboxOrZipperBag,
                                hasChannelSticker: !!res.data.hasChannelSticker,
                                hasCornerPost: !!res.data.hasCornerPost,
                                channelCode: res.data.channelCode || prev.channelCode || '',
                                channelName: res.data.channelName || prev.channelName || '',
                                channelGuidance: res.data.channelGuidance || prev.channelGuidance || null
                            }));
                        }
                    })
                    .catch(() => {});
            }
            if (canViewHistory && audit.id) fetchHistory(audit.id);
        }
    }, [audit, user]);

    // Load templates for PRODUCTION_AUDIT
    useEffect(() => {
        if (!isManufacturer) {
            api.getActiveMailTemplates('PRODUCTION_AUDIT')
                .then(res => {
                    setTemplates(res.data);
                    if (res.data.length > 0) setSelectedTemplate(res.data[0].templateCode);
                })
                .catch(err => console.error("Failed to load templates", err));
        }
    }, [isManufacturer]);

    const fetchHistory = async (id) => {
        if (!id || id === 'null' || id === 'undefined') {
            setHistory([]);
            return;
        }
        try {
            const res = await getProductionAuditHistory(id);
            setHistory(res.data || []);
        } catch (error) {
            // Fetch history fail
        }
    };

    const fieldTranslations = {
        productionDate: '생산일자',
        status: '진행상태',
        isDisclosed: '제조사 공개여부',
        rejectionReason: '반려사유',
        containerImages: '용기 사진',
        boxImages: '단상자 사진',
        loadImages: '적재 사진'
    };

    const formatHistoryValue = (val, fieldName) => {
        if (!val || val === 'null' || val === '[]' || val === '-' || val === '{}') return '없음';
        if (typeof val === 'boolean' || val === 'true' || val === 'false') {
            return String(val) === 'true' ? '예' : '아니오';
        }
        if (fieldName === 'status') {
            if (val === 'SUBMITTED') return '제출됨';
            if (val === 'APPROVED') return '승인됨';
            if (val === 'PENDING') return '미진행';
            if (val === 'REJECTED') return '반려됨';
        }
        try {
            const parsed = JSON.parse(val);
            if (typeof parsed === 'boolean') return parsed ? '예' : '아니오';

            if (Array.isArray(parsed)) {
                if (parsed.length === 0) return '없음';
                return parsed.map((item) => {
                    if (typeof item === 'string') {
                        if (item.startsWith('http') || item.startsWith('/uploads')) {
                            return fileNameOf(item);
                        }
                        return item;
                    }
                    return String(item);
                }).join(', ');
            }
        } catch (e) { }

        if (typeof val === 'string' && (val.startsWith('http') || val.startsWith('/uploads'))) {
            return fileNameOf(val);
        }
        // 컴마로 구분된 여러 이미지 처리
        if (typeof val === 'string' && val.includes('/uploads/')) {
            return val.split(',').map(item => fileNameOf(item)).join(', ');
        }

        return val;
    };

    const handleProductSelect = (product) => {
        setFormData(prev => ({
            ...prev,
            itemCode: product.itemCode,
            productName: product.productName,
            manufacturerName: product.manufacturerName || user?.companyName || ''
        }));
        setIsSearchOpen(false);
        if (product.itemCode) {
            api.getProductionAuditPackagingContext(product.itemCode)
                .then(res => {
                    if (res?.data) {
                        setFormData(prev => ({
                            ...prev,
                            hasInboxOrZipperBag: !!res.data.hasInboxOrZipperBag,
                            hasChannelSticker: !!res.data.hasChannelSticker,
                            hasCornerPost: !!res.data.hasCornerPost,
                            channelCode: res.data.channelCode || '',
                            channelName: res.data.channelName || '',
                            channelGuidance: res.data.channelGuidance || null
                        }));
                    }
                })
                .catch(() => {});
        }
    };

    /**
     * 생산감리 카테고리별 사진 다중 압축 업로드 핸들러
     */
    const handleFileUpload = async (e, field) => {
        // 1. 선택된 파일 추출 및 빈 선택 조기 반환
        const files = Array.from(e.target.files);
        if (files.length === 0) return;

        // 2. 업로드 진행 상태 및 프로그레스 초기화
        setIsUploading(true);
        setUploadProgress({ current: 0, total: files.length });

        try {
            // 3. 동시성 제한(MAX_CONCURRENT_UPLOADS) 하에 이미지 최적화 후 서버 업로드 실행
            const results = await runWithConcurrency(
                files,
                async (file) => {
                    const optimized = await optimizeImage(file);
                    const res = await uploadFile(optimized, formData.productName || 'audit');
                    return res.data;
                },
                MAX_CONCURRENT_UPLOADS,
                (completed, total) => {
                    setUploadProgress({ current: completed, total });
                }
            );

            // 4. 성공 경로를 기존 콤마 구분 문자열에 병합 및 실패 건 안내
            const successfulPaths = results.filter(r => r && !r.error);
            if (successfulPaths.length > 0) {
                setFormData(prev => {
                    const currentPaths = prev[field] ? prev[field].split(',').filter(Boolean) : [];
                    const newPaths = [...currentPaths, ...successfulPaths];
                    return { ...prev, [field]: newPaths.join(',') };
                });
                toast.success(`${successfulPaths.length}개의 사진이 최적화 업로드되었습니다.`);
            }
            const failCount = results.filter(r => !r || r.error).length;
            if (failCount > 0) {
                toast.warn(`${failCount}개 사진 업로드 실패 (재시도해 주세요)`);
            }
        } catch (error) {
            toast.error("업로드 중 오류가 발생했습니다.");
        } finally {
            // 5. 업로드 상태 해제 및 input value 초기화
            setIsUploading(false);
            setUploadProgress(null);
            e.target.value = '';
        }
    };

    const removeImage = (field, index) => {
        setFormData(prev => {
            const paths = prev[field].split(',');
            paths.splice(index, 1);
            return { ...prev, [field]: paths.join(',') };
        });
    };

    const handleAuditDelete = async () => {
        if (!audit || !audit.id) return;

        if (window.confirm("정말 이 생산감리 내역을 삭제하시겠습니까? 삭제된 데이터는 휴지통에서 확인 가능합니다.")) {
            try {
                await deleteProductionAudit(audit.id);
                toast.success("생산감리 내역이 삭제되었습니다.");
                onSaveSuccess();
                onClose();
            } catch (error) {
                toast.error("삭제 중 오류가 발생했습니다.");
            }
        }
    };

    /**
     * 생산감리 저장(신규/수정/공개설정 단독 토글) 핸들러
     */
    const handleSave = async () => {
        // 1. 확인 모달 닫기 및 품목코드 필수 검증
        setIsConfirmOpen(false);
        if (!formData.itemCode) {
            toast.error("품목을 선택해주세요.");
            return;
        }

        // 2. 사용자 역할(제조사/품질)에 따른 다음 진행 상태 결정
        let nextStatus = formData.status;
        if (isManufacturer) {
            nextStatus = 'SUBMITTED';
        } else if (isQualityUser) {
            // 이미 승인된 건의 상세 수정이 아니면 '승인됨'으로 강제
            if (formData.status !== 'APPROVED') {
                nextStatus = 'APPROVED';
            }
        }

        // 3. 수치 필드(중량/파레트 높이) 파싱 및 저장 페이로드 구성
        const parsedNetWeight = formData.containerNetWeight !== '' && formData.containerNetWeight !== null
            ? Number(formData.containerNetWeight) : null;
        const parsedPalletHeight = formData.palletTotalHeightMm !== '' && formData.palletTotalHeightMm !== null
            ? Number(formData.palletTotalHeightMm) : null;

        const dataToSave = {
            ...formData,
            loadImages: formData.palletImages || formData.loadImages || '',
            containerNetWeight: Number.isNaN(parsedNetWeight) ? null : parsedNetWeight,
            palletTotalHeightMm: Number.isNaN(parsedPalletHeight) ? null : parsedPalletHeight,
            status: nextStatus
        };

        try {
            // 4. 기존 감리 수정 vs 신규(공개설정 단독 vs 감리 레코드 생성) 분기 저장
            if (audit?.id) {
                await updateProductionAudit(audit.id, dataToSave);
                toast.success(isQualityUser ? "내역이 저장 및 승인되었습니다." : "내역이 제출되었습니다.");
            } else {
                // 신규(미진행) 상태에서 저장할 때의 로직 분기
                const hasImages = formData.containerImages || formData.boxImages || formData.inboxImages || formData.outboxImages || formData.palletImages || formData.loadImages;
                const hasData = hasImages || formData.productionDate || parsedNetWeight !== null || parsedPalletHeight !== null;

                if (!hasData) {
                    // 사진이나 생산일자가 없는 경우 단순히 제조사 공개 여부만 업데이트
                    await toggleProductDisclosure(formData.itemCode, formData.isDisclosed);
                    toast.success(`제조사 공개 설정이 [${formData.isDisclosed ? '공개' : '비공개'}]로 변경되었습니다.`);
                } else {
                    // 실질적인 감리 데이터가 있는 경우 감리 레코드 생성
                    await createProductionAudit(dataToSave);
                    toast.success(isQualityUser ? "신규 감리가 등록 및 승인되었습니다." : "신규 감리가 제출되었습니다.");
                }
            }
            // 5. 부모 목록 동기화 및 드로어 닫기
            onSaveSuccess();
            onClose();
        } catch (error) {
            toast.error("저장에 실패했습니다.");
        }
    };

    /**
     * 생산감리 승인/반려 상태 전환 핸들러
     */
    const handleStatusUpdate = async (newStatus) => {
        // 1. 반려 시 반려 사유 필수 검증
        if (newStatus === 'REJECTED' && !formData.rejectionReason) {
            toast.error("반려 사유를 입력해주세요.");
            return;
        }

        try {
            // 2. 상태 업데이트 API 호출 후 부모 목록 갱신 및 드로어 닫기
            await updateProductionAudit(audit.id, { ...formData, status: newStatus });
            toast.success(`상태가 [${newStatus}]로 업데이트되었습니다.`);
            onSaveSuccess();
            onClose();
        } catch (error) {
            toast.error("상태 업데이트 실패");
        }
    };

    // Email Feature Handlers
    const handleOpenEmailModal = async () => {
        if (!audit?.id && formData.status !== 'PENDING') {
            toast.error("생산감리 내역을 먼저 저장해주세요.");
            return;
        }
        if (!selectedTemplate) {
            toast.error("메일 양식을 먼저 등록/선택해주세요.");
            return;
        }

        try {
            const targetId = audit?.id || formData.itemCode;
            const res = await api.getProductionAuditEmailPreview(targetId);
            const { toEmail, subject, body } = res.data;

            // Load departments and pre-check '품질팀' and '영업팀'
            let loadedDeptEmails = {};
            const companyName = formData.manufacturerName;
            if (companyName) {
                try {
                    const deptRes = await api.getCompanyDepartmentsAndEmails(companyName);
                    loadedDeptEmails = deptRes.data || {};
                    setDeptEmails(loadedDeptEmails);
                } catch (deptErr) {
                    console.error("Failed to load departments", deptErr);
                }
            }

            const defaultDepts = [];
            let defaultEmails = [];
            Object.keys(loadedDeptEmails).forEach(dept => {
                const lower = dept.toLowerCase();
                if (lower.includes('품질') || lower.includes('qa') || lower.includes('qc') || lower.includes('영업') || lower.includes('sales')) {
                    defaultDepts.push(dept);
                    defaultEmails = [...defaultEmails, ...(loadedDeptEmails[dept] || []).map(e => e.trim())];
                }
            });
            if (defaultDepts.length === 0) {
                Object.keys(loadedDeptEmails).forEach(dept => {
                    defaultDepts.push(dept);
                    defaultEmails = [...defaultEmails, ...(loadedDeptEmails[dept] || []).map(e => e.trim())];
                });
            }

            const uniqueEmails = [...new Set(defaultEmails.filter(Boolean))];

            setSelectedDepts(defaultDepts);
            setEmailForm({
                toEmail: uniqueEmails.join(', '),
                subject: subject || '',
                body: body || ''
            });
            setInitialToEmail('');
            setEmailModalTab('preview');
            setIsEmailModalOpen(true);
        } catch (error) {
            toast.error("이메일 미리보기를 불러오는데 실패했습니다.");
        }
    };

    const handleDeptToggle = (deptName) => {
        const isSelected = selectedDepts.includes(deptName);
        const newSelectedDepts = isSelected
            ? selectedDepts.filter(d => d !== deptName)
            : [...selectedDepts, deptName];

        setSelectedDepts(newSelectedDepts);

        // Rebuild toEmail to ONLY include emails of checked departments
        const currentEmails = [];
        newSelectedDepts.forEach(d => {
            if (deptEmails[d]) {
                deptEmails[d].forEach(email => {
                    const trimmed = email.trim();
                    if (trimmed && !currentEmails.includes(trimmed)) {
                        currentEmails.push(trimmed);
                    }
                });
            }
        });

        setEmailForm(prev => ({
            ...prev,
            toEmail: currentEmails.join(', ')
        }));
    };

    /**
     * 메일 발송 모달 오픈 전 현재 감리 데이터 저장 후 제조사 메일 발송 핸들러
     */
    const handleSendEmail = async () => {
        // 1. 수신자 이메일 및 타 제조사 도메인 혼입 차단 검증
        if (!emailForm.toEmail.trim()) {
            toast.error("수신자 메일 주소를 입력해주세요.");
            return;
        }
        if (hasCrossVendorEmail) {
            toast.error("타 제조사 소속 이메일이 포함되어 있어 발송할 수 없습니다.");
            return;
        }

        // 2. 발송 중 상태 잠금
        setIsSendingEmail(true);
        try {
            // 3. 메일 발송 전 현재 감리 상태를 DB에 선저장 (기존 공개여부 유지로 중복 자동메일 방지)
            let savedAuditId = audit?.id;

            // 역할 및 상황에 따른 상태 결정
            let nextStatus = formData.status;
            if (isManufacturer) {
                nextStatus = 'SUBMITTED';
            } else if (isQualityUser) {
                // 이미 승인된 건의 상세 수정이 아니면 '승인됨'으로 강제
                if (formData.status !== 'APPROVED') {
                    nextStatus = 'APPROVED';
                }
            }

            // 중복 메일 전송 방지: update/create 단에서는 기존의 공개 여부 상태를 유지하여
            // false -> true 상태 변경에 의한 시스템 자동 이메일 알림 트리거를 차단합니다.
            const originalDisclosed = audit ? !!audit.isDisclosed : false;
            const dataToSave = { ...formData, status: nextStatus, isDisclosed: originalDisclosed };

            if (savedAuditId) {
                await updateProductionAudit(savedAuditId, dataToSave);
            } else {
                const hasImages = formData.containerImages || formData.boxImages || formData.loadImages;
                const hasData = hasImages || formData.productionDate;

                if (!hasData) {
                    await toggleProductDisclosure(formData.itemCode, originalDisclosed);
                } else {
                    const createRes = await createProductionAudit(dataToSave);
                    savedAuditId = createRes.data?.id;
                }
            }

            // 4. 생산감리 메일 발송 API 호출 및 Mock/실발송 결과 안내
            const targetId = savedAuditId || formData.itemCode;
            const res = await api.sendProductionAuditEmail(targetId, emailForm);

            // SMTP Mock mode warning
            if (res.data?.isMock || res.data?.message === "SMTP_NOT_CONFIGURED") {
                toast.info("💡 SMTP 서버 미설정으로 [Mock 모드]가 동작했습니다. mock_emails 폴더에 메일이 저장되었습니다.", { autoClose: 8000 });
            } else {
                toast.success("메일이 성공적으로 발송되었습니다.");
            }
            // 5. 모달 닫기 및 부모 목록 동기화
            setIsEmailModalOpen(false);
            if (onSaveSuccess) onSaveSuccess();
            onClose();
        } catch (error) {
            const errorMsg = error.response?.data?.message || "메일 발송에 실패했습니다. 시스템 설정을 확인하세요.";
            toast.error(`[자동 전송] 에러 발생: ${errorMsg}`);
        } finally {
            setIsSendingEmail(false);
        }
    };

    const isEditMode = !!audit;
    const isApproved = formData.status === 'APPROVED';
    const canEditForm = !isApproved || permissions.canEditApproved; // Not approved OR has special permission

    const renderChannelGuidanceBox = (field) => {
        const g = formData.channelGuidance;
        if (!g) return null;
        const chTitle = formData.channelName || formData.channelCode || '기본 사양';
        const rows = [];

        if (field === 'containerImages' && g.container) {
            const c = g.container;
            if (c.markingType) rows.push({ label: '착인 방식', value: c.markingType });
            if (c.markingLocation) rows.push({ label: '착인 위치', value: c.markingLocation });
            if (c.markingStandard) rows.push({ label: '착인 기준', value: c.markingStandard });
            if (c.lotAndExpiryFormat) rows.push({ label: 'LOT/사용기한 형식', value: c.lotAndExpiryFormat });
            if (c.weight) rows.push({ label: '순중량/표기중량', value: c.weight });
            if (c.capacity) rows.push({ label: '표기 용량', value: c.capacity });
        } else if (field === 'boxImages' && g.unitBox) {
            const u = g.unitBox;
            if (u.markingType) rows.push({ label: '단상자 착인 방식', value: u.markingType });
            if (u.markingLocation) rows.push({ label: '단상자 착인 위치', value: u.markingLocation });
            if (u.markingStandard) rows.push({ label: '단상자 착인 기준', value: u.markingStandard });
            if (u.lotAndExpiryFormat) rows.push({ label: 'LOT/사용기한 형식', value: u.lotAndExpiryFormat });
            if (u.dimensions) rows.push({ label: '단상자 규격', value: u.dimensions });
        } else if (field === 'inboxImages' && g.inbox) {
            const ib = g.inbox;
            if (ib.inboxQty) rows.push({ label: '인박스 입수량', value: `${ib.inboxQty}개` });
            if (ib.zipperBagSpec) rows.push({ label: '지퍼백/인박스 규격', value: ib.zipperBagSpec });
            if (ib.labelMarkingRule) rows.push({ label: '라벨 표기 기준', value: ib.labelMarkingRule });
            if (ib.dateFormat) rows.push({ label: '날짜 표기 양식', value: ib.dateFormat });
        } else if (field === 'outboxImages' && g.outbox) {
            const ob = g.outbox;
            rows.push({ label: '채널 스티커', value: ob.applyChannelSticker ? '단측면 부착 필수' : '미적용' });
            if (ob.channelStickerStandard) rows.push({ label: '스티커 부착 기준', value: ob.channelStickerStandard });
            if (ob.barcodeStickerStandard) rows.push({ label: '바코드/현품표 기준', value: ob.barcodeStickerStandard });
            if (ob.outboxLabelMarkingRule) rows.push({ label: '아웃박스 라벨 기준', value: ob.outboxLabelMarkingRule });
            if (ob.outboxDateFormat) rows.push({ label: '날짜 표기 양식', value: ob.outboxDateFormat });
            if (ob.outboxTotalQty) rows.push({ label: '아웃박스 총 입수량', value: `${ob.outboxTotalQty}개` });
            if (ob.oneOutboxWeight) rows.push({ label: '1 아웃박스 중량', value: `${ob.oneOutboxWeight}kg` });
        } else if (field === 'palletImages' && g.pallet) {
            const pl = g.pallet;
            rows.push({ label: '코너 각대 적용', value: pl.cornerPostUseYn === 'Y' ? '적용 (4모서리)' : '미적용' });
            if (pl.palletType) rows.push({ label: '팔레트 종류', value: pl.palletType });
            if (pl.palletHeightLimit) rows.push({ label: '최대 적재 높이', value: pl.palletHeightLimit });
            if (pl.palletLabelMarkingRule) rows.push({ label: '팔레트 현품표 기준', value: pl.palletLabelMarkingRule });
            if (pl.palletDateFormat) rows.push({ label: '날짜 표기 양식', value: pl.palletDateFormat });
            if (pl.palletPrecautions) rows.push({ label: '팔레트 주의사항', value: pl.palletPrecautions });
        }

        if (rows.length === 0 && !(field === 'outboxImages' && g.specialNotes)) return null;

        return (
            <div style={{
                marginBottom: '12px',
                padding: '10px 14px',
                backgroundColor: '#eff6ff',
                border: '1px solid #bfdbfe',
                borderRadius: '8px',
                fontSize: '12px',
                color: '#1e3a8a'
            }}>
                <div style={{ fontWeight: '800', marginBottom: '6px', display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <span>📋 [{chTitle}] 필수 확인 기준</span>
                </div>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '6px 12px' }}>
                    {rows.map((r, i) => (
                        <div key={i} style={{ lineHeight: 1.4 }}>
                            <span style={{ fontWeight: '700', color: '#1d4ed8' }}>{r.label}:</span>{' '}
                            <span style={{ color: '#0f172a' }}>{r.value}</span>
                        </div>
                    ))}
                </div>
                {field === 'outboxImages' && g.outbox?.channelStickerImageUrl && (
                    <div style={{ marginTop: '8px', display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <span style={{ fontSize: '11px', fontWeight: '700', color: '#1d4ed8' }}>스티커 예시 이미지:</span>
                        <img
                            src={getFileUrl(g.outbox.channelStickerImageUrl)}
                            alt="채널 스티커 예시"
                            title="클릭하여 크게 보기"
                            onClick={() => setPreviewModalFile({
                                url: getFileUrl(g.outbox.channelStickerImageUrl),
                                title: `[${chTitle}] 채널 스티커 예시 이미지`
                            })}
                            style={{ maxHeight: '56px', borderRadius: '4px', border: '1px solid #93c5fd', background: '#fff', cursor: 'pointer' }}
                        />
                        <span style={{ fontSize: '11px', color: '#3b82f6' }}>(클릭 시 확대)</span>
                    </div>
                )}
                {field === 'outboxImages' && g.specialNotes && (
                    <div style={{ marginTop: '6px', paddingTop: '6px', borderTop: '1px dashed #93c5fd', fontSize: '11px', color: '#1e40af' }}>
                        <strong>채널 특이사항:</strong> {g.specialNotes}
                    </div>
                )}
            </div>
        );
    };

    const renderImageSection = (category) => {
        const legacyInboxImages = String(formData[category.field] || '').trim();
        if (category.conditionalFlag && !formData[category.conditionalFlag] && !legacyInboxImages) {
            return null;
        }

        const { title, field, description, checklist, conditionalChecklistItem, measurementField } = category;
        const images = formData[field] ? formData[field].split(',').map(p => p.trim()).filter(Boolean) : [];
        const showConditionalItem = conditionalChecklistItem && !!formData[conditionalChecklistItem.flag];

        return (
            <div key={category.code} className="card" style={{ marginBottom: '20px', border: '1px solid #edf2f7' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px', flexWrap: 'wrap', gap: '8px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <h4 style={{ margin: 0, fontSize: '15px', color: '#2d3748', fontWeight: '800' }}>
                            {title} <span style={{ color: '#e53e3e', fontSize: '13px' }}>(필수)</span>
                        </h4>
                        <span style={{ fontSize: '11px', fontWeight: '700', padding: '2px 8px', borderRadius: '999px', background: images.length > 0 ? '#dcfce7' : '#f1f5f9', color: images.length > 0 ? '#166534' : '#64748b' }}>
                            첨부 {images.length}장
                        </span>
                        <span style={{ fontSize: '12px', fontWeight: 'normal', color: '#718096' }}>({description})</span>
                    </div>
                    {canEditForm && canRegister && (
                        <label
                            className="secondary"
                            style={{
                                padding: '6px 12px',
                                fontSize: '12px',
                                cursor: isUploading ? 'not-allowed' : 'pointer',
                                borderRadius: '6px',
                                border: '1px solid #cbd5e0',
                                background: isUploading ? '#f1f5f9' : '#fff',
                                opacity: isUploading ? 0.7 : 1,
                                display: 'inline-flex',
                                alignItems: 'center',
                                gap: '6px'
                            }}
                        >
                            {isUploading && uploadProgress ? (
                                <>⏳ 업로드 중... ({uploadProgress.current}/{uploadProgress.total})</>
                            ) : (
                                <>📸 사진 추가</>
                            )}
                            <input
                                type="file"
                                multiple
                                accept="image/*"
                                onChange={(e) => handleFileUpload(e, field)}
                                style={{ display: 'none' }}
                                disabled={isUploading}
                            />
                        </label>
                    )}
                </div>

                {renderChannelGuidanceBox(field)}

                {/* 세부 촬영 항목 체크리스트 배지 */}
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '12px' }}>
                    {checklist.map((item) => (
                        <span key={item} style={{
                            fontSize: '11.5px',
                            fontWeight: '600',
                            padding: '3px 9px',
                            borderRadius: '6px',
                            background: '#eff6ff',
                            color: '#1d4ed8',
                            border: '1px solid #bfdbfe'
                        }}>
                            ✓ {item}
                        </span>
                    ))}
                    {showConditionalItem && (
                        <span style={{
                            fontSize: '11.5px',
                            fontWeight: '800',
                            padding: '3px 9px',
                            borderRadius: '6px',
                            background: '#fef3c7',
                            color: '#b45309',
                            border: '1px solid #fcd34d'
                        }}>
                            ★ {conditionalChecklistItem.label}
                        </span>
                    )}
                </div>

                {/* 측정값 입력 필드 (용기 순중량 / 팔레트 총 높이) */}
                {measurementField && (
                    <div style={{ marginBottom: '12px', display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap', background: '#f8fafc', padding: '10px 14px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                        <label style={{ fontSize: '12.5px', fontWeight: '700', color: '#334155', minWidth: '170px' }}>
                            📏 {measurementField.label}
                        </label>
                        <input
                            type="number"
                            step="0.1"
                            value={formData[measurementField.key] ?? ''}
                            onChange={(e) => setFormData(prev => ({ ...prev, [measurementField.key]: e.target.value }))}
                            placeholder={measurementField.placeholder}
                            disabled={!canEditForm}
                            style={{ width: '160px', padding: '6px 10px', borderRadius: '6px', border: '1px solid #cbd5e1', fontSize: '13px', background: canEditForm ? '#fff' : '#f1f5f9' }}
                        />
                        <span style={{ fontSize: '12px', color: '#64748b', fontWeight: '600' }}>{measurementField.unit}</span>
                    </div>
                )}

                {canEditForm && (
                    <div style={{ marginBottom: '12px', padding: '10px 15px', background: '#fffaf0', border: '1px solid #feebc8', borderRadius: '10px', fontSize: '12px', color: '#c05621', display: 'flex', flexDirection: 'column', gap: '4px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <span>💡</span>
                            <b>{title} 촬영 가이드</b>
                        </div>
                        <ul style={{ margin: 0, paddingLeft: '25px' }}>
                            <li>{description}</li>
                            <li>사진 한 장당 최대 용량 <b>3MB</b> 이하 준수 (업로드 시 WebP 자동 최적화 적용)</li>
                        </ul>
                    </div>
                )}
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(120px, 1fr))', gap: '12px' }}>
                    {images.map((path, idx) => {
                        const resolvedUrl = getFileUrl(path);
                        const isBroken = !!brokenImages[path];
                        return (
                            <div key={idx} style={{ position: 'relative', aspectRatio: '1/1', borderRadius: '12px', overflow: 'hidden', border: '2px solid #f1f5f9', transition: 'transform 0.2s', cursor: isBroken ? 'default' : 'pointer', background: '#f8fafc' }} className="image-hover">
                                {isBroken ? (
                                    <div style={{ width: '100%', height: '100%', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', color: '#64748b', fontSize: '11px', textAlign: 'center', padding: '8px', boxSizing: 'border-box' }}>
                                        <span style={{ fontSize: '20px', marginBottom: '4px' }}>🖼️</span>
                                        <span style={{ fontWeight: '700' }}>이미지 파일 없음</span>
                                        <span style={{ fontSize: '10px', color: '#94a3b8', marginTop: '2px', wordBreak: 'break-all', overflow: 'hidden', maxHeight: '28px' }}>
                                            {fileNameOf(path)}
                                        </span>
                                    </div>
                                ) : (
                                    <img
                                        src={resolvedUrl}
                                        alt="audit"
                                        style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                                        onClick={() => setPreviewModalFile({ url: resolvedUrl, title: `${title} - 사진 #${idx + 1}` })}
                                        onError={() => setBrokenImages(prev => ({ ...prev, [path]: true }))}
                                    />
                                )}
                                {canEditForm && canRegister && (
                                    <button
                                        onClick={(e) => {
                                            e.stopPropagation();
                                            removeImage(field, idx);
                                        }}
                                        style={{ position: 'absolute', top: '6px', right: '6px', background: 'rgba(231, 76, 60, 0.9)', color: 'white', border: 'none', borderRadius: '50%', width: '22px', height: '22px', fontSize: '12px', cursor: 'pointer', display: 'flex', alignItems: 'center', justifyContent: 'center' }}
                                        title="사진 삭제"
                                    >
                                        ×
                                    </button>
                                )}
                            </div>
                        );
                    })}
                    {images.length === 0 && (
                        <div style={{ gridColumn: '1/-1', textAlign: 'center', padding: '30px', background: '#f8fafc', borderRadius: '12px', color: '#a0aec0', fontSize: '13px', border: '1px dashed #cbd5e0' }}>
                            등록된 사진이 없습니다.
                        </div>
                    )}
                </div>
            </div>
        );
    };

    return createPortal(
        <div className="drawer-overlay">
            <div className="drawer" onClick={(e) => e.stopPropagation()}>
                <div className="drawer-header">
                    <div style={{ display: 'flex', alignItems: 'center', gap: '15px' }}>
                        <h2 style={{ margin: 0, fontSize: isMobile ? '20px' : '22px' }}>
                            {isEditMode ? '📸 생산감리 상세 정보' : '✨ 신규 생산감리 등록'}
                        </h2>
                        {formData.itemCode && (
                            <span className="badge" style={{ background: '#e2e8f0', padding: '4px 12px', borderRadius: '20px', fontSize: '13px', fontWeight: 'bold', color: '#475569', border: '1px solid #cbd5e1' }}>
                                📑 {formData.itemCode}
                            </span>
                        )}
                        {formData.productName && (
                            <span style={{ fontSize: '14px', color: '#64748b', fontWeight: '500' }}>
                                {formData.productName}
                            </span>
                        )}
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                        {isEditMode && canApproveProdAudit && isProdAuditDocTypeActive && (
                            <button
                                type="button"
                                onClick={() => setIsApprovalModalOpen(true)}
                                className="outline"
                                style={{ padding: '6px 14px', borderColor: '#6366f1', color: '#4f46e5', fontWeight: 'bold', display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px', borderRadius: '6px' }}
                                title="이 생산감리 건을 전자결재로 상신합니다."
                            >
                                📝 전자결재 상신
                            </button>
                        )}
                        <button type="button" onClick={onClose} className="secondary close-button">
                            <span className="icon">×</span> 닫기
                        </button>
                    </div>
                </div>

                <div className="drawer-tabs-wrapper">
                    <div className="drawer-tabs">
                        <button
                            type="button"
                            className={`drawer-tab-btn ${activeTab === 'details' ? 'active' : ''}`}
                            onClick={() => setActiveTab('details')}
                        >
                            📋 상세 정보
                        </button>
                        {permissions.canViewHistory && isEditMode && (
                            <button
                                type="button"
                                className={`drawer-tab-btn ${activeTab === 'history' ? 'active' : ''}`}
                                onClick={() => setActiveTab('history')}
                            >
                                🕒 변경 이력
                            </button>
                        )}
                    </div>
                </div>

                <div className="drawer-body">
                    {activeTab === 'details' && (
                        <>
                            {/* Guidance Notice */}
                            <div className="card" style={{ marginBottom: '25px', background: '#eef2ff', borderColor: '#c7d2fe', display: 'flex', alignItems: 'center', gap: '15px', padding: '15px 20px', borderRadius: '12px' }}>
                                <span style={{ fontSize: '24px' }}>📢</span>
                                <div>
                                    <p style={{ margin: 0, fontWeight: '800', color: '#4338ca', fontSize: '14px' }}>업무 지침 안내</p>
                                    <p style={{ margin: 0, color: '#4f46e5', fontSize: '13px', lineHeight: '1.5' }}>발주 여부 및 포장사양서를 확인하신 후 해당 품목에 대해 제조사에 촬영 및 사진 등록을 요청하시기 바랍니다.</p>
                                </div>
                            </div>

                            {/* 알림 메일 즉시 발송 (Claim과 스타일 100% 동일화) */}
                            {!isManufacturerAccount && !getAccessProps('qualityPhotoAudit', 'SEND_MAIL').disabled && formData.isDisclosed && (
                                <div style={{
                                    display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap',
                                    padding: '20px', background: '#f8fafc', border: '1px solid #e2e8f0', borderRadius: '10px',
                                    marginBottom: '20px'
                                }}>
                                    <span style={{ fontWeight: 'bold', color: '#334155' }}>📧 알림 메일 즉시 발송</span>
                                    <select
                                        value={selectedTemplate}
                                        onChange={(e) => setSelectedTemplate(e.target.value)}
                                        style={{ padding: '8px', borderRadius: '6px', border: '1px solid #cbd5e1', minWidth: '200px' }}
                                    >
                                        {templates.length === 0 && <option value="">이용 가능한 양식 없음</option>}
                                        {templates.map(t => (
                                            <option key={t.templateCode} value={t.templateCode}>{t.templateName}</option>
                                        ))}
                                    </select>
                                    <button
                                        type="button"
                                        onClick={handleOpenEmailModal}
                                        disabled={isSendingEmail || !selectedTemplate || (!audit?.id && formData.status !== 'PENDING')}
                                        className="primary"
                                        style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 16px', fontWeight: 'bold' }}
                                    >
                                        {isSendingEmail ? (
                                            <><div className="spinner-ring" style={{ width: '14px', height: '14px', borderWidth: '2px' }}></div> 처리 중...</>
                                        ) : (
                                            <>메일 발송하기</>
                                        )}
                                    </button>
                                    <span style={{ fontSize: '12px', color: '#64748b' }}>* 버튼 클릭 시 해당 양식으로 메일 내용 미리보기가 표시됩니다.</span>
                                </div>
                            )}

                            {/* Status and Disclosure Toggle */}
                            <div style={{ marginBottom: '20px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '20px', flexWrap: 'wrap' }}>
                                <div style={{ display: 'flex', alignItems: 'center', gap: '15px' }}>
                                    {/* Removed old inline email box */}
                                </div>
                                <div style={{ display: 'flex', alignItems: 'center', gap: '20px' }}>
                                    {permissions.canManageDisclosure && (
                                        <label style={{ display: 'flex', alignItems: 'center', gap: '8px', cursor: 'pointer', background: '#f8fafc', padding: '8px 15px', borderRadius: '10px', border: '1px solid #e2e8f0' }}>
                                            <input
                                                type="checkbox"
                                                checked={formData.isDisclosed}
                                                onChange={(e) => setFormData({ ...formData, isDisclosed: e.target.checked })}
                                                style={{ width: '18px', height: '18px', cursor: 'pointer' }}
                                            />
                                            <span style={{ fontSize: '14px', fontWeight: '800', color: formData.isDisclosed ? '#38a169' : '#e53e3e' }}>
                                                제조사 공개 여부
                                            </span>
                                        </label>
                                    )}
                                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                                        <label style={{ fontSize: '13px', fontWeight: 'bold', color: '#718096' }}>진행상태:</label>
                                        <span className={`badge ${formData.status === 'APPROVED' ? 'success' : formData.status === 'REJECTED' ? 'secondary' : formData.status === 'PENDING' ? 'warning' : 'info'}`} style={{ padding: '8px 20px', fontSize: '14px', borderRadius: '8px', fontWeight: '800' }}>
                                            {formData.status === 'SUBMITTED' ? '제출됨' : formData.status === 'APPROVED' ? '승인됨' : formData.status === 'PENDING' ? '미진행' : '반려됨'}
                                        </span>
                                        {isApproved && permissions.canEditApproved && (
                                            <span style={{ fontSize: '12px', color: '#3182ce', fontWeight: 'bold' }}>(🛡️ 수정 권한 활성화됨)</span>
                                        )}
                                    </div>
                                </div>
                            </div>

                            <div className="card" style={{ marginBottom: '25px', padding: '20px', border: '1px solid #edf2f7' }}>
                                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px' }}>
                                    <div className="form-group" style={{ marginBottom: 0 }}>
                                        <label style={{ fontWeight: '700' }}>품목코드</label>
                                        <div style={{ display: 'flex', gap: '8px' }}>
                                            <input value={formData.itemCode} readOnly placeholder="품목 검색을 클릭하세요" style={{ background: '#f8fafc', fontWeight: '600' }} />
                                            {canEditForm && !isEditMode && (
                                                <button onClick={() => setIsSearchOpen(true)} className="outline" style={{ whiteSpace: 'nowrap', padding: '0 15px', height: '45px' }}>🔍 검색</button>
                                            )}
                                        </div>
                                    </div>
                                    <div className="form-group" style={{ marginBottom: 0 }}>
                                        <label style={{ fontWeight: '700' }}>제품명</label>
                                        <input value={formData.productName} readOnly style={{ background: '#f8fafc', fontWeight: '600' }} />
                                    </div>
                                    <div className="form-group" style={{ marginBottom: 0 }}>
                                        <label style={{ fontWeight: '700' }}>제조사</label>
                                        <input value={formData.manufacturerName} readOnly={!isQualityUser} onChange={(e) => setFormData({ ...formData, manufacturerName: e.target.value })} style={{ background: !isQualityUser ? '#f8fafc' : '#fff' }} />
                                    </div>
                                    <div className="form-group" style={{ marginBottom: 0 }}>
                                        <label style={{ fontWeight: '700' }}>생산일자</label>
                                        <input type="date" value={formData.productionDate} onChange={(e) => setFormData({ ...formData, productionDate: e.target.value })} disabled={!canEditForm} style={{ height: '45px' }} />
                                    </div>
                                </div>
                            </div>

                            <div style={{ display: 'grid', gridTemplateColumns: '1fr', gap: '5px' }}>
                                {PRODUCTION_AUDIT_CATEGORIES.map(category => renderImageSection(category))}
                            </div>

                            {/* Rejection Reason Section */}
                            {(isQualityUser || (formData.status === 'REJECTED' && formData.rejectionReason)) && (
                                <div className="card" style={{ marginTop: '20px', background: formData.status === 'REJECTED' ? '#fff5f5' : '#f8fafc', border: formData.status === 'REJECTED' ? '1px solid #feb2b2' : '1px solid #e2e8f0', padding: '20px' }}>
                                    <label style={{ fontWeight: '800', display: 'block', marginBottom: '12px', color: formData.status === 'REJECTED' ? '#c53030' : '#2d3748' }}>🚩 반려 사유 (품질팀 작성)</label>
                                    <textarea
                                        value={formData.rejectionReason}
                                        onChange={(e) => setFormData({ ...formData, rejectionReason: e.target.value })}
                                        placeholder="반려 시 사유를 입력해주세요."
                                        disabled={!isQualityUser || (isApproved && !permissions.canEditApproved)}
                                        style={{
                                            background: (!isQualityUser || (isApproved && !permissions.canEditApproved)) ? 'transparent' : '#fff',
                                            width: '100%',
                                            padding: '15px',
                                            resize: 'vertical',
                                            fontSize: '14px',
                                            lineHeight: '1.5',
                                            minHeight: '120px',
                                            borderRadius: '8px',
                                            border: (!isQualityUser || (isApproved && !permissions.canEditApproved)) ? 'none' : '1px solid #cbd5e0',
                                            boxSizing: 'border-box'
                                        }}
                                    />
                                </div>
                            )}
                        </>
                    )}

                    {activeTab === 'history' && (
                        <div className="tab-pane">
                            {history.length === 0 ? (
                                <div style={{ textAlign: 'center', padding: '40px', color: '#a0aec0', background: '#f8fafc', borderRadius: '12px' }}>
                                    <p style={{ fontSize: '18px', margin: 0 }}>📭 변경 이력이 없습니다.</p>
                                </div>
                            ) : (
                                Object.entries(
                                    history.reduce((acc, rec) => {
                                        const timeKey = rec.modifiedAt ? rec.modifiedAt.substring(0, 19).replace('T', ' ') : '알 수 없는 시간';
                                        const mName = rec.modifierName || rec.modifier || '시스템';
                                        const mId = rec.modifierUsername ? `(${rec.modifierUsername})` : '';
                                        const mComp = rec.modifierCompany ? ` [${rec.modifierCompany}]` : '';
                                        const groupKey = `${mName}${mId}${mComp} | ${timeKey}`;
                                        if (!acc[groupKey]) acc[groupKey] = [];
                                        acc[groupKey].push(rec);
                                        return acc;
                                    }, {})
                                ).map(([groupKey, records], idx) => (
                                    <div key={idx} className="card" style={{ background: '#fff', borderRadius: '12px', padding: '20px', border: '1px solid #e2e8f0', marginBottom: '15px' }}>
                                        <div style={{ color: '#2b6cb0', fontWeight: '800', fontSize: '14px', marginBottom: '15px', display: 'flex', alignItems: 'center', gap: '8px' }}>
                                            🕒 {groupKey}
                                        </div>
                                        <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                                            {records.map((rec, rIdx) => {
                                                const displayName = fieldTranslations[rec.fieldName] || rec.fieldName;
                                                const oldVal = formatHistoryValue(rec.oldValue, rec.fieldName);
                                                const newVal = formatHistoryValue(rec.newValue, rec.fieldName);

                                                return (
                                                    <div key={rec.id || rIdx} style={{ fontSize: '13px', paddingLeft: '15px', position: 'relative', borderLeft: '2px solid #e2e8f0', paddingBottom: '5px' }}>
                                                        <strong style={{ display: 'inline-block', minWidth: '140px', color: '#4a5568' }}>{displayName}</strong>
                                                        <span style={{ color: '#e53e3e', textDecoration: oldVal === '없음' ? 'none' : 'line-through', marginRight: '8px' }}>{oldVal}</span>
                                                        <span style={{ color: '#a0aec0', margin: '0 8px' }}>→</span>
                                                        <span style={{ color: '#38a169', fontWeight: '700' }}>{newVal}</span>
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    </div>
                                ))
                            )}
                        </div>
                    )}
                </div>

                <div className="drawer-footer">
                    <div className="footer-left">
                        <span>상태: <strong style={{ color: '#0f172a' }}>{formData.status === 'APPROVED' ? '✅ 승인됨' : formData.status === 'REJECTED' ? '🚫 반려됨' : '📝 작성/제출'}</strong></span>
                        {formData.createdAt && <span>📅 등록: <strong>{formData.createdAt.substring(0, 10)}</strong></span>}
                    </div>
                    <div className="footer-actions">
                        {audit && canDelete('qualityPhotoAudit') && (!isApproved || permissions.canEditApproved) && (
                            <button
                                onClick={handleAuditDelete}
                                className="outline"
                                style={{ padding: '8px 16px', color: '#c53030', borderColor: '#feb2b2', marginRight: 'auto' }}
                            >
                                🗑️ 삭제
                            </button>
                        )}
                        <button onClick={onClose} className="secondary" style={{ minWidth: '80px' }}>닫기</button>

                        {/* Manufacturer Save Button */}
                        {isManufacturer && (
                            <button
                                onClick={() => setIsConfirmOpen(true)}
                                className="primary"
                                style={{ minWidth: '120px', background: '#003366', color: '#fff', fontWeight: '800', opacity: (canRegister && canEditForm) ? 1 : 0.5, cursor: (canRegister && canEditForm) ? 'pointer' : 'not-allowed' }}
                                disabled={!canRegister || !canEditForm}
                            >
                                💾 저장/제출하기
                            </button>
                        )}

                        {/* Quality Team Actions */}
                        {isQualityUser && (
                            <>
                                {/* Case: Edit Approved Item (Only Save button) */}
                                {isEditMode && isApproved && permissions.canEditApproved ? (
                                    <button
                                        onClick={() => setIsConfirmOpen(true)}
                                        className="primary"
                                        style={{ minWidth: '120px', background: '#003366', color: '#fff', fontWeight: '800' }}
                                    >
                                        💾 내역 저장 (승인됨)
                                    </button>
                                ) : (
                                    /* Case: Normal Edit/Create */
                                    <>
                                        <button
                                            onClick={() => setIsConfirmOpen(true)}
                                            className="outline"
                                            style={{ padding: '8px 16px', borderColor: '#cbd5e1', color: '#334155', opacity: canEditForm ? 1 : 0.5, cursor: canEditForm ? 'pointer' : 'not-allowed' }}
                                            disabled={!canEditForm}
                                        >
                                            💾 내역 저장
                                        </button>
                                        {isEditMode && formData.status === 'SUBMITTED' && (
                                            <>
                                                <button
                                                    onClick={() => handleStatusUpdate('REJECTED')}
                                                    className="outline"
                                                    style={{ borderColor: '#ef4444', color: '#ef4444', padding: '8px 16px', opacity: canRegister ? 1 : 0.5, cursor: canRegister ? 'pointer' : 'not-allowed' }}
                                                    disabled={!canRegister}
                                                >
                                                    🚫 반려 처리
                                                </button>
                                                <button
                                                    onClick={() => handleStatusUpdate('APPROVED')}
                                                    className="primary"
                                                    style={{ minWidth: '100px', background: '#16a34a', color: '#fff', fontWeight: '800', opacity: canRegister ? 1 : 0.5, cursor: canRegister ? 'pointer' : 'not-allowed' }}
                                                    disabled={!canRegister}
                                                >
                                                    ✅ 최종 승인
                                                </button>
                                            </>
                                        )}
                                    </>
                                )}
                            </>
                        )}
                    </div>
                </div>
            </div>

            {/* Common File / Photo Preview Modal */}
            <CommonFilePreviewModal
                isOpen={!!previewModalFile}
                file={previewModalFile}
                title={previewModalFile?.title || '생산감리 사진 미리보기'}
                onClose={() => setPreviewModalFile(null)}
            />

            {isSearchOpen && <ProductSearchPopup onClose={() => setIsSearchOpen(false)} onSelect={handleProductSelect} />}

            <SaveConfirmModal
                isOpen={isConfirmOpen}
                onClose={() => setIsConfirmOpen(false)}
                onConfirm={handleSave}
            />

            {isApprovalModalOpen && (
                <ApprovalSubmitModal
                    isOpen={isApprovalModalOpen}
                    onClose={() => setIsApprovalModalOpen(false)}
                    initialDocTypeCode="PROD_AUDIT"
                    initialSourceRecordId={audit?.id}
                    initialReferenceType="PRODUCTION_AUDIT"
                    initialReferenceId={audit?.id}
                    initialTitle={`[생산감리] ${formData.productName || formData.itemCode || '품목'} 감리 품의`}
                    initialContent={[
                        '■ 1. 생산감리 기본 정보',
                        '--------------------------------------------------------------------------------',
                        `• 품 목 명 : [${formData.itemCode || '-'}] ${formData.productName || '-'}`,
                        `• 제 조 사 : ${formData.manufacturerName || '-'}`,
                        `• 생산일자 : ${formData.productionDate || '-'} | 판정상태: ${formData.status || '-'}`,
                        `• 감리담당 : ${user?.name || '품질관리팀'}`,
                        '',
                        '■ 2. 공정 및 품질 점검 현황 (사진 감리 첨부 현황)',
                        '--------------------------------------------------------------------------------',
                        `• 용기/외관 사진 : ${formData.containerImages ? '등록 완료' : '미등록'}`,
                        `• 단상자/포장 사진 : ${formData.boxImages ? '등록 완료' : '미등록'}`,
                        `• 팔레트/적재 사진 : ${formData.loadImages ? '등록 완료' : '미등록'}`,
                        `• 제조사 공개 여부 : ${formData.isDisclosed ? '공개' : '비공개'}`,
                        '',
                        '■ 3. 주요 지적사항 및 보완/반려 사유',
                        '--------------------------------------------------------------------------------',
                        formData.rejectionReason ? `[지적 사항]\n${formData.rejectionReason}` : '특이 지적사항 및 부적합 사항 없음.',
                        '',
                        '■ 4. 품질보증팀 종합 검토 의견',
                        '--------------------------------------------------------------------------------',
                        '생산 공정 전반이 표준 작업 지침서 및 품질 기준에 준하여 적합하게 수행되었음을 확인하여 품의를 상신합니다.'
                    ].join('\n')}
                    currentUser={user}
                    onSubmitted={() => {
                        setIsApprovalModalOpen(false);
                        toast.success("생산감리 전자결재 상신이 완료되었습니다.");
                        onSaveSuccess?.();
                        if (window.confirm("생산감리 전자결재가 정상 상신되었습니다.\n기안 문서함으로 이동하여 진행 상태를 확인하시겠습니까?")) {
                            window.__QMS_NAVIGATE__?.('approvalSubmitted');
                        }
                    }}
                />
            )}

            {/* Email Preview & Send Modal */}
            {isEmailModalOpen && (
                <div className="modal-overlay" style={{ zIndex: 10001 }}>
                    <div
                        className="modal-content"
                        style={{
                            width: isMobile ? '100vw' : 'min(1040px, 92vw)',
                            height: isMobile ? '100dvh' : '88vh',
                            maxWidth: 'none',
                            maxHeight: 'none',
                            borderRadius: isMobile ? 0 : '14px',
                            display: 'flex',
                            flexDirection: 'column',
                            padding: '0',
                            overflow: 'hidden',
                            background: 'rgba(255, 255, 255, 0.98)',
                            backdropFilter: 'blur(10px)',
                            border: '1px solid rgba(255,255,255,0.5)',
                            boxShadow: '0 25px 50px -12px rgba(0, 0, 0, 0.25)'
                        }}
                        onClick={e => e.stopPropagation()}
                    >

                        <div className="modal-header" style={{ flexShrink: 0, borderBottom: '1px solid #edf2f7', padding: '18px 25px', background: '#f8fafc' }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
                                <h3 style={{ margin: 0, fontSize: '18px', fontWeight: '800', color: '#1a202c', display: 'flex', alignItems: 'center', gap: '8px' }}>
                                    📧 생산감리 알림 메일 발송 미리보기
                                </h3>
                                <button onClick={() => !isSendingEmail && setIsEmailModalOpen(false)} style={{ background: 'none', border: 'none', fontSize: '24px', cursor: 'pointer', color: '#a0aec0' }}>
                                    ×
                                </button>
                            </div>
                        </div>

                        <div className="modal-body" style={{ flex: 1, minHeight: '280px', overflowY: 'auto', padding: '24px 25px 28px 25px' }}>

                            <div className="form-group" style={{ marginBottom: '20px' }}>
                                <label style={{ fontWeight: '800', color: '#1e293b', display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '8px' }}>
                                    <span style={{ color: '#3b82f6' }}>👤</span> 수신자 이메일
                                    {formData.manufacturerName && (
                                        <span style={{ fontSize: '12px', fontWeight: 600, color: '#0369a1', background: '#e0f2fe', padding: '2px 8px', borderRadius: '999px' }}>
                                            대상 제조사: {formData.manufacturerName}
                                        </span>
                                    )}
                                </label>
                                <ManufacturerRecipientAutocomplete
                                    manufacturerName={formData.manufacturerName || ''}
                                    value={emailForm.toEmail}
                                    onChange={(val) => setEmailForm(prev => ({ ...prev, toEmail: val }))}
                                    allowInternal={true}
                                    placeholder="담당자 이름 또는 이메일 입력 (해당 제조사 및 사내 담당자만 자동완성)"
                                    onCrossVendorChange={setHasCrossVendorEmail}
                                />
                                {!emailForm.toEmail && (
                                    <div style={{ color: '#e53e3e', fontSize: '12px', marginTop: '5px', fontWeight: '600' }}>⚠️ 수신자 이메일 주소가 없습니다. 담당자를 선택하거나 직접 입력해주세요.</div>
                                )}
                            </div>

                            {Object.keys(deptEmails).length > 0 && (
                                <div className="form-group" style={{ marginBottom: '20px', background: '#f1f5f9', padding: '15px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                                    <label style={{ fontWeight: '800', color: '#334155', fontSize: '13px', marginBottom: '10px', display: 'block' }}>👥 수신 대상 팀 선택 (자동 추가)</label>
                                    <div style={{ display: 'flex', flexDirection: 'row', flexWrap: 'wrap', gap: '10px', alignItems: 'center' }}>
                                        {Object.entries(deptEmails).map(([dept, emails]) => (
                                            <label key={dept} style={{ display: 'inline-flex', flexDirection: 'row', alignItems: 'center', gap: '6px', background: 'white', padding: '6px 12px', borderRadius: '20px', fontSize: '13px', border: '1px solid #cbd5e1', cursor: 'pointer', whiteSpace: 'nowrap' }}>
                                                <input
                                                    type="checkbox"
                                                    checked={selectedDepts.includes(dept)}
                                                    onChange={() => handleDeptToggle(dept)}
                                                />
                                                {dept} <span style={{ color: '#64748b', fontSize: '12px' }}>({emails.length})</span>
                                            </label>
                                        ))}
                                    </div>
                                </div>
                            )}

                            <div className="form-group" style={{ marginBottom: '20px' }}>
                                <label style={{ fontWeight: '800', color: '#1e293b', display: 'flex', alignItems: 'center', gap: '8px' }}>
                                    <span style={{ color: '#3b82f6' }}>📝</span> 메일 제목
                                </label>
                                <input
                                    type="text"
                                    value={emailForm.subject}
                                    onChange={(e) => setEmailForm({ ...emailForm, subject: e.target.value })}
                                    style={{ padding: '12px', border: '1px solid #cbd5e1', borderRadius: '8px', background: 'white', fontSize: '14px', width: '100%', boxSizing: 'border-box', fontWeight: '600' }}
                                />
                            </div>

                            <div className="form-group" style={{ marginBottom: '0' }}>
                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', marginBottom: '10px' }}>
                                    <label style={{ fontWeight: '800', color: '#1e293b', display: 'flex', alignItems: 'center', gap: '8px', margin: 0 }}>
                                        <span style={{ color: '#3b82f6' }}>✉️</span> 메일 본문
                                    </label>
                                    <div style={{ display: 'flex', background: '#e2e8f0', borderRadius: '6px', padding: '3px' }}>
                                        <button
                                            onClick={() => setEmailModalTab('preview')}
                                            style={{ padding: '5px 12px', fontSize: '12px', border: 'none', borderRadius: '4px', background: emailModalTab === 'preview' ? 'white' : 'transparent', color: emailModalTab === 'preview' ? '#1e293b' : '#64748b', fontWeight: emailModalTab === 'preview' ? 'bold' : 'normal', cursor: 'pointer', boxShadow: emailModalTab === 'preview' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none' }}
                                        >
                                            미리보기
                                        </button>
                                        <button
                                            onClick={() => setEmailModalTab('edit')}
                                            style={{ padding: '5px 12px', fontSize: '12px', border: 'none', borderRadius: '4px', background: emailModalTab === 'edit' ? 'white' : 'transparent', color: emailModalTab === 'edit' ? '#1e293b' : '#64748b', fontWeight: emailModalTab === 'edit' ? 'bold' : 'normal', cursor: 'pointer', boxShadow: emailModalTab === 'edit' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none' }}
                                        >
                                            직접 편집
                                        </button>
                                    </div>
                                </div>

                                {emailModalTab === 'preview' ? (
                                    <div
                                        className="email-preview-content"
                                        style={{
                                            padding: '20px 20px 24px 20px',
                                            border: '1px solid #cbd5e1',
                                            borderRadius: '8px',
                                            background: '#fff',
                                            minHeight: '300px',
                                            overflowX: 'auto',
                                            boxShadow: 'inset 0 2px 4px rgba(0,0,0,0.02)'
                                        }}
                                        dangerouslySetInnerHTML={{ __html: DOMPurify.sanitize(emailForm.body) }}
                                    />
                                ) : (
                                    <textarea
                                        value={emailForm.body}
                                        onChange={(e) => setEmailForm({ ...emailForm, body: e.target.value })}
                                        style={{
                                            padding: '15px',
                                            border: '1px solid #cbd5e1',
                                            borderRadius: '8px',
                                            background: '#1e293b',
                                            color: '#a5b4fc',
                                            fontSize: '13px',
                                            fontFamily: 'monospace',
                                            width: '100%',
                                            minHeight: '300px',
                                            boxSizing: 'border-box',
                                            resize: 'vertical'
                                        }}
                                    />
                                )}
                            </div>

                        </div>

                        <div className="modal-footer" style={{ flexShrink: 0, padding: '16px 25px', background: '#f8fafc', borderTop: '1px solid #e2e8f0', display: 'flex', justifyContent: 'flex-end', gap: '12px' }}>
                            <button
                                onClick={() => setIsEmailModalOpen(false)}
                                className="secondary"
                                style={{ padding: '10px 20px', background: 'white', color: '#475569', border: '1px solid #cbd5e1' }}
                                disabled={isSendingEmail}
                            >
                                취소
                            </button>
                            <button
                                onClick={handleSendEmail}
                                className="primary"
                                style={{
                                    padding: '10px 25px',
                                    background: hasCrossVendorEmail ? '#94a3b8' : 'linear-gradient(90deg, #3b82f6 0%, #2563eb 100%)',
                                    border: 'none',
                                    display: 'flex',
                                    alignItems: 'center',
                                    gap: '8px',
                                    opacity: (isSendingEmail || hasCrossVendorEmail) ? 0.7 : 1,
                                    cursor: (isSendingEmail || hasCrossVendorEmail) ? 'not-allowed' : 'pointer'
                                }}
                                disabled={isSendingEmail || hasCrossVendorEmail}
                            >
                                {isSendingEmail ? (
                                    <>
                                        <span className="spinner" style={{ width: '16px', height: '16px', border: '2px solid rgba(255,255,255,0.3)', borderTopColor: 'white', borderRadius: '50%', animation: 'spin 1s linear infinite' }}></span>
                                        발송 중...
                                    </>
                                ) : (
                                    <>🚀 확인 및 발송</>
                                )}
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </div>,
        document.body
    );
};

export default ProductionAuditDrawer;
