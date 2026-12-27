package com.example.ims.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 계정별로 저장할 수 있는 권한 키. 화면의 메뉴 목록·기능 권한 목록과 같아야 한다(테스트가 비교한다). */
public final class PermissionCatalog {

    /** 메뉴가 아닌 기능 권한의 동작 이름 */
    public static final String FEATURE_ACTION = "MANAGE";

    public static final Map<String, Set<String>> MENUS;

    public static final List<String> FEATURES = List.of(
            "VIEW_CHANGE_HISTORY",
            "GRID_SYSTEM_LEGEND_VIEW",
            "GRID_SYSTEM_LEGEND_MANAGE",
            "AUDIT_DISCLOSE_MANAGE",
            "DASHBOARD_QUALITY_VIEW",
            "DASHBOARD_SALES_VIEW",
            "PRODUCT_PACKAGING_VIEW",
            "INGREDIENT_SAFETY_VIEW",
            "PRODUCT_VENDOR_VIEW",
            "AUDIT_EDIT_APPROVED",
            "ANNOUNCEMENT_ALL_VIEW",
            "APPROVAL_PROD_AUDIT_ENABLE",
            "APPROVAL_CLAIM_ENABLE",
            "APPROVAL_MFG_AUDIT_ENABLE",
            "APPROVAL_MARKET_RELEASE_ENABLE",
            "INGREDIENT_SAFETY_SYNC");

    /** 서버가 '등록'을 따로 검사하는 메뉴. 나머지 메뉴의 등록은 수정에 포함된다. */
    public static final Set<String> CREATE_MENUS = Set.of("changeControl", "controlledDocuments", "designControls",
            "riskManagement", "supplierManagement", "traceabilityManagement", "trainingManagement");

    /** 서버는 검사하지 않고 화면의 메뉴·버튼 표시에만 쓰는 칸 */
    public static final Set<String> SCREEN_ONLY = Set.of(
            "notifications:VIEW", "approvalPending:DELETE", "approvalSubmitted:DELETE", "approvalInProgress:DELETE", 
            "approvalCompleted:DELETE", "approvalRejected:DELETE", "approvalReference:DELETE", 
            "approvalHistory:DELETE", "approvalDocTypes:VIEW", "approvalDocTypes:EDIT", "approvalTemplates:VIEW", 
            "approvalTemplates:EDIT", "approvalNotificationRules:VIEW", "approvalNotificationRules:EDIT", 
            "roles:EDIT", "roles:DELETE", "guideManagement:VIEW", "dashboardMgmt:VIEW", "productDashboard:VIEW", 
            "brands:VIEW", "salesChannels:VIEW", "manufacturers:VIEW", "manufacturerCategories:VIEW", 
            "manufacturerGuide:VIEW", "manufacturerAuditDashboard:VIEW", "outboxCalculator:EDIT", 
            "releaseRecord:EDIT", "coaHistory:VIEW", "coaHistory:EDIT", "dynScreenClaim:EDIT", 
            "approvals:DELETE", "documentTypeConfig:VIEW", "channelNoteConfig:VIEW", "dynScreenProduct:EDIT", 
            "systemBenchmark:VIEW", "screenPositionManagement:VIEW", "sopManual:VIEW", "sopManual:EDIT", 
            "sopManual:DELETE", "regulatoryGuide:VIEW", "regulatoryGuide:EDIT", "ncrManagement:DELETE", 
            "capaManagement:DELETE", "GRID_SYSTEM_LEGEND_VIEW:MANAGE", "PRODUCT_PACKAGING_VIEW:MANAGE", 
            "APPROVAL_PROD_AUDIT_ENABLE:MANAGE", "APPROVAL_CLAIM_ENABLE:MANAGE", "APPROVAL_MFG_AUDIT_ENABLE:MANAGE", 
            "APPROVAL_MARKET_RELEASE_ENABLE:MANAGE");

    /** 제조사 계정에 더할 수 있는 칸. 제조사 기본 역할에서 자사 자료만 보이는 것이 확인된 범위다. */
    private static final Set<String> MAKER_ALLOWABLE = Set.of(
            "dashboard:VIEW", "announcements:VIEW", "notifications:VIEW", "notifications:EDIT", 
            "notifications:DELETE", "quality:VIEW", "quality:EDIT", "quality:EXPORT",
            "claims:VIEW", "claims:EDIT", "claims:EXPORT", "qualityPhotoAudit:VIEW",
            "qualityPhotoAudit:EXPORT", "products:VIEW", "products:EXPORT", "medicalDevices:VIEW",
            "VIEW_CHANGE_HISTORY:MANAGE", "PRODUCT_VENDOR_VIEW:MANAGE");

    private static final Map<String, Set<String>> BUILDING = new LinkedHashMap<>();

    static {
        menu("dashboard", "VIEW");
        menu("announcements", "VIEW", "EDIT", "DELETE");
        menu("notifications", "VIEW");
        menu("approvalPending", "VIEW", "EDIT", "DELETE");
        menu("approvalSubmitted", "VIEW", "EDIT", "DELETE");
        menu("approvalInProgress", "VIEW", "EDIT", "DELETE");
        menu("approvalCompleted", "VIEW", "EDIT", "DELETE");
        menu("approvalRejected", "VIEW", "EDIT", "DELETE");
        menu("approvalReference", "VIEW", "EDIT", "DELETE");
        menu("approvalHistory", "VIEW", "EDIT", "DELETE");
        menu("approvalDocTypes", "VIEW", "EDIT");
        menu("approvalTemplates", "VIEW", "EDIT");
        menu("approvalNotificationRules", "VIEW", "EDIT");
        menu("users", "VIEW", "EDIT");
        menu("roles", "VIEW", "EDIT", "DELETE");
        menu("accessLogs", "VIEW");
        menu("logs", "VIEW");
        menu("bugReports", "VIEW", "EDIT", "DELETE");
        menu("guideManagement", "VIEW", "EDIT", "DELETE");
        menu("dashboardMgmt", "VIEW", "EDIT", "DELETE");
        menu("trashBin", "VIEW", "DELETE");
        menu("mailTemplates", "VIEW", "EDIT", "DELETE", "SEND_MAIL");
        menu("notificationSettings", "VIEW", "EDIT");
        menu("menuManagement", "VIEW", "EDIT", "DELETE");
        menu("products", "VIEW", "EDIT", "DELETE", "EXPORT");
        menu("medicalDevices", "VIEW", "EDIT", "DELETE");
        menu("productDashboard", "VIEW");
        menu("brands", "VIEW", "EDIT", "DELETE");
        menu("salesChannels", "VIEW", "EDIT", "DELETE");
        menu("ingredientCompliance", "VIEW", "EDIT");
        menu("productBomInquiry", "VIEW");
        menu("bomMaster", "VIEW", "EDIT", "DELETE");
        menu("bomCategories", "VIEW", "EDIT", "DELETE");
        menu("manufacturers", "VIEW", "EDIT", "DELETE");
        menu("manufacturerCategories", "VIEW", "EDIT", "DELETE");
        menu("manufacturerGuide", "VIEW");
        menu("manufacturerAudits", "VIEW", "EDIT", "DELETE", "EXPORT");
        menu("manufacturerAuditDashboard", "VIEW");
        menu("manufacturerAuditItems", "VIEW", "EDIT", "DELETE");
        menu("qualityPhotoAudit", "VIEW", "EDIT", "DELETE", "SEND_MAIL", "EXPORT");
        menu("productionAuditDashboard", "VIEW");
        menu("documentRequests", "VIEW", "EDIT");
        menu("packagingTemplates", "VIEW", "EDIT");
        menu("spaceRatioCalculator", "VIEW", "EDIT");
        menu("outboxCalculator", "VIEW", "EDIT");
        menu("qualityDashboard", "VIEW");
        menu("quality", "VIEW", "EDIT", "DELETE", "APPROVE", "SEND_MAIL", "EXPORT");
        menu("releaseRecord", "VIEW", "EDIT");
        menu("coaHistory", "VIEW", "EDIT");
        menu("claims", "VIEW", "EDIT", "DELETE", "SEND_MAIL", "EXPORT");
        menu("claimDashboard", "VIEW");
        menu("lotPpmDashboard", "VIEW");
        menu("dynScreenClaim", "VIEW", "EDIT");
        menu("approvals", "VIEW", "EDIT", "DELETE");
        menu("documentTypeConfig", "VIEW");
        menu("channelNoteConfig", "VIEW", "EDIT");
        menu("dynScreenProduct", "VIEW", "EDIT");
        menu("systemBenchmark", "VIEW");
        menu("screenPositionManagement", "VIEW", "EDIT", "DELETE");
        menu("sopManual", "VIEW", "EDIT", "DELETE");
        menu("regulatoryGuide", "VIEW", "EDIT");
        menu("controlledDocuments", "VIEW", "EDIT", "DELETE");
        menu("trainingManagement", "VIEW", "EDIT", "DELETE");
        menu("riskManagement", "VIEW", "EDIT", "DELETE");
        menu("designControls", "VIEW", "EDIT", "DELETE");
        menu("changeControl", "VIEW", "EDIT", "DELETE");
        menu("supplierManagement", "VIEW", "EDIT", "DELETE");
        menu("traceabilityManagement", "VIEW", "EDIT", "DELETE");
        menu("ncrManagement", "VIEW", "EDIT", "DELETE", "APPROVE");
        menu("complaintSafetyManagement", "VIEW", "EDIT", "DELETE", "APPROVE");
        menu("capaManagement", "VIEW", "EDIT", "DELETE", "APPROVE");
        menu("vigilanceRecallManagement", "VIEW", "EDIT", "DELETE", "APPROVE");
        menu("facilityManagement", "VIEW", "EDIT", "DELETE");
        menu("internalAuditManagement", "VIEW", "EDIT", "DELETE");
        menu("officialRecords", "VIEW", "EDIT", "DELETE", "APPROVE", "SIGN");
        menu("csvValidation", "VIEW", "EDIT", "DELETE");
        // 화면의 메뉴 목록에는 없지만 서버가 검사하는 칸
        menu("packaging", "VIEW", "EDIT");
        menu("announcementCategories", "VIEW");
        MENUS = Collections.unmodifiableMap(BUILDING);
    }

    private PermissionCatalog() {
    }

    private static void menu(String key, String... actions) {
        Set<String> set = new LinkedHashSet<>(List.of(actions));
        if (CREATE_MENUS.contains(key)) {
            set.add("CREATE");
        }
        BUILDING.put(key, Collections.unmodifiableSet(set));
    }

    public static boolean contains(String menuKey, String action) {
        if (menuKey == null || action == null) {
            return false;
        }
        if (FEATURE_ACTION.equals(action)) {
            return FEATURES.contains(menuKey);
        }
        return MENUS.getOrDefault(menuKey, Set.of()).contains(action);
    }

    public static boolean makerAllowable(String menuKey, String action) {
        return MAKER_ALLOWABLE.contains(menuKey + ":" + action);
    }
}
