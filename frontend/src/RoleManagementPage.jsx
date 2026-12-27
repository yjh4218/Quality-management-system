/**
 * @fileoverview 시스템 역할(Role) 및 메뉴·기능 권한 관리 페이지 컴포넌트
 * @description AG-Grid 기반 역할 목록 조회, 메뉴별 접근/편집/삭제 권한 및 기능 권한(FUNCTIONAL_PERMISSIONS) 매트릭스 설정,
 * 대시보드 레이아웃 매핑, 역할 변경 이력 조회 모달을 제공합니다.
 * 스타일은 Tailwind 미사용 정책에 따라 인라인 스타일 및 공통 CSS를 사용합니다.
 * @api getRoles, createRole, updateRole, deleteRole, getDashboardLayouts
 * @related SaveConfirmModal, ModalPortal, usePermissions, MENU_REGISTRY
 */

import React, { useState, useEffect, useMemo } from 'react';
import { AgGridReact } from 'ag-grid-react';
import { getRoles, createRole, updateRole, deleteRole, getDashboardLayouts } from './api';
import * as api from './api';
import { toast } from 'react-toastify';
import SaveConfirmModal from './components/SaveConfirmModal';
import ModalPortal from './components/common/ModalPortal';
import { usePermissions } from './usePermissions';
import SearchActionButtons from './components/common/SearchActionButtons';

/**
 * 시스템 권한 관리 페이지
 * [디자인 표준화] 제품코드 마스터의 40px 여백 및 표준 헤더 레이아웃을 적용했습니다.
 * [UX 개선] 권한 목록을 Ag-Grid로 유지하되, 헤더와 버튼 배치를 시스템 표준에 맞춰 정렬했습니다.
 */

import { MENU_REGISTRY as MENU_OPTIONS } from './config/menuRegistry';
import { fetchDynamicScreens } from './api';


export const FUNCTIONAL_PERMISSIONS = [
    { key: 'VIEW_CHANGE_HISTORY', label: '📜 전 화면 변경이력 조회 권한', description: '제품, 입고검사, 클레임 등 모든 모달의 [변경이력] 탭 및 수정 내역을 조회할 수 있는 전용 권한입니다.' },
    { key: 'GRID_SYSTEM_LEGEND_VIEW', label: '👁️ 시스템 기본 서식 범례 조회 권한', description: '모든 페이지의 조건부 서식 설정 모달에서 [📌 시스템 기본 서식 범례] 섹션을 조회하고 적용할 수 있는 권한입니다. (미보유 시 섹션 숨김)' },
    { key: 'GRID_SYSTEM_LEGEND_MANAGE', label: '🎨 시스템 기본 서식 범례 수정/관리 권한', description: '모든 페이지의 조건부 서식 설정 모달에서 [📌 시스템 기본 서식 범례]의 라벨, 색상, 설명, 아이콘을 직접 수정하고 시스템 기본값으로 저장/초기화할 수 있는 관리 권한입니다.' },
    { key: 'AUDIT_DISCLOSE_MANAGE', label: '📸 사진감리 제조사 공개 제어', description: '생산감리 리스트에서 제조사 공개/비공개 여부를 설정할 수 있습니다.' },
    { key: 'PRODUCT_DISCLOSE_MANAGE', label: '📦 제품 마스터 제조사 공개 제어', description: '제품 상세에서 제조사 공개/비공개 여부를 설정할 수 있습니다.' },
    { key: 'DASHBOARD_QUALITY_VIEW', label: '📊 품질 대시보드 조회 권한', description: '품질 지표, 입고 현황, 체적 가안/확정 등 품질팀용 대시보드를 조회합니다.' },
    { key: 'DASHBOARD_SALES_VIEW', label: '📈 영업 대시보드 조회 권한', description: '신제품 현황, 체적 확정 내역 등 영업팀용 대시보드를 조회합니다.' },
    { key: 'PRODUCT_PACKAGING_VIEW', label: '📦 제품 포장재/사양서 조회 권한', description: '제품 마스터에서 포장재 정보 및 사양서 탭을 조회할 수 있는 권한입니다. 끄면 서버 응답에서도 빠집니다.' },
    { key: 'INGREDIENT_SAFETY_VIEW', label: '🧪 제품 화면 성분 검토', description: '제품 상세의 전성분 규제 스캔·주의성분 검토를 실행합니다.' },
    { key: 'MANUFACTURER_SCORECARD_VIEW', label: '💯 제조사 평가표 조회', description: '제조사 평가표(등급)를 조회합니다. 제조사 계정은 자사 평가표만 볼 수 있습니다.' },
    { key: 'PRODUCT_VENDOR_VIEW', label: '🏢 부자재 업체명 표시', description: '포장사양·BOM 화면과 엑셀/PDF 에 부자재 업체명을 표시합니다. 끄면 서버 응답에서도 빠집니다.' },
    { key: 'AUDIT_EDIT_APPROVED', label: '🛡️ 승인된 생산감리 수정 권한', description: '이미 [승인됨] 상태인 생산감리 항목을 예외적으로 수정할 수 있는 권한입니다.' },
    { key: 'ANNOUNCEMENT_ALL_VIEW', label: '📢 모든 전체공지 조회 권한', description: '특정 대상과 무관하게 시스템의 모든 전체공지를 조회할 수 있습니다.' },
    { key: 'APPROVAL_PROD_AUDIT_ENABLE', label: '🏭 생산감리 결재 연동 및 상신 권한', description: '생산감리 점검 항목에 대해 전자결재(PROD_AUDIT) 상신 버튼을 활성화하고 결재 시스템을 연동합니다.' },
    { key: 'APPROVAL_CLAIM_ENABLE', label: '💬 CX 클레임 결재 연동 및 상신 권한', description: 'CX 클레임 관리 항목에 대해 전자결재(CLAIM_REPORT) 상신 버튼을 활성화하고 결재 시스템을 연동합니다.' },
    { key: 'APPROVAL_MFG_AUDIT_ENABLE', label: '🔍 제조사 Audit 결재 연동 및 상신 권한', description: '제조사 Audit 관리 항목에 대해 전자결재(MFG_AUDIT) 상신 버튼을 활성화하고 결재 시스템을 연동합니다.' },
    { key: 'APPROVAL_MARKET_RELEASE_ENABLE', label: '🚀 시장출하 승인 결재 연동 및 상신 권한', description: '시장출하 판정 기록에 대해 전자결재(MARKET_RELEASE) 상신 버튼을 활성화하고 결재 시스템을 연동합니다.' }
];

// 조회·수정·삭제 밖의 동작 열
const EXTRA_ACTIONS = [
    { key: 'APPROVE', label: '승인' },
    { key: 'SEND_MAIL', label: '메일 발송' },
    { key: 'EXPORT', label: '내보내기' },
    { key: 'SIGN', label: '전자서명' }
];

// 제조사 역할에는 저장할 수 없는 권한 (서버도 거부)
// 제조사는 등록·수정·삭제를 할 수 없는 메뉴 / 조회까지 할 수 없는 메뉴
const MAKER_BLOCKED_MENUS = ['products', 'medicalDevices', 'bomMaster', 'bomCategories', 'brands', 'salesChannels', 'channelNoteConfig',
    'documentRequests', 'packagingTemplates', 'bugReports', 'menuManagement', 'screenPositionManagement'];
const MAKER_HIDDEN_MENUS = ['logs', 'trashBin', 'guideManagement', 'dashboardMgmt', 'mailTemplates', 'notificationSettings', 'ingredientCompliance'];
const MAKER_BLOCKED_ACTIONS = ['EDIT', 'DELETE', 'CREATE'];
const ADMIN_ONLY = <span style={{ fontSize: '11px', color: '#64748b', fontWeight: '800', whiteSpace: 'nowrap' }}>관리자 전용</span>;
const DISPLAY_ONLY = <span title="조회 칸은 메뉴를 보이거나 숨기기만 합니다. 자료 접근은 따로 막지 않습니다." style={{ fontSize: '11px', color: '#64748b', whiteSpace: 'nowrap' }}>메뉴 표시</span>;
const MAKER_BLOCKED_PERMS = ['PRODUCT_MASTER_MANAGE'];
const MAKER_BLOCKED = <span style={{ fontSize: '11px', color: '#b91c1c', fontWeight: '800', whiteSpace: 'nowrap' }}>제조사 불가</span>;

const FP_DEPENDENCIES = {
    'AUDIT_DISCLOSE_MANAGE': 'qualityPhotoAudit',
    'PRODUCT_DISCLOSE_MANAGE': 'products',
    'DASHBOARD_QUALITY_VIEW': 'dashboard',
    'DASHBOARD_SALES_VIEW': 'dashboard',
    'PRODUCT_PACKAGING_VIEW': 'products',
    'PRODUCT_VENDOR_VIEW': 'products',
    'INGREDIENT_SAFETY_VIEW': 'products',
    'AUDIT_EDIT_APPROVED': 'qualityPhotoAudit',
    'ANNOUNCEMENT_ALL_VIEW': 'announcements',
    'APPROVAL_PROD_AUDIT_ENABLE': 'qualityPhotoAudit',
    'APPROVAL_CLAIM_ENABLE': 'claims',
    'APPROVAL_MFG_AUDIT_ENABLE': 'manufacturerAudits',
    'APPROVAL_MARKET_RELEASE_ENABLE': 'releaseRecord'
};

/**
 * 시스템 권한 관리 페이지 컴포넌트
 * @param {Object} props
 * @param {Object} props.user - 현재 로그인한 사용자 정보
 * @returns {JSX.Element} 역할 목록 그리드, 권한 설정 모달 및 변경이력 모달 UI
 */
const RoleManagementPage = ({ user }) => {
    // 역할 관리 메뉴 편집/삭제 권한 및 그리드·모달·선택 역할 상태
    const { isAdmin } = usePermissions(user);
    // 역할 추가·수정·삭제는 시스템 관리자만 한다(자기 역할 권한 확대 방지). 서버도 같은 기준으로 막는다.
    const canEdit = isAdmin;
    // 직접 만든 화면은 화면마다 조회 칸 하나를 둔다. 기본 화면 두 개는 메뉴 목록에 이미 있다.
    const [screens, setScreens] = useState([]);
    useEffect(() => {
        fetchDynamicScreens().then(res => setScreens(res.data || [])).catch(() => setScreens([]));
    }, []);
    const menuOptions = useMemo(() => /** @type {any[]} */ ([...MENU_OPTIONS, ...screens
        .filter(s => !['SCR_NOTION_PRODUCT', 'SCR_DYNAMIC_CLAIM'].includes(s.screenCode))
        .map(s => ({ key: `dynScreen_${s.screenCode}`, label: s.screenName, category: '직접 만든 화면', path: `dynScreen_${s.screenCode}`, icon: '📋', actions: ['VIEW'] }))]), [screens]);
    const canDelete = isAdmin;
    const [rowData, setRowData] = useState([]);
    const [isModalOpen, setIsModalOpen] = useState(false);
    const [isEditMode, setIsEditMode] = useState(false);
    const [isConfirmOpen, setIsConfirmOpen] = useState(false);
    const [selectedRole, setSelectedRole] = useState({
        roleKey: '',
        displayName: '',
        description: '',
        allowedMenus: '{}',
        allowedPermissions: '[]',
        dashboardLayoutId: null,
        isSystemRole: false
    });
    const [isInitialSystemRole, setIsInitialSystemRole] = useState(false);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [isHistoryModalOpen, setIsHistoryModalOpen] = useState(false);
    const [historyLogs, setHistoryLogs] = useState([]);
    const [targetRoleName, setTargetRoleName] = useState('');

    const [layouts, setLayouts] = useState([]);

    useEffect(() => {
        fetchRoles();
        fetchLayouts();
    }, []);

    /**
     * 역할에 연결할 대시보드 레이아웃 목록을 조회합니다.
     */
    const fetchLayouts = async () => {
        try {
            const data = await getDashboardLayouts();
            setLayouts(data);
        } catch (err) {
            // Silently fail
        }
    };

    /**
     * 시스템 역할 목록을 서버에서 조회합니다.
     * @param {boolean} [forceRefresh=false] - 캐시 무시 강제 새로고침 여부
     * @returns {Promise<Array|undefined>} 조회된 역할 목록
     */
    const fetchRoles = async (forceRefresh = false) => {
        try {
            const response = await getRoles(forceRefresh);
            setRowData(response.data);
            return response.data;
        } catch (error) {
            toast.error("권한 목록을 불러오는데 실패했습니다.");
        }
    };

    /**
     * 역할 등록 또는 수정 모달을 엽니다.
     * @param {Object|null} [role=null] - 수정할 역할 객체 (null이면 신규 등록 모드)
     */
    const handleOpenModal = (role = null) => {
        if (role) {
            // 1. 수정 모드: 최신 rowData에서 대상 역할 조회 후 메뉴/기능 권한 JSON 문자열 보정
            const targetRole = rowData.find(r => r.id === role.id) || role;
            setSelectedRole({
                ...targetRole,
                allowedMenus: targetRole.allowedMenus || '{}',
                allowedPermissions: targetRole.allowedPermissions || '[]'
            });
            setIsInitialSystemRole(targetRole.isSystemRole);
            setIsEditMode(true);
        } else {
            // 2. 신규 등록 모드: dashboard VIEW 기본 권한으로 초기화
            setSelectedRole({
                roleKey: '',
                displayName: '',
                description: '',
                allowedMenus: JSON.stringify({ dashboard: ['VIEW'] }),
                allowedPermissions: '[]',
                isSystemRole: false
            });
            setIsInitialSystemRole(false);
            setIsEditMode(false);
        }
        setIsModalOpen(true);
    };

    const handleSaveTrigger = () => {
        if (!selectedRole.roleKey || !selectedRole.displayName) {
            toast.error("권한 코드와 표시명은 필수 입력 항목입니다.");
            return;
        }
        setIsConfirmOpen(true);
    };

    const handleSave = async () => {
        setIsConfirmOpen(false);
        try {
            if (isEditMode) {
                await updateRole(selectedRole.id, toSavable(selectedRole));
                toast.success("권한 정보가 수정되었습니다. (이미 로그인된 사용자는 재로그인 시 메뉴가 반영됩니다.)");
            } else {
                await createRole(toSavable(selectedRole));
                toast.success("새로운 시스템 권한이 생성되었습니다.");
            }
            setIsModalOpen(false);
            await fetchRoles(true);
        } catch (error) {
            const data = error.response?.data;
            toast.error((typeof data === 'string' ? data : data?.message) || "저장 중 오류가 발생했습니다.");
        }
    };

    const handleDelete = async (id, isSystemRole) => {
        if (isSystemRole) {
            toast.warning("보호된 시스템 계정 권한은 삭제가 불가능합니다.");
            return;
        }
        if (window.confirm("정말로 이 권한을 삭제하시겠습니까? 삭제 시 해당 권한을 가진 사용자들의 시스템 접근이 차단될 수 있습니다.")) {
            try {
                await deleteRole(id);
                toast.success("권한이 영구 삭제되었습니다.");
                fetchRoles();
            } catch (error) {
                toast.error("삭제 처리에 실패했습니다.");
            }
        }
    };

    const getParsedPermissions = (data, isArray = false) => {
        if (!data) return isArray ? [] : {};
        if (typeof data === 'object') return data;
        try {
            let parsed = JSON.parse(data);
            if (typeof parsed === 'string') {
                parsed = JSON.parse(parsed);
            }
            return parsed || (isArray ? [] : {});
        } catch (e) {
            return isArray ? [] : {};
        }
    };

    const isMakerRole = String(selectedRole?.roleKey || '').toUpperCase().includes('MANUFACTURER');
    const isMakerBlocked = (menuKey, key) => isMakerRole && (menuKey === null
        ? MAKER_BLOCKED_PERMS.includes(key)
        : MAKER_HIDDEN_MENUS.includes(menuKey) || menuKey.startsWith('dynScreen_') || (MAKER_BLOCKED_MENUS.includes(menuKey) && MAKER_BLOCKED_ACTIONS.includes(key)));

    // 제조사 역할에 이미 들어 있는 저장 불가 권한은 빼고 보낸다
    const toSavable = (role) => {
        if (!isMakerRole) return role;
        const menus = { ...getParsedPermissions(role.allowedMenus) };
        MAKER_HIDDEN_MENUS.forEach(k => delete menus[k]);
        MAKER_BLOCKED_MENUS.filter(k => menus[k]).forEach(k => {
            menus[k] = menus[k].filter(a => !MAKER_BLOCKED_ACTIONS.includes(a));
        });
        const perms = getParsedPermissions(role.allowedPermissions, true).filter(p => !MAKER_BLOCKED_PERMS.includes(p));
        return { ...role, allowedMenus: JSON.stringify(menus), allowedPermissions: JSON.stringify(perms) };
    };

    const togglePermission = (menuKey, action) => {
        if (selectedRole.isSystemRole && isInitialSystemRole && !isAdmin) return;

        setSelectedRole(prev => {
            const currentPermissions = { ...getParsedPermissions(prev.allowedMenus) };
            let menuActions = currentPermissions[menuKey] ? [...currentPermissions[menuKey]] : [];

            if (menuActions.includes(action)) {
                menuActions = menuActions.filter(a => a !== action);
            } else {
                menuActions = [...menuActions, action];
            }

            if (menuActions.length === 0) {
                delete currentPermissions[menuKey];
                const currentFuncPerms = getParsedPermissions(prev.allowedPermissions, true);
                const dependentFPKeys = Object.entries(FP_DEPENDENCIES)
                    .filter(([fpKey, depMenu]) => depMenu === menuKey)
                    .map(([fpKey]) => fpKey);

                const filteredFuncPerms = currentFuncPerms.filter(p => !dependentFPKeys.includes(p));
                return {
                    ...prev,
                    allowedMenus: JSON.stringify(currentPermissions),
                    allowedPermissions: JSON.stringify(filteredFuncPerms)
                };
            } else {
                currentPermissions[menuKey] = menuActions;
                return {
                    ...prev,
                    allowedMenus: JSON.stringify(currentPermissions)
                };
            }
        });
    };

    const handleBatchPermission = (category, action) => {
        if (selectedRole.isSystemRole && isInitialSystemRole && !isAdmin) return;

        const categoryMenus = menuOptions.filter(m => m.category === category && m.actions.includes(action));
        if (categoryMenus.length === 0) return;

        setSelectedRole(prev => {
            const currentPermissions = { ...getParsedPermissions(prev.allowedMenus) };
            const allChecked = categoryMenus.every(menu => (currentPermissions[menu.key] || []).includes(action));
            const shouldCheck = !allChecked;

            categoryMenus.forEach(menu => {
                const menuPermissions = [...(currentPermissions[menu.key] || [])];
                if (shouldCheck) {
                    if (!menuPermissions.includes(action)) {
                        currentPermissions[menu.key] = [...menuPermissions, action];
                    }
                } else {
                    currentPermissions[menu.key] = menuPermissions.filter(a => a !== action);
                    if (currentPermissions[menu.key].length === 0) {
                        delete currentPermissions[menu.key];
                    }
                }
            });

            return {
                ...prev,
                allowedMenus: JSON.stringify(currentPermissions)
            };
        });
    };

    const toggleFunctionalPermission = (permissionKey) => {
        if (selectedRole.isSystemRole && isInitialSystemRole && !isAdmin) return;

        const depMenu = FP_DEPENDENCIES[permissionKey];
        const alreadyOn = getParsedPermissions(selectedRole.allowedPermissions, true).includes(permissionKey);
        if (depMenu && !alreadyOn) {
            const currentMenus = getParsedPermissions(selectedRole.allowedMenus);
            if (!currentMenus[depMenu] || !currentMenus[depMenu].includes('VIEW')) {
                const menuLabel = menuOptions.find(m => m.key === depMenu)?.label || depMenu;
                toast.warn(`[${menuLabel}] 메뉴 조회 권한이 선행되어야 합니다.`);
                return;
            }
        }

        setSelectedRole(prev => {
            const currentFuncPerms = getParsedPermissions(prev.allowedPermissions, true);
            const updated = currentFuncPerms.includes(permissionKey)
                ? currentFuncPerms.filter(p => p !== permissionKey)
                : [...currentFuncPerms, permissionKey];

            return {
                ...prev,
                allowedPermissions: JSON.stringify(updated)
            };
        });
    };

    const handleViewHistory = async (role) => {
        try {
            const response = await api.getRoleLogs(role.id);
            setHistoryLogs(response.data);
            setTargetRoleName(role.displayName);
            setIsHistoryModalOpen(true);
        } catch (error) {
            toast.error("변경 이력을 불러오지 못했습니다.");
        }
    };

    const columnDefs = useMemo(() => [
        { field: "id", headerName: "ID", width: 80, pinned: 'left' },
        {
            field: "roleKey", headerName: "권한 코드 (Key)", filter: true, width: 220,
            cellStyle: (params) => params.data.isSystemRole ? { color: '#0056b3', fontWeight: 'bold' } : null
        },
        { field: "displayName", headerName: "표시명", filter: true, width: 200 },
        { field: "description", headerName: "설명", flex: 1, filter: true },
        {
            field: "isSystemRole",
            headerName: "보호 상태",
            width: 140,
            cellRenderer: (params) => (
                <span className={`badge ${params.value ? 'warning' : 'info'}`} style={{ fontSize: '11px', fontWeight: '800' }}>
                    {params.value ? "🛡️ SYSTEM" : "🔓 CUSTOM"}
                </span>
            )
        },
        {
            headerName: "관리 액션",
            width: 220,
            sortable: false,
            filter: false,
            cellRenderer: (params) => (
                <div className="actions" style={{ justifyContent: 'center', gap: '8px' }}>
                    <button
                        onClick={() => handleOpenModal(params.data)}
                        className="secondary"
                        style={{ padding: '6px 12px', fontSize: '12px', opacity: (canEdit || (params.data.isSystemRole && !isAdmin)) ? 1 : 0.5 }}
                        disabled={!canEdit && !(params.data.isSystemRole && !isAdmin)}
                    >
                        {(params.data.isSystemRole && !isAdmin) ? '조회' : '수정'}
                    </button>
                    {!params.data.isSystemRole && (
                        <button
                            onClick={() => handleDelete(params.data.id, params.data.isSystemRole)}
                            className="secondary"
                            style={{ padding: '6px 12px', fontSize: '12px', color: '#e53e3e', background: '#fff5f5', opacity: canDelete ? 1 : 0.5 }}
                            disabled={!canDelete}
                        >
                            삭제
                        </button>
                    )}
                    <button
                        onClick={() => handleViewHistory(params.data)}
                        className="secondary"
                        style={{ padding: '6px 12px', fontSize: '12px', background: '#f1f5f9', color: '#64748b' }}
                    >
                        ⌛ 이력
                    </button>
                </div>
            )
        }
    ], [canEdit, canDelete, isAdmin]);

    return (
        <div style={{ padding: '20px', height: '100%', width: '100%', minWidth: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden', backgroundColor: '#f1f5f9' }}>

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
                <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <div className="header-title">
                        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: 0, fontSize: '22px', fontWeight: '800', color: '#1e293b' }}>
                            🔐 시스템 권한 마스터 관리
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button
                            className="primary"
                            onClick={() => handleOpenModal()}
                            style={{
                                padding: '10px 24px',
                                borderRadius: '10px',
                                fontWeight: '800',
                                backgroundColor: '#2563eb',
                                color: '#fff',
                                border: 'none',
                                cursor: canEdit ? 'pointer' : 'not-allowed',
                                opacity: canEdit ? 1 : 0.5
                            }}
                            disabled={!canEdit}
                        >
                            ➕ 신규 권한 등록
                        </button>
                    </div>
                </div>

                {/* 2단계: 핵심 제어 (중단) */}
                <div style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    width: '100%',
                    alignItems: 'center',
                    gap: '12px',
                    flexWrap: 'wrap',
                    padding: '12px 0',
                    borderTop: '1px solid #f1f5f9',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div className="qms-action-bar" style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        <button
                            className="outline"
                            onClick={() => alert("권한 목록 엑셀 다운로드 기능 준비 중입니다.")}
                            style={{ fontSize: '13.5px', padding: '8px 16px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                        >
                            📊 결과 다운로드
                        </button>
                    </div>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        사용자 역할별 메뉴 접근 제어 및 기능적 권한을 중앙에서 정의합니다.
                    </div>
                </div>
            </div>

            {/* 검색 필터 그리드 */}
            <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(300px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                    <div>
                        <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔍 권한 검색</label>
                        <div style={{ position: 'relative' }}>
                            <input
                                type="text"
                                placeholder="권한 코드 또는 표시명 검색..."
                                value={quickFilterText}
                                onChange={(e) => setQuickFilterText(e.target.value)}
                                onKeyDown={(e) => e.key === 'Enter' && fetchRoles()}
                                style={{ width: '100%', padding: '10px 40px 10px 12px', border: '1px solid #d1d5db', borderRadius: '8px', fontSize: '14px' }}
                            />
                            <span style={{ position: 'absolute', right: '12px', top: '50%', transform: 'translateY(-50%)', color: '#94a3b8' }}>🔍</span>
                        </div>
                    </div>
                </div>
                <SearchActionButtons
                    onSearch={fetchRoles}
                    onReset={() => setQuickFilterText('')}
                />
            </div>

            {/* 데이터 카드 */}
            <div className="card" style={{ padding: '24px', borderRadius: '16px', flex: 1, minHeight: 0, minWidth: 0, width: '100%', overflow: 'hidden', display: 'flex', flexDirection: 'column', background: 'white', border: '1px solid #e2e8f0' }}>
                <div style={{ marginBottom: '15px', fontWeight: '800', fontSize: '14px', color: '#64748b' }}>
                    등록된 권한 수: <span style={{ color: '#2563eb' }}>{rowData.length}</span> 건
                </div>
                <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', minWidth: 0, minHeight: 0, overflow: 'hidden' }}>
                    <AgGridReact
                        theme="legacy"
                        rowHeight={54}
                        rowData={rowData}
                        getRowId={(params) => String(params.data?.id || params.data?.roleKey)}
                        columnDefs={columnDefs}
                        pagination={true}
                        paginationPageSize={50}
                        quickFilterText={quickFilterText}
                        animateRows={true}
                        onRowDoubleClicked={(e) => {
                            if (e?.data) handleOpenModal(e.data);
                        }}
                    />
                </div>
            </div>

            {isModalOpen && (
                <ModalPortal>
                <div className="drawer-overlay" style={{ zIndex: 1300 }}>
                    <div
                        className="drawer"
                        onClick={e => e.stopPropagation()}
                        style={{
                            width: 'min(1320px, calc(100vw - 32px))',
                            maxWidth: 'min(1320px, calc(100vw - 32px))',
                            maxHeight: 'calc(100vh - 32px)',
                            borderRadius: '20px',
                            display: 'flex',
                            flexDirection: 'column',
                            overflow: 'hidden'
                        }}
                    >
                        <div className="drawer-header" style={{ padding: '18px 24px', flexShrink: 0 }}>
                            <h2 style={{ fontSize: '20px', fontWeight: '900', margin: 0 }}>
                                {isEditMode ? `🛠️ [${selectedRole.displayName}] 권한 설정` : '✨ 신규 권한 정의'}
                            </h2>
                            <button onClick={() => setIsModalOpen(false)} className="secondary close-button" style={{ borderRadius: '50%', width: '40px', height: '40px', padding: 0, fontSize: '18px' }}>✕</button>
                        </div>

                        <div className="drawer-body" style={{ padding: '20px 24px', background: '#f8fafc', flex: 1, overflowY: 'auto' }}>
                            <div style={{ display: 'grid', gridTemplateColumns: typeof window !== 'undefined' && window.innerWidth < 1024 ? '1fr' : 'minmax(280px, 340px) minmax(0, 1fr)', gap: '20px', alignItems: 'start' }}>
                                {/* Left Side: Role Identity */}
                                <div style={{ display: 'flex', flexDirection: 'column', gap: '25px' }}>
                                    <div className="card" style={{ padding: '30px', borderRadius: '24px', border: '1px solid #e2e8f0' }}>
                                        <h3 style={{ fontSize: '18px', fontWeight: '900', marginBottom: '25px', color: 'var(--primary-color)' }}>📌 기본 식별 정보</h3>
                                        <div className="form-group">
                                            <label>권한 식별 코드 (Key)</label>
                                            <input
                                                type="text"
                                                placeholder="예: QUALITY_ADMIN"
                                                value={selectedRole.roleKey}
                                                onChange={(e) => setSelectedRole({ ...selectedRole, roleKey: e.target.value })}
                                                disabled={isInitialSystemRole && isEditMode && !isAdmin}
                                                style={{ padding: '14px', borderRadius: '12px', fontWeight: '600' }}
                                            />
                                        </div>
                                        <div className="form-group">
                                            <label>사용자 노출 명칭</label>
                                            <input
                                                type="text"
                                                placeholder="예: 품질관리 시스템 관리자"
                                                value={selectedRole.displayName}
                                                onChange={(e) => setSelectedRole({ ...selectedRole, displayName: e.target.value })}
                                                disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)}
                                                style={{ padding: '14px', borderRadius: '12px', fontWeight: '600' }}
                                            />
                                        </div>
                                        <div className="form-group">
                                            <label style={{ color: '#e67e22' }}>🛡️ 시스템 계정 보호 여부</label>
                                            <div style={{ display: 'flex', gap: '20px', padding: '14px', background: '#fffaf0', borderRadius: '12px', border: '1px solid #feebc8' }}>
                                                <label style={{ display: 'flex', alignItems: 'center', gap: '10px', fontSize: '14px', fontWeight: '800', cursor: 'pointer' }}>
                                                    <input type="radio" checked={selectedRole.isSystemRole === true} onChange={() => setSelectedRole({ ...selectedRole, isSystemRole: true })} disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} /> 보호 활성
                                                </label>
                                                <label style={{ display: 'flex', alignItems: 'center', gap: '10px', fontSize: '14px', fontWeight: '800', cursor: 'pointer' }}>
                                                    <input type="radio" checked={selectedRole.isSystemRole === false} onChange={() => setSelectedRole({ ...selectedRole, isSystemRole: false })} disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} /> 미보호
                                                </label>
                                            </div>
                                        </div>
                                    </div>

                                    <div className="card" style={{ padding: '30px', borderRadius: '24px', border: '1px solid #e2e8f0', flex: 1 }}>
                                        <h3 style={{ fontSize: '18px', fontWeight: '900', marginBottom: '20px', color: '#64748b' }}>📝 권한 상세 설명</h3>
                                        <textarea
                                            rows="8"
                                            placeholder="해당 권한의 역할과 책임을 상세히 기술하세요."
                                            value={selectedRole.description}
                                            onChange={(e) => setSelectedRole({ ...selectedRole, description: e.target.value })}
                                            disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)}
                                            style={{ padding: '18px', borderRadius: '16px', resize: 'none', height: 'calc(100% - 50px)', fontWeight: '500', fontSize: '14px', lineHeight: '1.6' }}
                                        />
                                    </div>
                                </div>

                                {/* Right Side: Permissions Matrix */}
                                <div style={{ display: 'flex', flexDirection: 'column', gap: '20px', minWidth: 0 }}>
                                    <div className="card" style={{ padding: '20px', borderRadius: '18px', border: '1px solid #e2e8f0', minWidth: 0 }}>
                                        <h3 style={{ fontSize: '18px', fontWeight: '900', marginBottom: '20px', color: 'var(--primary-color)', borderBottom: '2px solid #f1f5f9', paddingBottom: '12px' }}>
                                            🧩 메뉴 접근 및 액션 권한 매트릭스
                                        </h3>
                                        <div style={{ overflowX: 'auto', WebkitOverflowScrolling: 'touch' }}>
                                            <table className="qms-table" style={{ fontSize: '14px' }}>
                                                <thead style={{ position: 'sticky', top: 0, zIndex: 10, background: 'white' }}>
                                                    <tr>
                                                        <th style={{ textAlign: 'left', padding: '15px 20px', background: '#f1f5f9', borderBottom: '2px solid #e2e8f0' }}>메뉴 경로</th>
                                                        <th style={{ width: '100px', background: '#f1f5f9', borderBottom: '2px solid #e2e8f0', textAlign: 'center' }}>조회(V)</th>
                                                        <th style={{ width: '100px', background: '#f1f5f9', borderBottom: '2px solid #e2e8f0', textAlign: 'center' }}>작성/편집</th>
                                                        <th style={{ width: '100px', background: '#f1f5f9', borderBottom: '2px solid #e2e8f0', textAlign: 'center' }}>삭제(D)</th>
                                                        {EXTRA_ACTIONS.map(a => (
                                                            <th key={a.key} style={{ width: '90px', background: '#f1f5f9', borderBottom: '2px solid #e2e8f0', textAlign: 'center' }}>{a.label}</th>
                                                        ))}
                                                    </tr>
                                                </thead>
                                                <tbody>
                                                    {(() => {
                                                        const currentAllowedMenus = getParsedPermissions(selectedRole.allowedMenus);
                                                        const categories = Array.from(new Set(menuOptions.map(m => m.category)));
                                                        return categories.map(cat => (
                                                            <React.Fragment key={cat}>
                                                                <tr style={{ background: '#eef2ff', borderTop: '2px solid #c7d2fe' }}>
                                                                    <td style={{ fontWeight: '900', color: 'var(--primary-color)', padding: '12px 20px', fontSize: '14px' }}>{cat}</td>
                                                                    <td style={{ textAlign: 'center', fontWeight: '700', fontSize: '11px', color: '#6366f1' }}>
                                                                        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '4px' }}>
                                                                            <span style={{ color: '#64748b', fontSize: '10px' }}>조회(V)</span>
                                                                            <button type="button" onClick={() => handleBatchPermission(cat, 'VIEW')} className="secondary" style={{ fontSize: '11px', padding: '3px 12px', fontWeight: '800', borderRadius: '6px' }}>ALL</button>
                                                                        </div>
                                                                    </td>
                                                                    <td style={{ textAlign: 'center', fontWeight: '700', fontSize: '11px', color: '#6366f1' }}>
                                                                        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '4px' }}>
                                                                            <span style={{ color: '#64748b', fontSize: '10px' }}>작성/편집</span>
                                                                            <button type="button" onClick={() => handleBatchPermission(cat, 'EDIT')} className="secondary" style={{ fontSize: '11px', padding: '3px 12px', fontWeight: '800', borderRadius: '6px' }}>ALL</button>
                                                                        </div>
                                                                    </td>
                                                                    <td style={{ textAlign: 'center', fontWeight: '700', fontSize: '11px', color: '#6366f1' }}>
                                                                        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '4px' }}>
                                                                            <span style={{ color: '#64748b', fontSize: '10px' }}>삭제(D)</span>
                                                                            <button type="button" onClick={() => handleBatchPermission(cat, 'DELETE')} className="secondary" style={{ fontSize: '11px', padding: '3px 12px', fontWeight: '800', borderRadius: '6px' }}>ALL</button>
                                                                        </div>
                                                                    </td>
                                                                    {EXTRA_ACTIONS.map(a => <td key={a.key} />)}
                                                                </tr>
                                                                {menuOptions.filter(m => m.category === cat).map(menu => {
                                                                    const permissions = currentAllowedMenus[menu.key] || [];
                                                                    return (
                                                                        <tr key={menu.key}>
                                                                            <td style={{ paddingLeft: '35px', color: permissions.length > 0 ? '#1e293b' : '#94a3b8', fontWeight: permissions.length > 0 ? '800' : '500', padding: '12px 20px 12px 35px' }}>
                                                                                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                                                                                    <span>{menu.icon || '📄'}</span>
                                                                                    <span>{menu.label}</span>
                                                                                    {menu.displayOnly && DISPLAY_ONLY}
                                                                                    <span style={{ fontSize: '11px', padding: '2px 8px', borderRadius: '6px', background: '#f1f5f9', color: '#64748b', fontFamily: 'monospace' }}>
                                                                                        /{menu.path}
                                                                                    </span>
                                                                                </div>
                                                                            </td>
                                                                            <td style={{ textAlign: 'center' }}>
                                                                                {isMakerBlocked(menu.key, 'VIEW') ? MAKER_BLOCKED : <input type="checkbox" style={{ width: '18px', height: '18px' }} checked={permissions.includes('VIEW')} onChange={() => togglePermission(menu.key, 'VIEW')} disabled={!menu.actions.includes('VIEW') || !canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} />}
                                                                            </td>
                                                                            <td style={{ textAlign: 'center' }}>
                                                                                {isMakerBlocked(menu.key, 'EDIT') ? MAKER_BLOCKED : menu.adminOnly?.includes('EDIT') ? ADMIN_ONLY : menu.actions.includes('EDIT') ? <input type="checkbox" style={{ width: '18px', height: '18px' }} checked={permissions.includes('EDIT')} onChange={() => togglePermission(menu.key, 'EDIT')} disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} /> : '-'}
                                                                            </td>
                                                                            <td style={{ textAlign: 'center' }}>
                                                                                {isMakerBlocked(menu.key, 'DELETE') ? MAKER_BLOCKED : menu.adminOnly?.includes('DELETE') ? ADMIN_ONLY : menu.actions.includes('DELETE') ? <input type="checkbox" style={{ width: '18px', height: '18px' }} checked={permissions.includes('DELETE')} onChange={() => togglePermission(menu.key, 'DELETE')} disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} /> : '-'}
                                                                            </td>
                                                                            {EXTRA_ACTIONS.map(a => (
                                                                                <td key={a.key} style={{ textAlign: 'center' }}>
                                                                                    {menu.actions.includes(a.key) && isMakerBlocked(menu.key, a.key) ? MAKER_BLOCKED : menu.actions.includes(a.key) ? <input type="checkbox" style={{ width: '18px', height: '18px' }} checked={permissions.includes(a.key)} onChange={() => togglePermission(menu.key, a.key)} disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} /> : '-'}
                                                                                </td>
                                                                            ))}
                                                                        </tr>
                                                                    );
                                                                })}
                                                            </React.Fragment>
                                                        ));
                                                    })()}
                                                </tbody>
                                            </table>
                                        </div>
                                    </div>

                                    <div className="card" style={{ padding: '35px', borderRadius: '24px', border: '1px solid #e2e8f0' }}>
                                        <h3 style={{ fontSize: '19px', fontWeight: '900', marginBottom: '25px', color: '#0d9488' }}>💎 고급 기능 액션 권한 (Functional)</h3>
                                        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(350px, 1fr))', gap: '15px' }}>
                                            {FUNCTIONAL_PERMISSIONS.map(fp => {
                                                const currentFuncPerms = getParsedPermissions(selectedRole.allowedPermissions, true);
                                                const isChecked = currentFuncPerms.includes(fp.key);
                                                return (
                                                    <div
                                                        key={fp.key}
                                                        onClick={() => canEdit && (!isInitialSystemRole || isAdmin) && !isMakerBlocked(null, fp.key) && toggleFunctionalPermission(fp.key)}
                                                        style={{
                                                            padding: '18px', borderRadius: '16px', border: '2px solid',
                                                            borderColor: isChecked ? '#0d9488' : '#f1f5f9',
                                                            background: isChecked ? '#f0fdfa' : '#ffffff',
                                                            cursor: 'pointer', transition: 'all 0.2s', display: 'flex', gap: '15px'
                                                        }}
                                                    >
                                                        <input type="checkbox" style={{ width: '18px', height: '18px', marginTop: '3px' }} checked={isChecked} readOnly disabled={!canEdit || (isInitialSystemRole && isEditMode && !isAdmin)} />
                                                        <div>
                                                            <div style={{ fontWeight: '900', fontSize: '15px', color: isChecked ? '#134e4a' : '#475569' }}>{fp.label}{fp.key === 'GRID_SYSTEM_LEGEND_VIEW' && <span style={{ marginLeft: '8px' }}>{DISPLAY_ONLY}</span>}{isMakerBlocked(null, fp.key) && <span style={{ marginLeft: '8px' }}>{MAKER_BLOCKED}</span>}</div>
                                                            <div style={{ fontSize: '12px', color: '#64748b', marginTop: '6px', lineHeight: '1.5' }}>{fp.description}</div>
                                                        </div>
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    </div>
                                </div>
                            </div>
                        </div>

                        <div className="drawer-footer" style={{ padding: '16px 24px', flexShrink: 0 }}>
                            <div className="footer-left">
                                <span>* 시스템 계정 보호 설정은 최고 관리자 권한이 필요합니다.</span>
                            </div>
                            <div className="footer-actions">
                                <button className="secondary" onClick={() => setIsModalOpen(false)} style={{ minWidth: '80px' }}>닫기</button>
                                <button className="primary" onClick={handleSaveTrigger} style={{ minWidth: '130px', background: '#003366', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 'bold', padding: '10px 20px' }} disabled={!canEdit}>💾 권한 설정 저장</button>
                            </div>
                        </div>
                    </div>
                </div>
                </ModalPortal>
            )}

            {/* History Modal */}
            {isHistoryModalOpen && (
                <ModalPortal>
                <div className="drawer-overlay" style={{ zIndex: 1300 }}>
                    <div className="drawer" style={{ width: 'min(1000px, calc(100vw - 32px))', maxWidth: 'min(1000px, calc(100vw - 32px))', maxHeight: 'calc(100vh - 32px)', borderRadius: '20px', display: 'flex', flexDirection: 'column', overflow: 'hidden' }} onClick={e => e.stopPropagation()}>
                        <div className="drawer-header" style={{ padding: '20px 30px' }}>
                            <h3 style={{ margin: 0, fontWeight: '900', fontSize: '20px' }}>⌛ [{targetRoleName}] 변경 히스토리 요약</h3>
                            <button onClick={() => setIsHistoryModalOpen(false)} className="secondary close-button">
                                <span className="icon">×</span> 닫기
                            </button>
                        </div>
                        <div className="drawer-body" style={{ padding: '30px', flex: 1, overflowY: 'auto' }}>
                            <table className="qms-table">
                                <thead style={{ position: 'sticky', top: 0, background: '#fff' }}>
                                    <tr>
                                        <th style={{ width: '200px' }}>변경 일시</th>
                                        <th style={{ width: '120px' }}>액션</th>
                                        <th style={{ width: '150px' }}>수정자</th>
                                        <th>변경 사항 요약</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {historyLogs.length === 0 ? (
                                        <tr><td colSpan="4" style={{ textAlign: 'center', padding: '80px', color: '#cbd5e0', fontSize: '16px' }}>변경 기록이 존재하지 않습니다.</td></tr>
                                    ) : (
                                        historyLogs.map(log => (
                                            <tr key={log.id}>
                                                <td style={{ fontSize: '13px', fontWeight: '600' }}>{new Date(log.modifiedAt).toLocaleString()}</td>
                                                <td><span className={`badge ${log.action === 'CREATE' ? 'success' : 'info'}`} style={{ fontSize: '11px', fontWeight: '900' }}>{log.action}</span></td>
                                                <td style={{ fontWeight: '800', color: '#1a202c' }}>{log.modifier}</td>
                                                <td style={{ fontSize: '14px', color: '#4a5568', lineHeight: '1.5' }}>{log.description}</td>
                                            </tr>
                                        ))
                                    )}
                                </tbody>
                            </table>
                        </div>
                        <div className="drawer-footer" style={{ padding: '16px 30px' }}>
                            <div className="footer-left">
                                <span>총 <strong>{historyLogs.length}</strong>건의 변경 이력</span>
                            </div>
                            <div className="footer-actions">
                                <button className="secondary" onClick={() => setIsHistoryModalOpen(false)} style={{ minWidth: '80px' }}>닫기</button>
                            </div>
                        </div>
                    </div>
                </div>
                </ModalPortal>
            )}

            <SaveConfirmModal
                isOpen={isConfirmOpen}
                onClose={() => setIsConfirmOpen(false)}
                onConfirm={handleSave}
            />
        </div>
    );
};

export default RoleManagementPage;
