package com.example.ims.config;

/**
 * [기능 정의] 역할 기반 접근 제어(RBAC)에서 사용하는 표준 역할(Role) 상수 및 검증 유틸리티 클래스입니다.
 *
 * [주요 역할]
 * - `ROLE_` 접두사가 포함된 Spring Security 권한 상수와 접두사 없는 역할명(`*_NAME`) 상수를 중앙 관리합니다.
 * - 시스템 전체에서 허용되는 역할 목록(`ALL_ROLES`)과 유효성 검증 메서드(`isValidRole`)를 제공합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 오타로 인한 권한 오판 및 보안 우회를 방지하기 위해 상수화를 강제하며, private 생성자로 인스턴스화를 차단합니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig`, 사용자/역할 관리 서비스 및 컨트롤러 전반
 */
public final class RoleConstants {

    private RoleConstants() {
        // Private constructor to prevent instantiation
    }

    public static final String ADMIN = "ROLE_ADMIN";
    public static final String ADMIN_NAME = "ADMIN";
    public static final String RESPONSIBLE_SALES = "ROLE_RESPONSIBLE_SALES";
    public static final String RESPONSIBLE_SALES_NAME = "RESPONSIBLE_SALES";
    public static final String QUALITY = "ROLE_QUALITY";
    public static final String QUALITY_NAME = "QUALITY";
    public static final String QUALITY_TEAM = "ROLE_QUALITY_TEAM";
    public static final String QUALITY_TEAM_NAME = "QUALITY_TEAM";
    public static final String SALES = "ROLE_SALES";
    public static final String SALES_NAME = "SALES";
    public static final String MANUFACTURER = "ROLE_MANUFACTURER";
    public static final String MANUFACTURER_NAME = "MANUFACTURER";
    public static final String USER = "ROLE_USER";
    public static final String USER_NAME = "USER";
    public static final String DEVICE = "ROLE_DEVICE";
    public static final String DEVICE_NAME = "DEVICE";

    public static final String[] ALL_ROLES = {ADMIN, RESPONSIBLE_SALES, QUALITY, QUALITY_TEAM, SALES, MANUFACTURER, USER, DEVICE};

    /**
     * 전달된 역할 문자열이 시스템에 정의된 표준 역할(`ALL_ROLES`)에 포함되는지 검증합니다.
     *
     * @param role 검증할 역할 문자열 (예: `"ROLE_ADMIN"`)
     * @return 유효한 역할이면 `true`, null이거나 미정의 역할이면 `false`
     */
    public static boolean isValidRole(String role) {
        if (role == null) return false;
        for (String r : ALL_ROLES) {
            if (r.equals(role)) return true;
        }
        return false;
    }

    /**
     * 시스템 관리자 판정. 쉼표로 구분한 역할 중 `ROLE_ADMIN` 또는 `ADMIN` 과 정확히 같은 것이 있어야 한다 (부분 일치 금지).
     * 결재자 제외 규칙은 {@code DepartmentPositionService.isAdmin} 을 쓴다.
     */
    public static boolean isSystemAdmin(String roleValue) {
        if (roleValue == null) return false;
        for (String r : roleValue.split(",")) {
            if (ADMIN.equals(r.trim()) || ADMIN_NAME.equals(r.trim())) return true;
        }
        return false;
    }
}
