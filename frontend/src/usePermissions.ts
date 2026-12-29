/**
 * @fileoverview 동적 RBAC(역할 기반 접근 제어) 권한 검사 커스텀 훅
 * @description 로그인 사용자의 `roles` 및 `allowedMenus` / `allowedPermissions` JSON 명세를 파싱하여
 * 메뉴별 조회·편집·삭제 권한(`VIEW`, `EDIT`, `DELETE`)과 기능 단위 권한(`VIEW_CHANGE_HISTORY`, 결재 승인 권한 등)을 제공합니다.
 * @related ./App.jsx, ./config/menuRegistry.js
 */
import { useMemo } from 'react';

/**
 * 동적 RBAC 역할 기반으로 사용자 권한 유틸리티 함수를 반환하는 커스텀 훅입니다.
 *
 * @param {Object|null} user App.jsx 상태에서 전달받은 현재 로그인 사용자 객체
 * @returns {Object} 관리자 여부(`isAdmin`), 메뉴 권한 검사(`canView`, `canEdit`, `canDelete`),
 * 기능 권한 검사(`hasPerm` 및 개별 `canApprove*` 플래그), UI 비활성화 헬퍼(`getAccessProps`)를 포함한 객체
 */
export const usePermissions = (user: any) => {
    
    // 로그인 사용자 역할 목록에서 관리자(ROLE_ADMIN / ADMIN) 여부 메모이제이션
    const isAdmin = useMemo(() => 
        user?.roles?.some(r => (typeof r === 'string' && (r === 'ROLE_ADMIN' || r === 'ADMIN')) || r?.authority === 'ROLE_ADMIN' || r?.roleKey === 'ROLE_ADMIN') ||
        user?.role === 'ADMIN' || user?.role === 'ROLE_ADMIN', 
    [user]);

    /**
     * 특정 메뉴 키에 대해 지정된 액션(`VIEW`, `EDIT`, `DELETE`) 권한 보유 여부를 검사합니다.
     * 레거시 CSV 문자열 형태의 `allowedMenus`도 하위 호환(`VIEW` 한정)으로 지원합니다.
     *
     * @param {string} menuKey 메뉴 식별 키 (예: `products`, `claims`)
     * @param {string} [action='VIEW'] 검사할 권한 액션 (`VIEW` | `EDIT` | `DELETE`)
     * @returns {boolean} 권한 보유 여부
     */
    const hasPermission = (menuKey: string, action: string = 'VIEW') => {
        // 1. 관리자는 모든 메뉴/액션 무조건 허용
        if (isAdmin) return true;
        // 2. 미로그인 또는 역할 미할당 사용자는 차단
        if (!user || !user.roles) return false;

        // 3. 보유 역할 중 하나라도 해당 메뉴·액션 권한을 포함하면 허용
        return user.roles.some(role => {
            if (!role.allowedMenus) return false;
            try {
                const cleanData = role.allowedMenus.trim();
                // JSON 객체 형태({ menuKey: ['VIEW', 'EDIT'] }) 우선 파싱
                if (cleanData.startsWith('{')) {
                    const permissions = JSON.parse(cleanData);
                    return permissions[menuKey]?.includes(action);
                }
                // 레거시 CSV 문자열 하위 호환(VIEW 권한만 인정)
                return action === 'VIEW' && cleanData.split(',').includes(menuKey);
            } catch (e) {
                return false;
            }
        });
    };

    /**
     * 기능 단위 세부 권한 키(예: `VIEW_CHANGE_HISTORY`, `APPROVAL_CLAIM_ENABLE`) 보유 여부를 검사합니다.
     *
     * @param {string} permKey 기능 권한 식별 키
     * @returns {boolean} 기능 권한 보유 여부
     */
    const hasFunctionalPermission = (permKey: string) => {
        // 1. 관리자는 모든 기능 권한 허용
        if (isAdmin) return true;
        // 2. 각 역할의 allowedPermissions JSON 배열에서 기능 키 포함 여부 확인
        return user?.roles?.some(role => {
            if (!role.allowedPermissions) return false;
            try {
                const perms = JSON.parse(role.allowedPermissions);
                return Array.isArray(perms) && perms.includes(permKey);
            } catch (e) {
                return false;
            }
        });
    };

    // 사용자 변경 시 권한 헬퍼 객체 메모이제이션 반환
    return useMemo((): Record<string, any> => ({
        isAdmin,
        canView: (menuKey: string) => hasPermission(menuKey, 'VIEW'),
        canEdit: (menuKey: string) => hasPermission(menuKey, 'EDIT'),
        canDelete: (menuKey: string) => hasPermission(menuKey, 'DELETE'),
        canApprove: (menuKey: string) => hasPermission(menuKey, 'APPROVE'),
        canExport: (menuKey: string) => isAdmin || hasPermission(menuKey, 'EXPORT'),
        hasPerm: hasFunctionalPermission,
        canViewHistory: hasFunctionalPermission('VIEW_CHANGE_HISTORY') || isAdmin,
        canViewSystemLegend: hasFunctionalPermission('GRID_SYSTEM_LEGEND_VIEW') || hasFunctionalPermission('GRID_SYSTEM_LEGEND_MANAGE') || isAdmin,
        canManageSystemLegend: hasFunctionalPermission('GRID_SYSTEM_LEGEND_MANAGE') || isAdmin,
        canApproveProdAudit: hasFunctionalPermission('APPROVAL_PROD_AUDIT_ENABLE') || isAdmin,
        canApproveClaim: hasFunctionalPermission('APPROVAL_CLAIM_ENABLE') || isAdmin,
        canApproveMfgAudit: hasFunctionalPermission('APPROVAL_MFG_AUDIT_ENABLE') || isAdmin,
        canApproveMarketRelease: hasFunctionalPermission('APPROVAL_MARKET_RELEASE_ENABLE') || isAdmin,
        // 서버가 판정한 제조사 계정 여부
        isManufacturer: !!user?.manufacturerAccount,
        // Utility for UI
        getAccessProps: (menuKey: string, action: string = 'EDIT') => ({
            disabled: !hasPermission(menuKey, action),
            style: !hasPermission(menuKey, action) ? { opacity: 0.5, cursor: 'not-allowed' } : {}
        })
    }), [user, isAdmin]);
};
