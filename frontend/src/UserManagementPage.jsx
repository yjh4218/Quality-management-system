/**
 * @fileoverview [기능 정의] 사내·제조사 사용자 계정 승인, 상태/역할/비밀번호 관리, 부서 조직도 및 메일(SMTP/Resend) 설정을 통합 관리하는 관리자 페이지입니다.
 * @description
 * - 주요 역할: 사용자 목록 조회·가입 승인·계정 잠금 해제·활성/비활성 토글·비밀번호 초기화(`MANUAL`/`RANDOM_EMAIL`), 부서 관리 탭(`DepartmentManagementTab`), 메일 발송 설정 및 테스트 기능을 제공합니다.
 * - 날짜 범위 정책: 별도의 기간 필터 없이 전체 사용자 목록을 조회합니다 (기간없음).
 * - 권한: `usePermissions(currentUser)`의 `users` 편집 권한 및 `ROLE_ADMIN` 권한을 검사해 관리 작업과 설정 탭 접근을 제어합니다.
 * - 스타일링: Tailwind CSS 미사용 (index.css / MUI sx / 인라인 style 전용).
 * @api `getUsers`, `getRoles`, `approveUser`, `toggleUserStatus`, `updateUserRole`, `unlockUser`, `resetUserPassword`, `getSystemSettings`, `saveSystemSettings`, `testSendEmail`, `getManufacturers`, `adminResendVerification`, `adminVerifyEmailManual` (`/api/admin/users/**`, `/api/admin/roles`, `/api/system-settings/**`)
 * @related `DepartmentManagementTab`, `usePermissions`, `useGridTabRecovery`, `useGridStatePersistence`, `searchUtils`
 */
import React, { useState, useEffect, useMemo, useRef } from 'react';
import { AgGridReact } from 'ag-grid-react'; // React Grid Logic
import { getUsers, getRoles, approveUser, toggleUserStatus, updateUserRole, updateUserDepartment, unlockUser, resetUserPassword, getSystemSettings, saveSystemSettings, testSendEmail, getManufacturers, adminResendVerification, adminVerifyEmailManual } from './api';
import { usePermissions } from './usePermissions';
import { matchesAllTokens, matchesMultiFieldTokens } from './utils/searchUtils';
import DepartmentManagementTab from './DepartmentManagementTab';
import UserPermissionModal from './UserPermissionModal';
import useGridTabRecovery from './hooks/useGridTabRecovery';
import useGridStatePersistence from './hooks/useGridStatePersistence';
import SearchActionButtons from './components/common/SearchActionButtons';

/** 역할이 쉼표로 여러 개여도 정확히 ROLE_ADMIN 인 항목만 관리자로 본다. */
const hasAdminRole = (u) => !!u?.roles?.some(r => String(r.authority || r).split(',').some(x => x.trim() === 'ROLE_ADMIN'));

const UserManagementPage = ({ user: currentUser, navigationData, onNavigated, isActive = true }) => {
    // 그리드 참조 및 탭 복구/컬럼 상태 영속화 훅 초기화
    const gridRef = useRef(null);
    useGridTabRecovery(gridRef, isActive);
    const { saveColumnState } = useGridStatePersistence(gridRef, 'qms_grid_col_state_users');
    const { canEdit, canDelete } = usePermissions(currentUser);

    // 사용자 목록, 검색 조건, 시스템 권한 및 제조사 목록 상태
    const [rowData, setRowData] = useState([]);
    const [searchFields, setSearchFields] = useState({
        name: '',
        companyName: '',
        department: '',
        role: ''
    });
    const [roles, setRoles] = useState([]);
    const [manufacturers, setManufacturers] = useState([]);
    const [quickFilterText, setQuickFilterText] = useState('');
    const [showRoleGuide, setShowRoleGuide] = useState(false);

    // 활성 탭('users' | 'settings') 및 SMTP 메일 설정 상태
    const [activeTab, setActiveTab] = useState('users'); // 'users' or 'settings'
    const [settings, setSettings] = useState({
        SMTP_HOST: '',
        SMTP_PORT: '465',
        SMTP_USERNAME: '',
        SMTP_PASSWORD: '',
        SMTP_FROM_ADDRESS: ''
    });

    // 테스트 메일 발송 상태
    const [testEmailAddress, setTestEmailAddress] = useState(currentUser?.email || '');
    const [isTestingEmail, setIsTestingEmail] = useState(false);

    // 확인/알림 모달 및 비밀번호 초기화 모달 상태
    const [confirmModal, setConfirmModal] = useState({ isOpen: false, message: '', onConfirm: null });
    const [alertModal, setAlertModal] = useState({ isOpen: false, message: '' });
    const [resetModal, setResetModal] = useState({
        isOpen: false,
        targetUser: null,
        mode: 'MANUAL',
        newPassword: '',
        bypassPolicy: true,
        submitting: false
    });

    const showConfirm = React.useCallback((message, onConfirm) => {
        setConfirmModal({ isOpen: true, message, onConfirm });
    }, []);

    const showAlert = React.useCallback((message) => {
        setAlertModal({ isOpen: true, message });
    }, []);

    const fetchSettings = React.useCallback(async (force = true) => {
        try {
            const data = await getSystemSettings(force);
            if (data) {
                setSettings(prev => ({
                    ...prev,
                    ...data,
                    SMTP_HOST: data.SMTP_HOST || '',
                    SMTP_PORT: data.SMTP_PORT || '465',
                    SMTP_USERNAME: data.SMTP_USERNAME || '',
                    SMTP_PASSWORD: data.SMTP_PASSWORD || '',
                    SMTP_FROM_ADDRESS: data.SMTP_FROM_ADDRESS || ''
                }));
            }
        } catch (error) {
            showAlert("설정을 불러오는데 실패했습니다.");
        }
    }, [showAlert]);

    // [중요 FIX] 탭이 'settings'로 전환될 때마다 서버의 기존 저장 정보를 반드시 즉시 로드
    useEffect(() => {
        if (activeTab === 'settings') {
            fetchSettings(true);
        }
    }, [activeTab, fetchSettings]);

    // Fetch users & roles on mount
    const lastNavData = useRef(undefined);
    useEffect(() => {
        if (lastNavData.current === navigationData) return;
        lastNavData.current = navigationData;

        if (navigationData && navigationData.username) {
            setQuickFilterText(navigationData.username);
            if (onNavigated) onNavigated();
        }
        fetchUsers();
        fetchRoles();
        const loadMfrs = async () => {
            try {
                const res = await getManufacturers();
                setManufacturers(res.data || []);
            } catch (e) {
                console.error("Failed to load manufacturers", e);
            }
        };
        loadMfrs();
    }, [navigationData]);

    const companyOptions = useMemo(() => {
        const set = new Set();
        if (currentUser?.companyName) set.add(currentUser.companyName);
        manufacturers.forEach(m => {
            const name = m.name?.trim() || m.manufacturerName?.trim();
            if (name) set.add(name);
        });
        rowData.forEach(u => {
            if (u.companyName && u.companyName.trim()) set.add(u.companyName.trim());
        });
        return Array.from(set).sort();
    }, [currentUser, manufacturers, rowData]);

    const handleSaveSettings = async () => {
        try {
            await saveSystemSettings(settings);
            showAlert("메일 설정이 성공적으로 저장되었습니다.");
            await fetchSettings(true);
        } catch (error) {
            showAlert("설정 저장에 실패했습니다.");
        }
    };

    const handleTestEmail = async () => {
        if (!testEmailAddress || !testEmailAddress.includes('@')) {
            showAlert("유효한 수신 테스트 이메일 주소를 입력해 주세요.");
            return;
        }
        setIsTestingEmail(true);
        try {
            const res = await testSendEmail(testEmailAddress.trim());
            showAlert(res.data?.message || "테스트 메일이 성공적으로 발송되었습니다. 수신함을 확인해 주세요!");
        } catch (error) {
            const msg = error.response?.data?.message || error.message || "발송 실패";
            showAlert("테스트 메일 발송 실패: " + msg);
        } finally {
            setIsTestingEmail(false);
        }
    };

    const fillResendDefaults = () => {
        setSettings(prev => ({
            ...prev,
            SMTP_HOST: 'smtp.resend.com',
            SMTP_PORT: '465',
            SMTP_USERNAME: 'resend',
            SMTP_FROM_ADDRESS: prev.SMTP_FROM_ADDRESS || 'onboarding@resend.dev'
        }));
        showAlert("Resend 기본 연동 정보(호스트: smtp.resend.com, 포트: 465, 계정: resend)가 자동 입력되었습니다.\n[이메일 비밀번호] 칸에 Resend 대시보드에서 발급받으신 API Key(re_...)를 입력하고 저장해 주세요!");
    };

    const fillGmailDefaults = () => {
        setSettings(prev => ({
            ...prev,
            SMTP_HOST: 'smtp.gmail.com',
            SMTP_PORT: '587'
        }));
        showAlert("Gmail 기본 정보(호스트: smtp.gmail.com, 포트: 587)가 입력되었습니다.\n계정과 앱 비밀번호를 입력하고 저장해 주세요.");
    };

    const fetchRoles = async () => {
        try {
            const response = await getRoles();
            setRoles(response.data);
        } catch (error) {
            // Error handled silently or via Toast
        }
    };

    const fetchUsers = React.useCallback(async () => {
        try {
            const response = await getUsers(searchFields);
            setRowData(response.data);
        } catch (error) {
            showAlert("사용자 목록을 불러오지 못했습니다. 관리자 권한을 확인하세요.");
        }
    }, [searchFields, showAlert]);

    const filteredRowData = useMemo(() => {
        if (!quickFilterText) return rowData;
        return rowData.filter(item =>
            matchesMultiFieldTokens(
                [item.username, item.name, item.companyName, item.department, item.email, item.role],
                quickFilterText
            )
        );
    }, [rowData, quickFilterText]);

    /**
     * 사용자 가입 승인 처리 핸들러 (이메일 미인증 시 경고 문구 포함 확인창 표시)
     * @param {Object} targetUser - 승인 대상 사용자 객체
     */
    const handleApprove = React.useCallback(async (targetUser) => {
        // 1. 이메일 인증 여부에 따른 경고 문구 구성
        const emailWarn = !targetUser.emailVerified ? "\n⚠️ 주의: 이 사용자는 아직 이메일 인증을 완료하지 않았습니다." : "";
        // 2. 확인 모달 승인 시 가입 승인 API 호출 및 목록 갱신
        showConfirm(`[${targetUser.name || targetUser.username}] 사용자의 가입을 승인하시겠습니까?${emailWarn}\n(승인 시 가입 완료 안내 이메일이 발송됩니다)`, async () => {
            try {
                await approveUser(targetUser.id);
                showAlert("사용자가 승인되었습니다!");
                await fetchUsers(); // Refresh data
            } catch (error) {
                showAlert("승인 처리에 실패했습니다.");
            }
        });
    }, [fetchUsers, showConfirm, showAlert]);

    /**
     * 미인증 사용자에게 이메일 인증 링크를 재발송합니다.
     * @param {number} id - 사용자 ID
     * @param {string} name - 사용자 성명
     * @param {string} email - 수신 이메일 주소
     */
    const handleAdminResendEmail = React.useCallback(async (id, name, email) => {
        // 1. 재발송 확인 모달 표시
        showConfirm(`[${name}] (${email}) 사용자에게 이메일 인증 링크를 재발송하시겠습니까?`, async () => {
            try {
                // 2. 인증 메일 재발송 API 호출 및 목록 새로고침
                await adminResendVerification(id);
                showAlert("인증 이메일이 재발송되었습니다.");
                await fetchUsers();
            } catch (error) {
                showAlert("재발송 실패: " + (error.response?.data?.message || error.response?.data || error.message));
            }
        });
    }, [fetchUsers, showConfirm, showAlert]);

    /**
     * 사용자의 시스템 권한(Role)을 변경합니다.
     * @param {number} id - 사용자 ID
     * @param {string} newRole - 변경할 역할 키
     */
    const handleRoleChange = React.useCallback(async (id, newRole) => {
        // 1. 역할 키에 해당하는 표시명 조회
        const roleObj = roles.find(r => r.roleKey === newRole);
        const displayName = roleObj ? roleObj.displayName : newRole;

        // 2. 변경 확인 후 권한 업데이트 API 호출 및 목록 갱신
        const change = async (overrides) => {
            try {
                await updateUserRole(id, newRole, overrides);
                showAlert("권한이 업데이트되었습니다!");
                await fetchUsers(); // 데이터 새로고침
            } catch (error) {
                if (error.response?.status === 409 && !overrides) {
                    setOverrideChoice(() => change);
                } else {
                    showAlert("권한 변경에 실패했습니다.");
                }
            }
        };
        showConfirm(`권한을 ${displayName}로 변경하시겠습니까?`, () => change());
    }, [roles, fetchUsers, showConfirm, showAlert]);

    /**
     * 로그인 실패 누적 등으로 잠긴 계정의 잠금을 해제합니다.
     * @param {number} id - 사용자 ID
     */
    const handleUnlock = React.useCallback(async (id) => {
        // 1. 잠금 해제 확인 후 API 호출 및 목록 갱신
        showConfirm("이 계정의 잠금을 해제하시겠습니까?", async () => {
            try {
                await unlockUser(id);
                showAlert("계정 잠금이 해제되었습니다.");
                await fetchUsers();
            } catch (error) {
                showAlert("작업 실패");
            }
        });
    }, [fetchUsers, showConfirm, showAlert]);

    /**
     * 사용자 계정의 활성/비활성 상태를 토글합니다.
     * @param {number} id - 사용자 ID
     * @param {boolean} currentEnabled - 현재 활성 여부
     */
    const handleToggleStatus = React.useCallback(async (id, currentEnabled) => {
        // 1. 현재 상태에 따른 확인/완료 메시지 분기
        const confirmMsg = currentEnabled ? '정말로 계정을 비활성화 하시겠습니까?' : '정말로 계정을 활성화 하시겠습니까?';
        const successMsg = currentEnabled ? '계정이 비활성화 되었습니다.' : '계정이 활성화 되었습니다.';
        // 2. 확인 모달 승인 시 상태 토글 API 호출 및 목록 갱신
        showConfirm(confirmMsg, async () => {
            try {
                await toggleUserStatus(id);
                showAlert(successMsg);
                await fetchUsers(); // 목록 새로고침
            } catch (error) {
                const message = error.response?.data;
                showAlert(typeof message === 'string' ? message : "상태 변경 중 오류가 발생했습니다.");
            }
        });
    }, [fetchUsers, showConfirm, showAlert]);

    /**
     * 비밀번호 초기화 모달을 대상 사용자 정보로 초기화하여 엽니다.
     * @param {Object} targetUser - 비밀번호 초기화 대상 사용자 객체
     */
    const [permissionTarget, setPermissionTarget] = useState(null);
    const [overrideChoice, setOverrideChoice] = useState(null);

    const handleResetPassword = (targetUser) => {
        if (!targetUser) return;
        setResetModal({
            isOpen: true,
            targetUser,
            mode: 'MANUAL',
            newPassword: '',
            bypassPolicy: true,
            submitting: false
        });
    };

    /**
     * 비밀번호 초기화 폼 제출 시 수동 입력 또는 임시 비밀번호 이메일 발송을 처리합니다.
     * @param {React.FormEvent} e - 폼 제출 이벤트
     */
    const handleSubmitResetPassword = async (e) => {
        e.preventDefault();
        const { targetUser, mode, newPassword, bypassPolicy } = resetModal;
        if (!targetUser) return;
        // 1. 수동 설정 모드일 때 새 비밀번호 입력 여부 검증
        if (mode === 'MANUAL' && !newPassword.trim()) {
            showAlert('새 비밀번호를 입력해 주세요.');
            return;
        }
        // 2. 제출 중 상태 전환 및 비밀번호 초기화 API 호출
        setResetModal(prev => ({ ...prev, submitting: true }));
        try {
            const res = await resetUserPassword(targetUser.id, {
                mode,
                newPassword: mode === 'MANUAL' ? newPassword : null,
                bypassPolicy
            });
            // 3. 모달 닫기, 결과 안내 및 사용자 목록 갱신
            setResetModal(prev => ({ ...prev, isOpen: false, submitting: false }));
            showAlert(res?.data?.message || (mode === 'RANDOM_EMAIL' ? '임시 비밀번호를 생성하여 등록된 이메일로 발송했습니다.' : '비밀번호가 성공적으로 변경되었습니다.'));
            await fetchUsers();
        } catch (error) {
            const msg = error?.response?.data?.message || error?.response?.data || '비밀번호 초기화에 실패했습니다.';
            setResetModal(prev => ({ ...prev, submitting: false }));
            showAlert(typeof msg === 'string' ? msg : '비밀번호 초기화에 실패했습니다.');
        }
    };

    // Custom Cell Renderer for Actions
    const ActionsRenderer = (params) => {
        const user = params.data;
        if (!user) return null;

        const cannotEdit = !canEdit('users');
        const actionStyle = cannotEdit ? { opacity: 0.5, cursor: 'not-allowed' } : { cursor: 'pointer' };
        const isPendingApproval = !user.enabled && !user.lastLogin;
        const isDeactivated = !user.enabled && user.lastLogin;
        // 가입 승인·재활성화·권한 변경은 시스템 관리자만 한다.
        const notAdmin = !hasAdminRole(currentUser);

        return (
            <div style={{ display: 'flex', gap: '4px', alignItems: 'center', height: '100%', opacity: cannotEdit ? 0.7 : 1, flexWrap: 'nowrap' }}>
                {!notAdmin && (
                    <button type="button" onClick={(e) => { e.stopPropagation(); setPermissionTarget(user); }}
                        style={{ cursor: 'pointer', backgroundColor: '#475569', color: 'white', padding: '4px 7px', border: 'none', borderRadius: '4px', fontSize: '11px', fontWeight: '600', whiteSpace: 'nowrap', flexShrink: 0 }}>
                        권한
                    </button>
                )}
                {isPendingApproval ? (
                    <button
                        disabled={cannotEdit || notAdmin}
                        onClick={(e) => {
                            e.stopPropagation();
                            if (!cannotEdit) handleApprove(user);
                        }}
                        style={{ ...actionStyle, backgroundColor: '#0284c7', color: 'white', padding: '4px 7px', border: 'none', borderRadius: '4px', fontSize: '11px', fontWeight: '700', whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                        가입 승인
                    </button>
                ) : isDeactivated ? (
                    <button
                        disabled={cannotEdit || notAdmin}
                        onClick={(e) => {
                            e.stopPropagation();
                            if (!cannotEdit) handleToggleStatus(user.id, user.enabled);
                        }}
                        style={{ ...actionStyle, backgroundColor: '#10b981', color: 'white', padding: '4px 7px', border: 'none', borderRadius: '4px', fontSize: '11px', fontWeight: '600', whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                        재활성화
                    </button>
                ) : (
                    <button
                        onClick={(e) => {
                            e.stopPropagation();
                            if (!cannotEdit) handleToggleStatus(user.id, user.enabled);
                        }}
                        disabled={cannotEdit || user.username === 'admin'}
                        style={{
                            ...actionStyle,
                            backgroundColor: (cannotEdit || user.username === 'admin') ? '#ccc' : '#ef4444',
                            color: 'white',
                            padding: '4px 7px',
                            border: 'none',
                            borderRadius: '4px',
                            fontSize: '11px',
                            whiteSpace: 'nowrap',
                            flexShrink: 0
                        }}
                    >
                        비활성화
                    </button>
                )}
                {!user.emailVerified && (
                    <button
                        disabled={cannotEdit}
                        onClick={(e) => {
                            e.stopPropagation();
                            if (!cannotEdit) handleAdminResendEmail(user.id, user.name, user.email);
                        }}
                        title="이메일 인증 링크 재발송"
                        style={{ ...actionStyle, backgroundColor: '#ffffff', color: '#0284c7', border: '1px solid #bae6fd', padding: '3px 6px', borderRadius: '4px', fontSize: '11px', fontWeight: '600', whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                        인증재발송
                    </button>
                )}
                <select
                    disabled={cannotEdit || notAdmin || user.username === 'admin'}
                    value={user.role || 'ROLE_USER'}
                    onChange={(e) => {
                        e.stopPropagation();
                        if (!cannotEdit) handleRoleChange(user.id, e.target.value);
                    }}
                    style={{ padding: '4px', fontSize: '11px', maxWidth: '100px', flexShrink: 0, ...actionStyle }}
                >
                    {roles.map(r => (
                        <option key={r.roleKey} value={r.roleKey}>{r.displayName}</option>
                    ))}
                </select>
                {user.locked && (
                    <button
                        disabled={cannotEdit}
                        onClick={(e) => {
                            e.stopPropagation();
                            if (!cannotEdit) handleUnlock(user.id);
                        }}
                        style={{ ...actionStyle, backgroundColor: '#f59e0b', color: 'white', padding: '4px 7px', border: 'none', borderRadius: '4px', fontSize: '11px', whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                        잠금 해제
                    </button>
                )}
                <button
                    disabled={cannotEdit}
                    onClick={(e) => {
                        e.stopPropagation();
                        if (!cannotEdit) handleResetPassword(user);
                    }}
                    style={{ ...actionStyle, backgroundColor: '#3b82f6', color: 'white', padding: '4px 7px', border: 'none', borderRadius: '4px', fontSize: '11px', whiteSpace: 'nowrap', flexShrink: 0 }}
                >
                    비번 초기화
                </button>
            </div>
        );
    };

    // Column Definitions
    const colDefs = useMemo(() => [
        { field: "id", headerName: "ID", width: 65 },
        { field: "username", headerName: "아이디", filter: true, width: 140 },
        { field: "name", headerName: "성명", filter: true, width: 110 },
        { field: "companyName", headerName: "업체명", filter: true, width: 150 },
        {
            field: "department", headerName: "부서", width: 120,
            editable: () => !!hasAdminRole(currentUser),
            valueSetter: (p) => {
                const next = (p.newValue || '').trim();
                if (next === (p.data.department || '')) return false;
                const before = p.data.department;
                p.data.department = next;
                updateUserDepartment(p.data.id, next).catch(() => {
                    p.data.department = before;
                    p.api.refreshCells({ rowNodes: [p.node] });
                    showAlert('부서 변경에 실패했습니다.');
                });
                return true;
            }
        },
        { field: "email", headerName: "이메일", filter: true, width: 180 },
        {
            field: "role", headerName: "현재 권한", width: 150, valueFormatter: p => {
                const roleObj = roles.find(r => r.roleKey === p.value);
                return roleObj ? roleObj.displayName : p.value;
            }
        },
        { field: "emailVerified", headerName: "이메일인증", cellRenderer: (params) => params.value ? "✅ 완료" : "⏳ 미인증", width: 100 },
        { 
            field: "enabled", 
            headerName: "계정상태", 
            cellRenderer: (params) => params.value ? "✅ 활성" : (params.data?.lastLogin ? "⛔ 비활성" : "⏳ 승인대기"), 
            width: 105 
        },
        { field: "locked", headerName: "잠금상태", cellRenderer: (params) => params.value ? "🔒 잠김" : "🔓 정상", width: 95 },
        { field: "failedAttempts", headerName: "오류횟수", width: 85 },
        { 
            field: "createdAt", 
            headerName: "가입일시", 
            width: 140, 
            valueFormatter: p => p.value ? p.value.replace('T', ' ').substring(0, 16) : '-' 
        },
        {
            headerName: "관리 작업",
            cellRenderer: ActionsRenderer,
            width: 395,
            minWidth: 370,
            pinned: 'right',
            sortable: false,
            filter: false
        }
    ], [roles, currentUser, showAlert]);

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
                            👥 사용자 관리 및 승인
                        </h2>
                    </div>

                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
                        {activeTab === 'users' && (
                            <button
                                onClick={() => setShowRoleGuide(!showRoleGuide)}
                                className="outline"
                                style={{ padding: '8px 16px', fontWeight: '600', height: '40px', borderColor: '#cbd5e1' }}
                            >
                                {showRoleGuide ? '💡 권한 가이드라인 숨기기' : '💡 시스템 권한표 보기'}
                            </button>
                        )}
                        {activeTab === 'settings' && (
                            <button
                                className="primary"
                                onClick={handleSaveSettings}
                                style={{ backgroundColor: '#1e293b', padding: '10px 24px', fontWeight: 'bold', fontSize: '14px' }}
                            >
                                💾 설정 저장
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
                    gap: '12px',
                    flexWrap: 'wrap',
                    padding: '12px 0',
                    borderTop: '1px solid #f1f5f9',
                    borderBottom: '1px solid #f1f5f9'
                }}>
                    <div className="qms-action-bar" style={{ display: 'flex', gap: '12px', alignItems: 'center', flexWrap: 'wrap' }}>
                        {activeTab === 'users' && (
                            <button
                                className="outline"
                                onClick={() => alert("사용자 목록 엑셀 다운로드 기능 준비 중입니다.")}
                                style={{ fontSize: '13.5px', padding: '8px 16px', backgroundColor: '#fff', color: '#107c41', borderColor: '#107c41' }}
                            >
                                📊 결과 다운로드
                            </button>
                        )}
                        {hasAdminRole(currentUser) && (
                            <div style={{ display: 'flex', gap: '4px', backgroundColor: '#f1f5f9', padding: '4px', borderRadius: '8px' }}>
                                <button
                                    onClick={() => setActiveTab('users')}
                                    style={{
                                        padding: '6px 12px', fontSize: '12px', fontWeight: 'bold', borderRadius: '6px', border: 'none',
                                        backgroundColor: activeTab === 'users' ? '#fff' : 'transparent',
                                        color: activeTab === 'users' ? '#1e293b' : '#64748b',
                                        boxShadow: activeTab === 'users' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none',
                                        cursor: 'pointer'
                                    }}
                                >
                                    👥 사용자 목록
                                </button>
                                <button
                                    onClick={() => setActiveTab('departments')}
                                    style={{
                                        padding: '6px 12px', fontSize: '12px', fontWeight: 'bold', borderRadius: '6px', border: 'none',
                                        backgroundColor: activeTab === 'departments' ? '#fff' : 'transparent',
                                        color: activeTab === 'departments' ? '#1e293b' : '#64748b',
                                        boxShadow: activeTab === 'departments' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none',
                                        cursor: 'pointer'
                                    }}
                                >
                                    🏢 부서/역할 관리
                                </button>
                                <button
                                    onClick={() => setActiveTab('settings')}
                                    style={{
                                        padding: '6px 12px', fontSize: '12px', fontWeight: 'bold', borderRadius: '6px', border: 'none',
                                        backgroundColor: activeTab === 'settings' ? '#fff' : 'transparent',
                                        color: activeTab === 'settings' ? '#1e293b' : '#64748b',
                                        boxShadow: activeTab === 'settings' ? '0 1px 3px rgba(0,0,0,0.1)' : 'none',
                                        cursor: 'pointer'
                                    }}
                                >
                                    ⚙️ 메일 설정
                                </button>
                            </div>
                        )}
                    </div>
                    <div className="header-desc-desktop" style={{ color: '#64748b', fontSize: '13px' }}>
                        사용자 승인 및 권한을 관리합니다.
                    </div>
                </div>
            </div>

            {activeTab === 'users' && (
                <div style={{ flex: 1, display: 'flex', flexDirection: 'column', minHeight: 0, minWidth: 0, width: '100%', overflow: 'hidden' }}>
                    {showRoleGuide && (
                        <div style={{ marginBottom: '25px', padding: '20px', backgroundColor: '#fff', borderRadius: '12px', border: '1px solid #e2e8f0', boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.1)' }}>
                            <h3 style={{ fontSize: '16px', fontWeight: '800', color: '#1e293b', marginBottom: '15px', borderBottom: '1px solid #f1f5f9', paddingBottom: '10px' }}>🔐 시스템 계정별 권한 세부 가이드라인</h3>
                            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '13px' }}>
                                <thead>
                                    <tr style={{ backgroundColor: '#f8fafc', borderBottom: '2px solid #e2e8f0' }}>
                                        <th style={{ padding: '10px', textAlign: 'left', width: '20%', color: '#64748b' }}>접근 권한명 (Role)</th>
                                        <th style={{ padding: '10px', textAlign: 'left', width: '25%', color: '#64748b' }}>조회 가능 메뉴</th>
                                        <th style={{ padding: '10px', textAlign: 'left', width: '25%', color: '#64748b' }}>조회 차단 메뉴</th>
                                        <th style={{ padding: '10px', textAlign: 'left', color: '#64748b' }}>데이터 생성/수정/삭제 권한</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {roles.map(r => (
                                        <tr key={r.roleKey} style={{ borderBottom: '1px solid #f1f5f9' }}>
                                            <td style={{ padding: '10px' }}><strong>{r.displayName}</strong><br /><small style={{ color: '#94a3b8' }}>({r.roleKey})</small></td>
                                            <td style={{ padding: '10px', color: '#16a34a', fontWeight: 'bold' }}>
                                                {r.roleKey === 'ROLE_ADMIN' ? '전 메뉴 및 시스템 운영 메뉴' : '기본 업무 메뉴'}
                                            </td>
                                            <td style={{ padding: '10px', color: '#ef4444' }}>
                                                {r.roleKey === 'ROLE_ADMIN' ? '-' : '사용자 관리 등 일부 메뉴'}
                                            </td>
                                            <td style={{ padding: '10px', color: '#475569' }}>{r.description || '권한 상세 설명이 없습니다.'}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}

                    {/* 검색 필터 그리드 */}
                    <div className="card" style={{ marginBottom: '20px', padding: '20px', background: 'white', borderRadius: '12px', border: '1px solid #e2e8f0' }}>
                        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: '20px', alignItems: 'flex-end' }}>
                            <div>
                                <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>👤 성명</label>
                                <input
                                    type="text"
                                    placeholder="성명 검색"
                                    value={searchFields.name}
                                    onChange={(e) => setSearchFields({ ...searchFields, name: e.target.value })}
                                    onKeyDown={(e) => e.key === 'Enter' && fetchUsers()}
                                    style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                                />
                            </div>
                            <div>
                                <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🏢 업체명</label>
                                <select
                                    value={searchFields.companyName}
                                    onChange={(e) => setSearchFields({ ...searchFields, companyName: e.target.value })}
                                    style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff' }}
                                >
                                    <option value="">전체 업체 ({companyOptions.length}개 사)</option>
                                    {companyOptions.map(c => (
                                        <option key={c} value={c}>
                                            {c} {c === currentUser?.companyName ? '(소속/본사)' : '(제조원)'}
                                        </option>
                                    ))}
                                </select>
                            </div>
                            <div>
                                <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>📁 부서</label>
                                <input
                                    type="text"
                                    placeholder="부서 검색"
                                    value={searchFields.department}
                                    onChange={(e) => setSearchFields({ ...searchFields, department: e.target.value })}
                                    onKeyDown={(e) => e.key === 'Enter' && fetchUsers()}
                                    style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px' }}
                                />
                            </div>
                            <div>
                                <label style={{ fontSize: '12px', fontWeight: '800', color: '#475569', display: 'block', marginBottom: '6px' }}>🔐 권한 (Role)</label>
                                <select
                                    value={searchFields.role}
                                    onChange={(e) => setSearchFields({ ...searchFields, role: e.target.value })}
                                    style={{ width: '100%', padding: '8px', border: '1px solid #d1d5db', borderRadius: '6px', fontSize: '13px', backgroundColor: '#fff', height: '38px' }}
                                >
                                    <option value="">전체 권한 보기</option>
                                    {roles.map(r => (
                                        <option key={r.roleKey} value={r.roleKey}>{r.displayName} ({r.roleKey})</option>
                                    ))}
                                </select>
                            </div>
                        </div>
                        <SearchActionButtons
                            onSearch={fetchUsers}
                            onReset={() => setSearchFields({ name: '', companyName: '', department: '', role: '' })}
                        />
                    </div>

                    <div className="ag-theme-alpine" style={{ flex: 1, width: '100%', minWidth: 0, minHeight: 0, marginTop: '10px', overflow: 'hidden' }}>
                        <AgGridReact theme="legacy"
                            ref={gridRef}
                            onColumnResized={saveColumnState}
                            onColumnMoved={saveColumnState}
                            onSortChanged={saveColumnState}
                            rowHeight={54}
                            rowData={filteredRowData}
                            columnDefs={colDefs}
                            pagination={true}
                            paginationPageSize={100}
                            quickFilterText={quickFilterText}
                            onRowDoubleClicked={(e) => {
                                if (e?.data) {
                                    if (!e.data.enabled && !e.data.lastLogin && hasAdminRole(currentUser)) {
                                        handleApprove(e.data);
                                    } else {
                                        showAlert(`[${e.data.name}] 계정: ${e.data.username} | 소속: ${e.data.companyName || '-'} / ${e.data.department || '-'} | 권한: ${e.data.roleName || e.data.role}`);
                                    }
                                }
                            }}
                        />
                    </div>
                </div>)}

            {activeTab === 'settings' && (
                <div className="card" style={{ padding: '30px', maxWidth: '850px', margin: '0 auto', border: '1px solid #e2e8f0', borderRadius: '16px', boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.05)' }}>
                    <div style={{ marginBottom: '24px', padding: '18px 20px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', borderRadius: '12px' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                            <h4 style={{ margin: 0, color: '#166534', fontSize: '15px', fontWeight: 'bold', display: 'flex', alignItems: 'center', gap: '8px' }}>
                                📬 실제 메일 발송 서버 연동 설정 (Resend / SMTP)
                            </h4>
                            <div style={{ display: 'flex', gap: '8px' }}>
                                <button
                                    type="button"
                                    onClick={fillResendDefaults}
                                    style={{ padding: '5px 12px', fontSize: '12px', fontWeight: 'bold', backgroundColor: '#15803d', color: '#fff', border: 'none', borderRadius: '6px', cursor: 'pointer' }}
                                    title="Resend 기본 호스트, 포트, 계정을 원클릭으로 채웁니다."
                                >
                                    ⚡ Resend 기본값 자동 채우기
                                </button>
                                <button
                                    type="button"
                                    onClick={fillGmailDefaults}
                                    className="outline"
                                    style={{ padding: '5px 12px', fontSize: '12px', fontWeight: 'bold', backgroundColor: '#fff', color: '#475569', border: '1px solid #cbd5e1', borderRadius: '6px', cursor: 'pointer' }}
                                    title="Gmail 기본 설정을 채웁니다."
                                >
                                    📮 Gmail 기본값
                                </button>
                            </div>
                        </div>
                        <p style={{ margin: 0, fontSize: '13px', color: '#334155', lineHeight: '1.6' }}>
                            신규 사용자 가입 승인, 제조사 클레임 통보, 대책 회신 리마인드 등 시스템 전반의 실제 이메일 발송에 사용됩니다.<br />
                            <strong>💡 Resend 사용 가이드:</strong> Resend 계정 가입 후 발급받은 API Key(<code>re_...</code>)를 비밀번호 칸에 입력하고, 발신자 주소는 인증된 도메인(기본 테스트용: <code>onboarding@resend.dev</code>)으로 설정하시면 무료로 실제 메일이 정상 도착합니다.
                        </p>
                    </div>

                    <div style={{ display: 'grid', gap: '18px' }}>
                        <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '16px' }}>
                            <div className="form-group" style={{ marginBottom: 0 }}>
                                <label style={{ fontWeight: '700', fontSize: '13px', color: '#1e293b' }}>SMTP 서버 주소 (Host)</label>
                                <input
                                    type="text"
                                    value={settings.SMTP_HOST || ''}
                                    onChange={e => setSettings({ ...settings, SMTP_HOST: e.target.value })}
                                    placeholder="예: smtp.resend.com"
                                    style={{ width: '100%', padding: '10px 12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px' }}
                                />
                            </div>
                            <div className="form-group" style={{ marginBottom: 0 }}>
                                <label style={{ fontWeight: '700', fontSize: '13px', color: '#1e293b' }}>SMTP 포트 (Port)</label>
                                <input
                                    type="text"
                                    value={settings.SMTP_PORT || ''}
                                    onChange={e => setSettings({ ...settings, SMTP_PORT: e.target.value })}
                                    placeholder="465 (SSL) 또는 587 (TLS)"
                                    style={{ width: '100%', padding: '10px 12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px' }}
                                />
                            </div>
                        </div>

                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                            <div className="form-group" style={{ marginBottom: 0 }}>
                                <label style={{ fontWeight: '700', fontSize: '13px', color: '#1e293b' }}>이메일 계정 (Username)</label>
                                <input
                                    type="text"
                                    value={settings.SMTP_USERNAME || ''}
                                    onChange={e => setSettings({ ...settings, SMTP_USERNAME: e.target.value })}
                                    placeholder="Resend 사용 시 'resend' 입력"
                                    style={{ width: '100%', padding: '10px 12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px' }}
                                />
                                <small style={{ color: '#64748b', fontSize: '11px', marginTop: '4px', display: 'block' }}>
                                    * Resend SMTP의 계정 아이디는 고정값 <code>resend</code> 입니다.
                                </small>
                            </div>

                            <div className="form-group" style={{ marginBottom: 0 }}>
                                <label style={{ fontWeight: '700', fontSize: '13px', color: '#1e293b' }}>발신자 이메일 주소 (From Address)</label>
                                <input
                                    type="email"
                                    value={settings.SMTP_FROM_ADDRESS || ''}
                                    onChange={e => setSettings({ ...settings, SMTP_FROM_ADDRESS: e.target.value })}
                                    placeholder="예: onboarding@resend.dev 또는 회사 도메인"
                                    style={{ width: '100%', padding: '10px 12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px' }}
                                />
                                <small style={{ color: '#64748b', fontSize: '11px', marginTop: '4px', display: 'block' }}>
                                    * 메일 수신자에게 표시될 발신자 주소 (미입력 시 계정 주소 자동 사용)
                                </small>
                            </div>
                        </div>

                        <div className="form-group" style={{ marginBottom: 0 }}>
                            <label style={{ fontWeight: '700', fontSize: '13px', color: '#1e293b', display: 'flex', justifyContent: 'space-between' }}>
                                <span>이메일 비밀번호 / Resend API Key</span>
                                {settings.SMTP_PASSWORD === '********' && (
                                    <span style={{ fontSize: '11px', color: '#16a34a', fontWeight: 'bold' }}>
                                        🔒 기존 비밀번호 암호화 저장됨
                                    </span>
                                )}
                            </label>
                            <input
                                type="password"
                                value={settings.SMTP_PASSWORD || ''}
                                onChange={e => setSettings({ ...settings, SMTP_PASSWORD: e.target.value })}
                                placeholder={settings.SMTP_PASSWORD === '********' ? '기존 비밀번호가 안전하게 유지 중입니다 (변경 시에만 새 값 입력)' : 'Resend API Key(re_...) 또는 앱 비밀번호 입력'}
                                style={{ width: '100%', padding: '10px 12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px', backgroundColor: settings.SMTP_PASSWORD === '********' ? '#f8fafc' : '#fff' }}
                            />
                            <small style={{ color: '#64748b', fontSize: '11px', marginTop: '4px', display: 'block' }}>
                                ※ Resend 사용 시 <code>re_...</code> 형태의 API Key를 입력하세요. 서버에 안전하게 AES 암호화되어 보관됩니다.
                            </small>
                        </div>
                    </div>

                    <div style={{ marginTop: '24px', display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
                        <button 
                            className="primary" 
                            onClick={handleSaveSettings} 
                            style={{ padding: '12px 28px', fontSize: '14px', fontWeight: 'bold', borderRadius: '8px' }}
                        >
                            💾 메일 설정 저장하기
                        </button>
                    </div>

                    {/* 실시간 메일 수신 테스트 섹션 */}
                    <div style={{ marginTop: '30px', paddingTop: '24px', borderTop: '1px dashed #cbd5e1' }}>
                        <h4 style={{ margin: '0 0 10px 0', fontSize: '14px', fontWeight: 'bold', color: '#334155', display: 'flex', alignItems: 'center', gap: '6px' }}>
                            🧪 실시간 메일 수신 테스트 (도착 확인)
                        </h4>
                        <p style={{ margin: '0 0 14px 0', fontSize: '12px', color: '#64748b' }}>
                            위 설정을 저장하신 후, 실제 본인 이메일로 테스트 메일이 도착하는지 지금 즉시 확인해볼 수 있습니다.
                        </p>
                        <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
                            <input 
                                type="email"
                                value={testEmailAddress}
                                onChange={e => setTestEmailAddress(e.target.value)}
                                placeholder="테스트 수신 이메일 주소 입력"
                                style={{ flex: 1, padding: '10px 12px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '13px' }}
                            />
                            <button
                                type="button"
                                onClick={handleTestEmail}
                                disabled={isTestingEmail}
                                style={{ padding: '10px 20px', backgroundColor: '#0284c7', color: '#fff', border: 'none', borderRadius: '8px', fontWeight: 'bold', fontSize: '13px', cursor: isTestingEmail ? 'not-allowed' : 'pointer', minWidth: '130px' }}
                            >
                                {isTestingEmail ? '발송 중...' : '✉️ 테스트 발송'}
                            </button>
                        </div>
                    </div>
                </div>
            )}

            {activeTab === 'departments' && (
                <div style={{ flex: 1, display: 'flex', flexDirection: 'column', minHeight: 0, minWidth: 0, width: '100%', overflow: 'hidden' }}>
                    <DepartmentManagementTab
                        currentUser={currentUser}
                        showAlert={showAlert}
                        showConfirm={showConfirm}
                    />
                </div>
            )}

            {/* 관리자 2-모드 비밀번호 초기화 모달 */}
            {resetModal.isOpen && resetModal.targetUser && (
                <div className="modal-overlay" style={{ zIndex: 9999 }} onClick={() => !resetModal.submitting && setResetModal(prev => ({ ...prev, isOpen: false }))}>
                    <div
                        style={{ backgroundColor: '#ffffff', borderRadius: '12px', width: '460px', maxWidth: '94vw', overflow: 'hidden', boxShadow: '0 20px 40px rgba(0,0,0,0.2)' }}
                        onClick={(e) => e.stopPropagation()}
                    >
                        <div style={{ padding: '16px 20px', background: '#0f172a', color: '#ffffff', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                            <div>
                                <h3 style={{ margin: 0, fontSize: '16px', fontWeight: 800 }}>🔐 관리자 비밀번호 초기화</h3>
                                <div style={{ fontSize: '12px', color: '#cbd5e1', marginTop: '2px' }}>
                                    대상: {resetModal.targetUser.name} ({resetModal.targetUser.username})
                                </div>
                            </div>
                            <button
                                type="button"
                                onClick={() => setResetModal(prev => ({ ...prev, isOpen: false }))}
                                style={{ background: 'transparent', border: 'none', color: '#cbd5e1', fontSize: '20px', cursor: 'pointer' }}
                            >
                                ×
                            </button>
                        </div>

                        <div style={{ display: 'flex', borderBottom: '1px solid #e2e8f0', background: '#f8fafc' }}>
                            <button
                                type="button"
                                onClick={() => setResetModal(prev => ({ ...prev, mode: 'MANUAL' }))}
                                style={{
                                    flex: 1, padding: '11px 12px', border: 'none', cursor: 'pointer', fontSize: '13px', fontWeight: 700,
                                    background: resetModal.mode === 'MANUAL' ? '#ffffff' : 'transparent',
                                    color: resetModal.mode === 'MANUAL' ? '#2563eb' : '#64748b',
                                    borderBottom: resetModal.mode === 'MANUAL' ? '2px solid #2563eb' : '2px solid transparent'
                                }}
                            >
                                ✏️ 관리자 직접 설정
                            </button>
                            <button
                                type="button"
                                onClick={() => setResetModal(prev => ({ ...prev, mode: 'RANDOM_EMAIL' }))}
                                style={{
                                    flex: 1, padding: '11px 12px', border: 'none', cursor: 'pointer', fontSize: '13px', fontWeight: 700,
                                    background: resetModal.mode === 'RANDOM_EMAIL' ? '#ffffff' : 'transparent',
                                    color: resetModal.mode === 'RANDOM_EMAIL' ? '#2563eb' : '#64748b',
                                    borderBottom: resetModal.mode === 'RANDOM_EMAIL' ? '2px solid #2563eb' : '2px solid transparent'
                                }}
                            >
                                📧 랜덤 생성 후 메일 발송
                            </button>
                        </div>

                        <form onSubmit={handleSubmitResetPassword} style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '14px' }}>
                            {resetModal.mode === 'MANUAL' ? (
                                <>
                                    <div>
                                        <label style={{ display: 'block', fontSize: '12.5px', fontWeight: 700, color: '#334155', marginBottom: '6px' }}>
                                            새 비밀번호
                                        </label>
                                        <input
                                            type="text"
                                            value={resetModal.newPassword}
                                            onChange={(e) => setResetModal(prev => ({ ...prev, newPassword: e.target.value }))}
                                            placeholder="초기화할 비밀번호를 입력하세요"
                                            autoFocus
                                            required
                                            style={{ width: '100%', padding: '9px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', fontSize: '13.5px', boxSizing: 'border-box' }}
                                        />
                                    </div>
                                    <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '12.5px', color: '#475569', cursor: 'pointer', background: '#f8fafc', padding: '10px 12px', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
                                        <input
                                            type="checkbox"
                                            checked={resetModal.bypassPolicy}
                                            onChange={(e) => setResetModal(prev => ({ ...prev, bypassPolicy: e.target.checked }))}
                                        />
                                        <span><strong>비밀번호 복잡도 제약 미적용 (관리자 권한)</strong></span>
                                    </label>
                                </>
                            ) : (
                                <div style={{ padding: '14px', borderRadius: '8px', background: '#eff6ff', border: '1px solid #bfdbfe', fontSize: '13px', color: '#1e3a8a', lineHeight: 1.6 }}>
                                    <div>보안 난수(12자)로 임시 비밀번호를 생성하여 저장한 뒤, 등록된 이메일로 즉시 발송합니다.</div>
                                    <div style={{ marginTop: '8px', fontWeight: 700 }}>
                                        수신 이메일: {resetModal.targetUser.email ? resetModal.targetUser.email : <span style={{ color: '#dc2626' }}>미등록 (발송 불가)</span>}
                                    </div>
                                </div>
                            )}

                            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '6px' }}>
                                <button
                                    type="button"
                                    disabled={resetModal.submitting}
                                    onClick={() => setResetModal(prev => ({ ...prev, isOpen: false }))}
                                    style={{ padding: '8px 16px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff', color: '#475569', fontSize: '13px', fontWeight: 600, cursor: 'pointer' }}
                                >
                                    취소
                                </button>
                                <button
                                    type="submit"
                                    disabled={resetModal.submitting}
                                    style={{ padding: '8px 18px', borderRadius: '8px', border: 'none', background: '#2563eb', color: '#ffffff', fontSize: '13px', fontWeight: 700, cursor: resetModal.submitting ? 'wait' : 'pointer' }}
                                >
                                    {resetModal.submitting ? '처리 중...' : (resetModal.mode === 'RANDOM_EMAIL' ? '생성 및 메일 발송' : '비밀번호 변경')}
                                </button>
                            </div>
                        </form>
                    </div>
                </div>
            )}

            {/* 커스텀 Confirm 모달 */}
            {confirmModal.isOpen && (
                <div className="modal-overlay" style={{ zIndex: 9999 }}>
                    <div style={{ backgroundColor: '#fff', padding: '24px', borderRadius: '8px', minWidth: '320px', textAlign: 'center', boxShadow: '0 4px 12px rgba(0,0,0,0.15)' }}>
                        <p style={{ fontSize: '16px', marginBottom: '24px', color: '#333', fontWeight: '500' }}>{confirmModal.message}</p>
                        <div style={{ display: 'flex', justifyContent: 'center', gap: '12px' }}>
                            <button onClick={() => setConfirmModal({ isOpen: false, message: '', onConfirm: null })} style={{ padding: '8px 24px', backgroundColor: '#e2e8f0', color: '#475569', border: 'none', borderRadius: '4px', cursor: 'pointer', fontSize: '14px', minWidth: '80px' }}>취소</button>
                            <button onClick={() => {
                                setConfirmModal({ isOpen: false, message: '', onConfirm: null });
                                if (confirmModal.onConfirm) confirmModal.onConfirm();
                            }} style={{ padding: '8px 24px', backgroundColor: '#003366', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer', fontSize: '14px', fontWeight: 'bold', minWidth: '80px' }}>확인</button>
                        </div>
                    </div>
                </div>
            )}

            {permissionTarget && <UserPermissionModal user={permissionTarget} onClose={() => setPermissionTarget(null)} />}

            {overrideChoice && (
                <div className="modal-overlay" style={{ zIndex: 9999 }}>
                    <div style={{ backgroundColor: '#fff', padding: '24px', borderRadius: '8px', minWidth: '360px', textAlign: 'center' }}>
                        <p>계정별 권한이 있는 계정입니다. 역할을 바꾸면서 어떻게 할까요?</p>
                        <div style={{ display: 'flex', justifyContent: 'center', gap: '12px' }}>
                            <button type="button" onClick={() => setOverrideChoice(null)}>취소</button>
                            {[['KEEP', '유지'], ['DELETE', '삭제']].map(([value, label]) => (
                                <button type="button" key={value} onClick={() => { setOverrideChoice(null); overrideChoice(value); }}>{label}</button>
                            ))}
                        </div>
                    </div>
                </div>
            )}

            {/* 커스텀 Alert 모달 */}
            {alertModal.isOpen && (
                <div className="modal-overlay" style={{ zIndex: 9999 }}>
                    <div style={{ backgroundColor: '#fff', padding: '24px', borderRadius: '8px', minWidth: '320px', textAlign: 'center', boxShadow: '0 4px 12px rgba(0,0,0,0.15)' }}>
                        <p style={{ fontSize: '16px', marginBottom: '24px', color: '#333', fontWeight: '500' }}>{alertModal.message}</p>
                        <button onClick={() => setAlertModal({ isOpen: false, message: '' })} style={{ padding: '8px 32px', backgroundColor: '#0056b3', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer', fontSize: '14px', fontWeight: 'bold' }}>확인</button>
                    </div>
                </div>
            )}
        </div>
    );
};

export default UserManagementPage;
