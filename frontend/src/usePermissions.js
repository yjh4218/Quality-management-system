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
export const usePermissions = (user) => {
    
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
    const hasPermission = (menuKey, action = 'VIEW') => {
        if (isAdmin) return true;
        if (!user || !user.roles) return false;

        return user.roles.some(role => {
            if (!role.allowedMenus) return false;
            try {
                const cleanData = role.allowedMenus.trim();
                if (cleanData.startsWith('{')) {
                    const permissions = JSON.parse(cleanData);
                    return permissions[menuKey]?.includes(action);
                }
                // Legacy CSV support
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
    const hasFunctionalPermission = (permKey) => {
        if (isAdmin) return true;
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

    return useMemo(() => ({
        isAdmin,
        canView: (menuKey) => hasPermission(menuKey, 'VIEW'),
        canEdit: (menuKey) => hasPermission(menuKey, 'EDIT'),
        canDelete: (menuKey) => hasPermission(menuKey, 'DELETE'),
        hasPerm: hasFunctionalPermission,
        canViewHistory: hasFunctionalPermission('VIEW_CHANGE_HISTORY') || isAdmin,
        canViewSystemLegend: hasFunctionalPermission('GRID_SYSTEM_LEGEND_VIEW') || hasFunctionalPermission('GRID_SYSTEM_LEGEND_MANAGE') || isAdmin,
        canManageSystemLegend: hasFunctionalPermission('GRID_SYSTEM_LEGEND_MANAGE') || isAdmin,
        canApproveProdAudit: hasFunctionalPermission('APPROVAL_PROD_AUDIT_ENABLE') || isAdmin,
        canApproveClaim: hasFunctionalPermission('APPROVAL_CLAIM_ENABLE') || isAdmin,
        canApproveMfgAudit: hasFunctionalPermission('APPROVAL_MFG_AUDIT_ENABLE') || isAdmin,
        canApproveMarketRelease: hasFunctionalPermission('APPROVAL_MARKET_RELEASE_ENABLE') || isAdmin,
        // Utility for UI
        getAccessProps: (menuKey, action = 'EDIT') => ({
            disabled: !hasPermission(menuKey, action),
            style: !hasPermission(menuKey, action) ? { opacity: 0.5, cursor: 'not-allowed' } : {}
        })
    }), [user, isAdmin]);
};
