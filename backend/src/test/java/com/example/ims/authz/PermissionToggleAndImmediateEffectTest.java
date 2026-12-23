package com.example.ims.authz;

import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 권한 화면에서 켜고 끈 결과가 다음 요청에 반영되는지 확인한다. */
class PermissionToggleAndImmediateEffectTest extends AuthzTestBase {

    private static final String TOGGLE = "ROLE_AZ_TOGGLE";

    @BeforeEach
    void setUp() {
        seedRoles();
        saveUser("az_admin", "ROLE_ADMIN", "더파운더즈");
    }

    /** 관리자 API 로 역할의 메뉴 권한을 바꾼다. */
    private void grant(Role role, String menusJson) throws Exception {
        String body = """
                {"roleKey":"%s","displayName":"%s","allowedMenus":"%s","allowedPermissions":"[]"}
                """.formatted(role.getRoleKey(), role.getRoleKey(), menusJson.replace("\"", "\\\""));
        int status = mockMvc.perform(as("az_admin", put("/api/admin/roles/{id}", role.getId())
                .contentType("application/json").content(body))).andReturn().getResponse().getStatus();
        assertEquals(200, status, "역할 저장");
    }

    private int status(String username, MockHttpServletRequestBuilder builder) throws Exception {
        var request = as(username, builder);
        return rolledBack(() -> mockMvc.perform(request).andReturn().getResponse().getStatus());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "supplierManagement, /api/quality/suppliers/qualifications, /api/quality/suppliers/qualifications/999999999",
            "trainingManagement, /api/training/courses, /api/training/courses/999999999",
            "riskManagement, /api/quality/risks, /api/quality/risks/999999999",
            "designControls, /api/quality/design-controls/projects, /api/quality/design-controls/projects/999999999",
            "changeControl, /api/quality/change-controls/requests, /api/quality/change-controls/requests/999999999",
            "traceabilityManagement, /api/traceability/batches, /api/traceability/batches/999999999",
            "controlledDocuments, /api/controlled-documents, /api/controlled-documents/999999999"
    })
    @DisplayName("조회·삭제 권한을 켜고 끄면 결과가 바뀐다")
    void viewAndDeleteFollowSettings(String menu, String listPath, String deletePath) throws Exception {
        Role role = saveRole(TOGGLE, "{}", "[]");
        saveUser("az_toggle", TOGGLE, "더파운더즈");

        grant(role, "{}");
        assertEquals(403, status("az_toggle", get(listPath)), "권한 없음: 조회");
        assertEquals(403, status("az_toggle", delete(deletePath)), "권한 없음: 삭제");

        grant(role, "{\"" + menu + "\":[\"VIEW\"]}");
        assertEquals(200, status("az_toggle", get(listPath)), "조회 권한");
        assertEquals(403, status("az_toggle", delete(deletePath)), "조회 권한만: 삭제");

        grant(role, "{\"" + menu + "\":[\"VIEW\",\"DELETE\"]}");
        assertNotEquals(403, status("az_toggle", delete(deletePath)), "삭제 권한");

        grant(role, "{}");
        assertEquals(403, status("az_toggle", get(listPath)), "회수 후 조회");
    }

    @Test
    @DisplayName("수정 권한이 있으면 저장되고 없으면 값이 그대로다")
    void editFollowsSettingsAndPersists() throws Exception {
        Role role = saveRole(TOGGLE, "{}", "[]");
        saveUser("az_toggle", TOGGLE, "더파운더즈");
        String name = "az-" + UUID.randomUUID().toString().substring(0, 8);

        grant(role, "{\"announcementCategories\":[\"VIEW\",\"EDIT\"]}");
        var create = as("az_toggle", post("/api/announcements/categories").contentType("application/json")
                .content("{\"name\":\"" + name + "\"}"));
        mockMvc.perform(create).andReturn();
        Long id = jdbc.queryForObject("SELECT id FROM announcement_categories WHERE name = ?", Long.class, name);

        grant(role, "{\"announcementCategories\":[\"VIEW\"]}");
        var denied = as("az_toggle", put("/api/announcements/categories/{id}", id).contentType("application/json")
                .content("{\"name\":\"" + name + "-x\"}"));
        assertEquals(403, mockMvc.perform(denied).andReturn().getResponse().getStatus());
        assertEquals(name, categoryName(id), "조회 권한만: 저장되지 않음");

        grant(role, "{\"announcementCategories\":[\"VIEW\",\"EDIT\"]}");
        var allowed = as("az_toggle", put("/api/announcements/categories/{id}", id).contentType("application/json")
                .content("{\"name\":\"" + name + "-y\"}"));
        assertEquals(200, mockMvc.perform(allowed).andReturn().getResponse().getStatus());
        assertEquals(name + "-y", categoryName(id), "수정 권한: 저장됨");
    }

    private String categoryName(Long id) {
        return jdbc.queryForObject("SELECT name FROM announcement_categories WHERE id = ?", String.class, id);
    }

    // ── 로그인한 상태에서 바꾸는 경우 ──

    private Cookie login(String username) throws Exception {
        var response = mockMvc.perform(as(null, post("/api/auth/login")
                .param("username", username).param("password", PASSWORD))).andReturn().getResponse();
        assertEquals(200, response.getStatus(), "로그인");
        return response.getCookie("QMS_SESSION_V2");
    }

    private int withSession(Cookie session, String path) throws Exception {
        return mockMvc.perform(get(path).cookie(session).header("Origin", ORIGIN).with(csrf()))
                .andReturn().getResponse().getStatus();
    }

    private User fresh(String roleKey) {
        return saveUser("az_" + UUID.randomUUID().toString().substring(0, 8), roleKey, "더파운더즈");
    }

    private void changeRole(User target, String roleKey) throws Exception {
        assertEquals(200, mockMvc.perform(as("az_admin", put("/api/admin/users/{id}/role", target.getId())
                .contentType("application/json").content("{\"role\":\"" + roleKey + "\"}")))
                .andReturn().getResponse().getStatus(), "역할 변경");
    }

    private static final List<String> FIXED_AND_MENU_PATHS = List.of(
            "/api/quality/suppliers/qualifications", "/api/facilities/equipments");

    @Test
    @DisplayName("메뉴 권한을 회수하면 다음 요청이 거부된다")
    void revokedMenuAppliesToNextRequest() throws Exception {
        Role role = saveRole("ROLE_AZ_REVOKE", "{\"supplierManagement\":[\"VIEW\"]}", "[]");
        Cookie session = login(fresh("ROLE_AZ_REVOKE").getUsername());
        assertEquals(200, withSession(session, FIXED_AND_MENU_PATHS.get(0)));

        grant(role, "{}");
        assertEquals(403, withSession(session, FIXED_AND_MENU_PATHS.get(0)));
    }

    @Test
    @DisplayName("역할을 바꾸면 다음 요청부터 새 역할이 적용된다")
    void changedRoleAppliesToNextRequest() throws Exception {
        User target = fresh("ROLE_QUALITY");
        Cookie session = login(target.getUsername());
        assertEquals(200, withSession(session, FIXED_AND_MENU_PATHS.get(1)));

        changeRole(target, "ROLE_SALES");
        int status = withSession(session, FIXED_AND_MENU_PATHS.get(1));
        assertEquals(true, status == 403 || status == 401, "변경 후 상태 " + status);
    }

    @Test
    @DisplayName("관리자를 일반 역할로 바꾸면 다음 요청부터 관리자 기능이 거부된다")
    void demotedAdminAppliesToNextRequest() throws Exception {
        User target = fresh("ROLE_ADMIN");
        Cookie session = login(target.getUsername());
        assertEquals(200, withSession(session, "/api/admin/logs/verify-chain"));

        changeRole(target, "ROLE_SALES");
        int fixed = withSession(session, "/api/admin/logs/verify-chain");
        int menu = withSession(session, "/api/quality/suppliers/qualifications");
        assertEquals(true, (fixed == 403 || fixed == 401) && (menu == 403 || menu == 401), fixed + " / " + menu);
    }

    @Test
    @DisplayName("계정을 정지하면 로그인이 끊긴다")
    void disabledAccountSessionEnds() throws Exception {
        User target = fresh("ROLE_QUALITY");
        Cookie session = login(target.getUsername());
        assertEquals(200, withSession(session, "/api/facilities/equipments"));

        assertEquals(200, mockMvc.perform(as("az_admin", post("/api/admin/users/{id}/toggle-status", target.getId())))
                .andReturn().getResponse().getStatus(), "계정 정지");
        assertEquals(401, withSession(session, "/api/facilities/equipments"));
    }
}
