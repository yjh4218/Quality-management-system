package com.example.ims.authz;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 관리·기준정보 API 는 권한 화면의 칸을 켜면 통과하고 끄면 거부된다. */
class AdminMenuCellToggleTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_CELL";
    private static final String MAKER = "ROLE_PF_CELL_MANUFACTURER";

    /** 칸 | 제조사에게도 열리는지 | API 목록 */
    private static final String[][] CELLS = {
            {"logs:VIEW", "", "GET /api/admin/logs/verify-chain"},
            {"announcements:VIEW", "maker", "GET /api/announcements/active", "GET /api/announcements/search-recipients"},
            {"announcements:EDIT", "", "POST /api/announcements/categories", "PUT /api/announcements/categories/{id}"},
            {"announcements:DELETE", "", "DELETE /api/announcements/categories/{id}"},
            {"dashboard:VIEW", "maker", "GET /api/dashboard", "GET /api/dashboard/stats", "GET /api/dashboard/summary"},
            {"bomCategories:VIEW", "", "GET /api/admin/bom-categories/all"},
            {"bomCategories:EDIT", "", "POST /api/admin/bom-categories"},
            {"bomCategories:DELETE", "", "DELETE /api/admin/bom-categories/{id}/soft"},
            {"brands:EDIT", "", "POST /api/brands", "PUT /api/brands/{id}"},
            {"brands:DELETE", "", "DELETE /api/brands/{id}"},
            {"bugReports:VIEW", "", "GET /api/bug-reports", "GET /api/bug-reports/{id}", "GET /api/bug-reports/open-count"},
            {"bugReports:EDIT", "", "PATCH /api/bug-reports/{id}/status", "POST /api/bug-reports/read-batch",
                    "POST /api/bug-reports/batch-status", "POST /api/bug-reports/read-all"},
            {"bugReports:DELETE", "", "DELETE /api/bug-reports/{id}"},
            {"dashboardMgmt:EDIT", "", "POST /api/dashboard-layouts", "PUT /api/dashboard-layouts/{id}",
                    "POST /api/dynamic/dashboards/screen/{screenId}/auto-generate"},
            {"dashboardMgmt:DELETE", "", "DELETE /api/dashboard-layouts/{id}"},
            {"menuManagement:VIEW", "", "GET /api/dynamic/menus/screens"},
            {"menuManagement:EDIT", "", "POST /api/dynamic/menus", "PUT /api/dynamic/menus/{id}",
                    "PUT /api/dynamic/menus/screens/{screenId}/link", "PUT /api/dynamic/menus/batch-reorder"},
            {"menuManagement:DELETE", "", "DELETE /api/dynamic/menus/{id}"},
            {"screenPositionManagement:EDIT", "", "POST /api/dynamic/screens", "PUT /api/dynamic/screens/{id}"},
            {"screenPositionManagement:DELETE", "", "DELETE /api/dynamic/screens/{id}"},
            {"trashBin:VIEW", "", "GET /api/admin/trash"},
            {"documentRequests:EDIT", "", "POST /api/document-requests/{requirementId}/re-request",
                    "PUT /api/document-requests/{id}/due-date", "POST /api/document-requests/batch-re-request",
                    "POST /api/document-requests/cycle-configs", "POST /api/document-requests/sync-masters",
                    "POST /api/document-requests/custom-types", "PUT /api/document-requests/custom-types/{id}"},
            {"mailTemplates:EDIT", "", "POST /api/mail-categories", "PUT /api/mail-categories/{id}", "POST /api/mail-templates",
                    "PUT /api/mail-templates/{id}", "POST /api/mail-histories/{id}/mark-replied"},
            {"mailTemplates:DELETE", "", "DELETE /api/mail-categories/{id}", "DELETE /api/mail-templates/{id}"},
            {"mailTemplates:SEND_MAIL", "", "POST /api/mail-histories/{id}/send-reminder"},
            {"bomMaster:VIEW", "", "GET /api/admin/master-data/materials/check-bom-code",
                    "GET /api/admin/master-data/materials/generate-code", "GET /api/admin/master-data/bom-categories/all"},
            {"bomMaster:EDIT", "", "POST /api/admin/master-data/upload", "POST /api/admin/master-data/materials",
                    "POST /api/admin/master-data/bom-categories", "POST /api/admin/master-data/stickers"},
            {"bomMaster:DELETE", "", "DELETE /api/admin/master-data/bom-categories/{id}/soft"},
            {"packagingTemplates:EDIT", "", "POST /api/admin/master-data/templates"},
            {"salesChannels:EDIT", "", "POST /api/admin/master-data/sales-channels",
                    "POST /api/admin/master-data/sales-channels/{id}/toggle"},
            {"salesChannels:DELETE", "", "DELETE /api/admin/master-data/sales-channels/{id}"},
            {"channelNoteConfig:EDIT", "", "POST /api/channel-note-categories", "PUT /api/channel-note-categories/{id}",
                    "POST /api/sales-channels/upload-sticker-file", "POST /api/sales-channels/{channelId}/special-notes"},
            {"notificationSettings:EDIT", "", "POST /api/notifications/settings", "PUT /api/notifications/settings/{id}"},
            {"guideManagement:DELETE", "", "DELETE /api/guides/{id}"},
            {"ingredientCompliance:VIEW", "maker-always", "POST /api/compliance/scan", "POST /api/compliance/evaluate-precautions"},
            {"claims:VIEW", "maker", "GET /api/claims", "GET /api/claims/paged", "GET /api/claims/{id}", "GET /api/claims/dashboard"},
            {"claims:VIEW", "", "GET /api/claims/stats/status", "GET /api/claims/{id}/history"},
            {"claims:EDIT", "maker", "PUT /api/claims/{id}", "POST /api/claims/{id}/upload-response", "POST /api/claims/upload-photo"},
            {"claims:EDIT", "", "POST /api/claims", "POST /api/claims/{id}/re-request"},
            {"claims:DELETE", "", "DELETE /api/claims/{id}"},
            {"claims:SEND_MAIL", "", "POST /api/claims/{id}/send-email", "POST /api/claims/{id}/recipient-check", "GET /api/claims/{id}/email-preview", "GET /api/mail-templates/active"},
            {"claims:EXPORT", "maker", "GET /api/claims/export"},
            {"qualityPhotoAudit:SEND_MAIL", "", "GET /api/mail-templates/active"},
            {"quality:VIEW", "maker", "GET /api/quality/inbound", "GET /api/quality/non-conforming-stats", "GET /api/quality/inbound/inspection-level/{itemCode}", "GET /api/quality/inbound/release-record", "GET /api/quality/inbound/{id}/history", "GET /api/quality/import-template", "GET /api/quality/coa-requests/history", "GET /api/quality/inbound/{id}/label-info"},
            {"quality:EDIT", "maker", "PUT /api/quality/inbound/{id}", "PUT /api/quality/inbound/batch", "POST /api/quality/inbound/upload-coa"},
            {"quality:EDIT", "", "POST /api/quality/report", "POST /api/quality/fetch-wms", "POST /api/quality/import", "PUT /api/quality-reports/inspection-grade-criteria"},
            {"quality:DELETE", "", "DELETE /api/quality/inbound/{id}"},
            {"quality:APPROVE", "", "POST /api/quality/inbound/{id}/complete"},
            {"quality:SEND_MAIL", "", "POST /api/quality/request-coa", "GET /api/quality/request-coa/preview", "POST /api/quality/coa-requests/remind"},
            {"quality:EXPORT", "maker", "GET /api/quality/export"},
            {"lotPpmDashboard:VIEW", "", "GET /api/quality-analytics/lot-ppm", "GET /api/quality-analytics/summary"},
            {"mailTemplates:VIEW", "", "GET /api/mail-templates", "GET /api/mail-templates/active", "GET /api/mail-histories/all", "GET /api/mail-histories/analytics/manufacturer-lead-time", "GET /api/mail-histories/domain/{domain}/{sourceId}"},
            {"documentRequests:VIEW", "maker-always", "GET /api/document-requests", "GET /api/document-requests/{id}/histories", "GET /api/document-requests/custom-types"},
            {"notificationSettings:VIEW", "", "GET /api/notifications/settings"},
    };

    @Autowired org.springframework.beans.factory.BeanFactory beans;

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(ROLE, "{}", "[]");
        saveRole(MAKER, "{}", "[]");
        saveUser("pf_cell", ROLE, "당사");
        saveUser("pf_cell_maker", MAKER, "PF-제조");
    }

    @Test
    @DisplayName("칸을 켜면 통과하고 끄면 거부되며, 제조사에게는 켜도 열리지 않는다")
    void cells() {
        Map<String, EndpointCatalog.Endpoint> endpoints = EndpointCatalog
                .endpoints(beans.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)).stream()
                .collect(Collectors.toMap(e -> e.method() + " " + e.pattern().replaceAll(":[^}]*\\}", "}"), e -> e, (a, b) -> a));
        List<String> wrong = new ArrayList<>();
        List<String> bodyFirst = new ArrayList<>();
        for (String[] cell : CELLS) {
            String[] box = cell[0].split(":");
            String json = "{\"" + box[0] + "\":[\"" + box[1] + "\"]}";
            for (int i = 2; i < cell.length; i++) {
                EndpointCatalog.Endpoint e = endpoints.get(cell[i]);
                assertThat(e).as(cell[i]).isNotNull();

                saveRole(ROLE, "{}", "[]");
                MvcResult off = send("pf_cell", e);
                if (off.getResolvedException() instanceof MethodArgumentNotValidException) {
                    bodyFirst.add(cell[i]);
                    continue;
                }
                saveRole(ROLE, json, "[]");
                saveRole(MAKER, json, "[]");
                if (off.getResponse().getStatus() != 403) wrong.add("끔인데 통과 " + cell[i]);
                if (send("pf_cell", e).getResponse().getStatus() == 403) wrong.add("켬인데 거부 " + cell[i]);
                boolean makerDenied = send("pf_cell_maker", e).getResponse().getStatus() == 403;
                if (makerDenied == !cell[1].isEmpty()) wrong.add("제조사 " + cell[i]);
            }
        }
        assertThat(wrong).isEmpty();
        // 본문 검사가 권한 확인보다 먼저인 API 는 ValidBodyAccessMatrixTest 가 확인한다
        assertThat(bodyFirst).hasSizeLessThanOrEqualTo(15);
    }

    @Test
    @DisplayName("칸을 켜고 끄면 권한 목록과 /api/auth/me 가 함께 바뀐다")
    void authoritiesFollow() throws Exception {
        for (String[] cell : CELLS) {
            String[] box = cell[0].split(":");
            String authority = "MENU_" + box[0].toUpperCase() + "_" + box[1];
            saveRole(ROLE, "{\"" + box[0] + "\":[\"" + box[1] + "\"]}", "[]");
            assertThat(authorities()).as(cell[0]).contains(authority);
            assertThat(me()).as(cell[0]).contains(box[0]);
            saveRole(ROLE, "{}", "[]");
            assertThat(authorities()).as(cell[0]).doesNotContain(authority);
            assertThat(me()).as(cell[0]).doesNotContain(box[0] + "\\");
        }
    }

    @Test
    @DisplayName("권한 화면에서 뺀 기능 권한이 저장돼 있던 역할도 다시 저장된다")
    void retiredKeysResave() throws Exception {
        String keys = "[\"SENSITIVE_DATA_VIEW\",\"PRODUCT_MASTER_MANAGE\"]";
        var role = saveRole(ROLE, "{}", keys);
        saveUser("pf_cell_admin", "ROLE_ADMIN", "당사");
        var response = mockMvc.perform(as("pf_cell_admin",
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/roles/{id}", role.getId())
                        .contentType("application/json")
                        .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                                Map.of("roleKey", ROLE, "displayName", ROLE, "allowedMenus", "{}", "allowedPermissions", keys)))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    }

    @Test
    @DisplayName("영구 삭제와 제품·제조사 복구는 칸이 있어도 시스템 관리자만 한다")
    void trashFixed() {
        saveRole(ROLE, "{\"trashBin\":[\"VIEW\",\"DELETE\"],\"bomCategories\":[\"DELETE\"],\"bomMaster\":[\"DELETE\"]}", "[]");
        for (String type : List.of("PRODUCT", "product", "MANUFACTURER", "Manufacturer", "NO_SUCH")) {
            assertThat(status(post("/api/admin/trash/{type}/{id}/restore", type, 999999999L))).as(type).isEqualTo(403);
        }
        for (String type : List.of("CLAIM", "claim", "AUDIT", "INBOUND", "MANUFACTURER_AUDIT")) {
            assertThat(status(post("/api/admin/trash/{type}/{id}/restore", type, 999999999L))).as(type).isNotEqualTo(403);
        }
        for (String path : List.of("/api/admin/trash/CLAIM/999999999", "/api/admin/bom-categories/999999999/hard",
                "/api/admin/master-data/bom-categories/999999999/hard")) {
            assertThat(status(delete(path))).as(path).isEqualTo(403);
        }
    }

    private int status(MockHttpServletRequestBuilder builder) {
        return rolledBack(() -> mockMvc.perform(as("pf_cell", builder)).andReturn()).getResponse().getStatus();
    }

    private MvcResult send(String username, EndpointCatalog.Endpoint e) {
        return rolledBack(() -> mockMvc.perform(as(username, EndpointCatalog.build(e, name -> null))).andReturn());
    }

    private List<String> authorities() {
        return userDetailsService.loadUserByUsername("pf_cell").getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList();
    }

    private String me() throws Exception {
        return mockMvc.perform(as("pf_cell", get("/api/auth/me"))).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
