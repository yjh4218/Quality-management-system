package com.example.ims.authz;

import com.example.ims.entity.CoaRequestLog;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.entity.UserPermissionOverride;
import com.example.ims.repository.CoaRequestLogRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserPermissionOverrideRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 권한 화면의 조회 칸이 서버 조회에 그대로 적용되는지 확인한다. */
class ScreenCellPermissionTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_C6_STAFF";
    private static final String DOC_TYPES = "/api/admin/approval-doc-types";
    private static final String HISTORY = "/api/admin/approval-templates/1/history";
    private static final String TEMPLATE = "/api/admin/approval-templates/1";
    private static final String TEMPLATE_CODE = "/api/admin/approval-templates/code/NONE";
    private static final String RULES = "/api/admin/notification-rules";
    private static final String COA = "/api/quality/coa-requests/history";
    private static final String CUSTOM_TYPES = "/api/document-requests/custom-types";
    private static final List<String> SETTINGS = List.of(DOC_TYPES, HISTORY, TEMPLATE, TEMPLATE_CODE, RULES);
    private static final String ALL_CELLS = "{\"approvalDocTypes\":[\"VIEW\"],\"approvalTemplates\":[\"VIEW\"],"
            + "\"approvalNotificationRules\":[\"VIEW\"],\"coaHistory\":[\"VIEW\"],\"documentTypeConfig\":[\"VIEW\"]}";

    @Autowired UserPermissionOverrideRepository overrides;
    @Autowired ManufacturerRepository manufacturers;
    @Autowired CoaRequestLogRepository coaLogs;
    @Autowired ObjectMapper json;
    @Autowired com.example.ims.repository.DynamicScreenRepository screens;
    @Autowired com.example.ims.service.DynamicMenuService menuService;
    @Autowired com.example.ims.repository.DynamicMenuRepository menus;

    private User account(String name, String roleKey, String menus, String permissions) {
        seedRoles();
        saveRole(roleKey, menus, permissions);
        saveUser("c6_admin", "ROLE_ADMIN", "더파운더즈");
        User user = saveUser(name, roleKey, "더파운더즈");
        overrides.deleteAll(overrides.findByUserIdAndDeletedFalse(user.getId()));
        permissionService.forgetOverrides(user.getId());
        return user;
    }

    private int status(User user, String url) throws Exception {
        permissionService.forgetOverrides(user.getId());
        return mockMvc.perform(as(user.getUsername(), get(url))).andReturn().getResponse().getStatus();
    }

    private int allow(User target, String menu, String action, String effect) throws Exception {
        Map<String, String> item = Map.of("menuKey", menu, "action", action, "effect", effect, "reason", "담당 변경");
        int status = mockMvc.perform(as("c6_admin", put("/api/admin/users/" + target.getId() + "/permissions"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(item), "reason", "원래대로"))))
                .andReturn().getResponse().getStatus();
        permissionService.forgetOverrides(target.getId());
        return status;
    }

    private Manufacturer manufacturer(String name) {
        return manufacturers.findAll().stream().filter(m -> name.equals(m.getName())).findFirst()
                .orElseGet(() -> manufacturers.save(Manufacturer.builder().name(name).build()));
    }

    @Test
    @DisplayName("결재 설정 조회는 칸으로 열리고, 같은 역할의 다른 계정에는 영향이 없다")
    void approvalSettings() throws Exception {
        User a = account("c6_set_a", ROLE, "{}", "[]");
        User b = account("c6_set_b", ROLE, "{}", "[]");
        for (String url : SETTINGS) {
            assertThat(status(a, url)).as(url).isEqualTo(403);
        }
        assertThat(status(a, "/api/approval-templates/1")).isNotEqualTo(403);

        assertThat(allow(a, "approvalTemplates", "VIEW", "ALLOW")).isEqualTo(200);
        assertThat(status(a, HISTORY)).isEqualTo(200);
        assertThat(status(a, TEMPLATE)).isNotEqualTo(403);
        assertThat(status(a, TEMPLATE_CODE)).isNotEqualTo(403);
        assertThat(status(a, DOC_TYPES)).isEqualTo(403);
        assertThat(status(b, HISTORY)).isEqualTo(403);

        saveRole(ROLE, ALL_CELLS, "[]");
        for (String url : SETTINGS) {
            assertThat(status(b, url)).as(url).isNotEqualTo(403);
        }
        assertThat(allow(b, "approvalDocTypes", "VIEW", "DENY")).isEqualTo(200);
        assertThat(status(b, DOC_TYPES)).isEqualTo(403);
        assertThat(status(b, RULES)).isEqualTo(200);
    }

    @Test
    @DisplayName("성적서 요청 이력과 서류 유형은 해당 칸만으로 열리고, 발송 권한이 없으면 주소를 가린다")
    void coaHistoryAndDocumentTypes() throws Exception {
        User user = account("c6_coa", "ROLE_C6_COA", "{}", "[]");
        CoaRequestLog entry = new CoaRequestLog();
        entry.setRecipientEmail("hong.gildong@example.com");
        entry.setRequestedAt(LocalDateTime.now());
        coaLogs.save(entry);
        assertThat(status(user, COA)).isEqualTo(403);
        assertThat(status(user, CUSTOM_TYPES)).isEqualTo(403);

        assertThat(allow(user, "coaHistory", "VIEW", "ALLOW")).isEqualTo(200);
        permissionService.forgetOverrides(user.getId());
        String body = mockMvc.perform(as(user.getUsername(), get(COA))).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("hon***@").doesNotContain("hong.gildong@");

        assertThat(allow(user, "documentTypeConfig", "VIEW", "ALLOW")).isEqualTo(200);
        assertThat(status(user, CUSTOM_TYPES)).isEqualTo(200);
    }

    @Test
    @DisplayName("평가표는 권한으로 열리고 제조사는 자사 것만 본다")
    void scorecard() throws Exception {
        Manufacturer mine = manufacturer("C6가나제조");
        Manufacturer other = manufacturer("C6다라제조");
        String mineUrl = "/api/manufacturers/" + mine.getId() + "/scorecard";
        String otherUrl = "/api/manufacturers/" + other.getId() + "/scorecard";

        User staff = account("c6_score", "ROLE_C6_SCORE", "{}", "[]");
        assertThat(status(staff, mineUrl)).isEqualTo(403);
        assertThat(allow(staff, "MANUFACTURER_SCORECARD_VIEW", "MANAGE", "ALLOW")).isEqualTo(200);
        assertThat(status(staff, mineUrl)).isEqualTo(200);
        saveRole("ROLE_C6_SCORE", "{}", "[\"MANUFACTURER_SCORECARD_VIEW\"]");
        assertThat(allow(staff, "MANUFACTURER_SCORECARD_VIEW", "MANAGE", "DENY")).isEqualTo(200);
        assertThat(status(staff, mineUrl)).isEqualTo(403);

        User byRole = saveUser("c6_maker_role", "ROLE_MANUFACTURER", mine.getName());
        User byDepartment = saveDepartmentMaker("c6_maker_dept", "ROLE_C6_SCORE", mine.getName(), mine);
        User byLink = saveUser("c6_maker_link", "ROLE_C6_SCORE", mine.getName());
        byLink.setManufacturer(mine);
        users.save(byLink);
        for (User maker : List.of(byRole, byDepartment, byLink)) {
            assertThat(status(maker, mineUrl)).as(maker.getUsername()).isEqualTo(200);
            assertThat(status(maker, otherUrl)).as(maker.getUsername()).isEqualTo(404);
        }
    }

    @Test
    @DisplayName("제조사 계정에는 새 조회 칸을 더할 수 없고, 역할에 켜져 있어도 열리지 않는다")
    void makersStayOut() throws Exception {
        Manufacturer mine = manufacturer("C6가나제조");
        User byRole = account("c6_out_role", "ROLE_C6_MANUFACTURER", ALL_CELLS, "[]");
        User byDepartment = saveDepartmentMaker("c6_out_dept", ROLE, mine.getName(), mine);
        User byLink = saveUser("c6_out_link", ROLE, mine.getName());
        byLink.setManufacturer(mine);
        users.save(byLink);
        for (User maker : List.of(byRole, byDepartment, byLink)) {
            for (String menu : List.of("approvalDocTypes", "approvalTemplates", "approvalNotificationRules",
                    "coaHistory", "documentTypeConfig")) {
                assertThat(allow(maker, menu, "VIEW", "ALLOW")).as(maker.getUsername() + " " + menu).isEqualTo(400);
            }
            for (String url : SETTINGS) {
                assertThat(status(maker, url)).as(maker.getUsername() + " " + url).isEqualTo(403);
            }
        }
    }

    @Test
    @DisplayName("제조사는 성적서 이력 칸만으로 이력을 보지 않는다")
    void coaHistoryCellIsInternal() throws Exception {
        User maker = account("c6_coa_maker", "ROLE_C6_MANUFACTURER_COA", "{\"coaHistory\":[\"VIEW\"]}", "[]");
        assertThat(status(maker, COA)).isEqualTo(403);
    }

    @Test
    @DisplayName("성적서 이력·서류 유형·알림 규칙 칸은 끄거나 계정별로 차단하면 닫힌다")
    void cellsOffAndDenied() throws Exception {
        User user = account("c6_off", "ROLE_C6_OFF", "{\"coaHistory\":[\"VIEW\"],\"documentTypeConfig\":[\"VIEW\"]}", "[]");
        assertThat(status(user, COA)).isEqualTo(200);
        assertThat(status(user, CUSTOM_TYPES)).isEqualTo(200);
        assertThat(allow(user, "coaHistory", "VIEW", "DENY")).isEqualTo(200);
        assertThat(status(user, COA)).isEqualTo(403);
        saveRole("ROLE_C6_OFF", "{}", "[]");
        assertThat(status(user, CUSTOM_TYPES)).isEqualTo(403);

        saveRole("ROLE_C6_OFF", "{\"approvalNotificationRules\":[\"VIEW\"]}", "[]");
        assertThat(status(user, RULES)).isEqualTo(200);
        for (String url : List.of(DOC_TYPES, HISTORY, TEMPLATE)) {
            assertThat(status(user, url)).as(url).isEqualTo(403);
        }
    }

    @Test
    @DisplayName("평가표의 자사 판정은 연결된 제조사를 따르고, 계정별 차단이 적용된다")
    void scorecardOwnership() throws Exception {
        Manufacturer first = manufacturer("C6비슷제조");
        Manufacturer second = manufacturer("C6비슷제조 2");
        String firstUrl = "/api/manufacturers/" + first.getId() + "/scorecard";
        String secondUrl = "/api/manufacturers/" + second.getId() + "/scorecard";
        seedRoles();
        saveUser("c6_admin", "ROLE_ADMIN", "더파운더즈");

        User byName = saveUser("c6_name", "ROLE_MANUFACTURER", first.getName());
        assertThat(status(byName, firstUrl)).isEqualTo(200);
        assertThat(status(byName, secondUrl)).isEqualTo(404);

        User linked = saveUser("c6_linked", "ROLE_MANUFACTURER", first.getName());
        linked.setManufacturer(second);
        users.save(linked);
        assertThat(status(linked, firstUrl)).isEqualTo(404);
        assertThat(status(linked, secondUrl)).isEqualTo(200);

        assertThat(allow(linked, "MANUFACTURER_SCORECARD_VIEW", "MANAGE", "DENY")).isEqualTo(200);
        assertThat(status(linked, secondUrl)).isEqualTo(403);
    }

    @Test
    @DisplayName("V204 는 빈 값을 채우고 기존 값은 남기며 배열이 아닌 값은 두고 간다")
    void migrationKeepsValues() throws Exception {
        seedRoles();
        String quality = rolePermissions("ROLE_QUALITY");
        String maker = rolePermissions("ROLE_MANUFACTURER");
        jdbc.update("UPDATE roles SET allowed_permissions = NULL WHERE role_key = 'ROLE_QUALITY'");
        saveRole("ROLE_QUALITY_TEAM", "{}", "[\"C6_KEEP\"]");
        saveRole("ROLE_RESPONSIBLE_SALES_C6", "{}", "[]");
        jdbc.update("UPDATE roles SET allowed_permissions = 'C6_A,C6_B' WHERE role_key = 'ROLE_MANUFACTURER'");
        String previous = "[\"MANUFACTURER_SCORECARD_VIEW\"]";
        try {
            apply();
            assertThat(rolePermissions("ROLE_QUALITY")).isEqualTo(previous);
            assertThat(rolePermissions("ROLE_QUALITY_TEAM"))
                    .contains("C6_KEEP", "MANUFACTURER_SCORECARD_VIEW", "PRODUCT_PACKAGING_VIEW");
            assertThat(jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = 'ROLE_QUALITY_TEAM'", String.class))
                    .containsOnlyOnce("\"systemBenchmark\":[\"VIEW\"]");
            assertThat(rolePermissions("ROLE_MANUFACTURER")).isEqualTo("C6_A,C6_B");
            assertThat(rolePermissions("ROLE_RESPONSIBLE_SALES_C6")).isEqualTo("[]");
        } finally {
            String restore = "UPDATE roles SET allowed_permissions = ? WHERE role_key = ?";
            jdbc.update(restore, quality, "ROLE_QUALITY");
            jdbc.update(restore, maker, "ROLE_MANUFACTURER");
            permissionService.invalidateCache();
        }
    }

    private String rolePermissions(String role) {
        return jdbc.queryForObject("SELECT allowed_permissions FROM roles WHERE role_key = ?", String.class, role);
    }

    @Test
    @DisplayName("없어진 칸이 남아 있는 계정도 저장되고, 옛 항목은 삭제 표시된다")
    void removedCellDoesNotBlockSave() throws Exception {
        User user = account("c6_stale", ROLE + "_STALE", "{}", "[]");
        UserPermissionOverride old = new UserPermissionOverride();
        old.setUserId(user.getId());
        old.setMenuKey("approvalPending");
        old.setAction("DELETE");
        old.setEffect(UserPermissionOverride.ALLOW);
        old.setReason("이전 설정");
        old.setCreatedBy("c6_admin");
        old.setCreatedAt(LocalDateTime.now());
        overrides.save(old);
        String view = mockMvc.perform(as("c6_admin", get("/api/admin/users/" + user.getId() + "/permissions")))
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(view).get("items")).isEmpty();

        assertThat(allow(user, "claims", "VIEW", "ALLOW")).isEqualTo(200);
        assertThat(overrides.findByUserIdAndDeletedFalse(user.getId()))
                .extracting(UserPermissionOverride::getMenuKey).containsExactly("claims");
    }

    private com.example.ims.entity.DynamicScreen screen(String code) {
        return screens.findByScreenCode(code).orElseGet(() -> screens.save(com.example.ims.entity.DynamicScreen.builder()
                .screenCode(code).screenName(code + " 화면").screenType("GRID").build()));
    }

    private String body(User user, String url) throws Exception {
        permissionService.forgetOverrides(user.getId());
        return mockMvc.perform(as(user.getUsername(), get(url))).andReturn().getResponse().getContentAsString();
    }

    private boolean inMenu(User user, String menuCode) {
        permissionService.forgetOverrides(user.getId());
        return menuService.getMyMenus(users.findById(user.getId()).orElseThrow()).stream()
                .anyMatch(m -> menuCode.equals(m.getMenuCode()));
    }

    @Test
    @DisplayName("직접 만든 화면은 화면별 조회 칸으로 목록·구성·메뉴가 열린다")
    void customScreens() throws Exception {
        com.example.ims.entity.DynamicScreen screen = screen("C6_SCREEN");
        if (menus.findByMenuCode("MENU_C6_SCREEN").isEmpty()) {
            menus.save(com.example.ims.entity.DynamicMenu.builder().menuName("C6").menuCode("MENU_C6_SCREEN")
                    .screen(screen).menuOrder(99).isActive(true).build());
        }
        String meta = "/api/dynamic/screens/" + screen.getId() + "/meta";
        String byCode = "/api/dynamic/screens/by-code/C6_SCREEN/meta";
        String dashboard = "/api/dynamic/dashboards/screen/" + screen.getId();
        User a = account("c6_scr_a", "ROLE_C6_SCR", "{}", "[]");
        User b = account("c6_scr_b", "ROLE_C6_SCR", "{}", "[]");
        for (String url : List.of(meta, byCode, dashboard, "/api/dynamic/screens/catalogs", "/api/dynamic/screens/data-sources")) {
            assertThat(status(a, url)).as(url).isEqualTo(403);
        }
        assertThat(body(a, "/api/dynamic/screens")).doesNotContain("C6_SCREEN");
        assertThat(inMenu(a, "MENU_C6_SCREEN")).isFalse();

        assertThat(allow(a, "dynScreen_NONE", "VIEW", "ALLOW")).isEqualTo(400);
        assertThat(allow(a, "dynScreen_C6_SCREEN", "VIEW", "ALLOW")).isEqualTo(200);
        assertThat(status(a, meta)).isEqualTo(200);
        assertThat(status(a, byCode)).isEqualTo(200);
        assertThat(body(a, "/api/dynamic/screens")).contains("C6_SCREEN");
        assertThat(inMenu(a, "MENU_C6_SCREEN")).isTrue();
        assertThat(status(b, meta)).isEqualTo(403);
        assertThat(body(b, "/api/admin/users/" + a.getId() + "/permissions")).doesNotContain("C6 화면");
        assertThat(body(saveUser("c6_admin", "ROLE_ADMIN", "더파운더즈"), "/api/admin/users/" + a.getId() + "/permissions"))
                .contains("dynScreen_C6_SCREEN", "C6_SCREEN 화면");

        saveRole("ROLE_C6_SCR", "{\"dynScreen_C6_SCREEN\":[\"VIEW\"]}", "[]");
        assertThat(status(b, meta)).isEqualTo(200);
        assertThat(allow(b, "dynScreen_C6_SCREEN", "VIEW", "DENY")).isEqualTo(200);
        assertThat(status(b, meta)).isEqualTo(403);

        User builder = account("c6_builder", "ROLE_C6_BUILDER", "{\"screenPositionManagement\":[\"VIEW\"]}", "[]");
        assertThat(status(builder, meta)).isEqualTo(200);
        assertThat(status(builder, "/api/dynamic/screens/catalogs")).isEqualTo(200);
        assertThat(inMenu(builder, "MENU_C6_SCREEN")).isFalse();

        Manufacturer mine = manufacturer("C6가나제조");
        screen.setIsActive(false);
        screens.save(screen);
        saveRole("ROLE_C6_SCR", "{\"dynScreen_C6_SCREEN\":[\"VIEW\"]}", "[]");
        User c = account("c6_scr_c", "ROLE_C6_SCR", "{\"dynScreen_C6_SCREEN\":[\"VIEW\"]}", "[]");
        assertThat(status(c, meta)).isEqualTo(403);
        assertThat(inMenu(c, "MENU_C6_SCREEN")).isFalse();
        assertThat(status(builder, meta)).isEqualTo(200);
        screen.setIsActive(true);
        screens.save(screen);

        User byRole = account("c6_scr_role", "ROLE_C6_MANUFACTURER_SCR",
                "{\"dynScreen_C6_SCREEN\":[\"VIEW\"],\"screenPositionManagement\":[\"VIEW\"]}", "[]");
        User byDepartment = saveDepartmentMaker("c6_scr_dept", "ROLE_C6_SCR", mine.getName(), mine);
        User byLink = saveUser("c6_scr_link", "ROLE_C6_SCR", mine.getName());
        byLink.setManufacturer(mine);
        users.save(byLink);
        for (User maker : List.of(byRole, byDepartment, byLink)) {
            assertThat(status(maker, meta)).as(maker.getUsername()).isEqualTo(403);
            assertThat(body(maker, "/api/dynamic/screens")).doesNotContain("C6_SCREEN");
            assertThat(inMenu(maker, "MENU_C6_SCREEN")).isFalse();
            assertThat(allow(maker, "dynScreen_C6_SCREEN", "VIEW", "ALLOW")).isEqualTo(400);
        }
    }

    @Test
    @DisplayName("V204 는 기본 화면 조회가 있는 사내 역할에만 기존 화면을 켠다")
    void migrationEnablesExistingScreens() throws Exception {
        screen("C6_OLD");
        seedRoles();
        saveRole("ROLE_C6_HAS", "{\"dynScreenClaim\":[\"VIEW\"]}", "[]");
        saveRole("ROLE_C6_NOT", "{\"dynScreenProduct\":[],\"claims\":[\"VIEW\"]}", "[]");
        saveRole("ROLE_C6_MANUFACTURER_OLD", "{\"dynScreenClaim\":[\"VIEW\"]}", "[]");
        apply();
        apply();
        assertThat(json.readTree(roleMenus("ROLE_C6_HAS")).get("dynScreen_C6_OLD")).isNotNull();
        assertThat(roleMenus("ROLE_C6_NOT")).doesNotContain("C6_OLD");
        assertThat(roleMenus("ROLE_C6_MANUFACTURER_OLD")).doesNotContain("C6_OLD");
        permissionService.invalidateCache();
    }

    private String roleMenus(String role) {
        return jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class, role);
    }

    @Test
    @DisplayName("V204 를 다시 적용해도 평가표 권한은 한 번만 남는다")
    void migrationIsRepeatable() throws Exception {
        seedRoles();
        saveRole("ROLE_QUALITY_TEAM", "{}", "[]");
        apply();
        apply();
        for (String role : List.of("ROLE_QUALITY_TEAM", "ROLE_QUALITY", "ROLE_RESPONSIBLE_SALES", "ROLE_MANUFACTURER")) {
            String value = jdbc.queryForObject("SELECT allowed_permissions FROM roles WHERE role_key = ?", String.class, role);
            assertThat(json.readValue(value, String[].class)).as(role)
                    .filteredOn("MANUFACTURER_SCORECARD_VIEW"::equals).hasSize(1);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM roles WHERE role_key = 'ROLE_SALES' "
                + "AND allowed_permissions LIKE '%MANUFACTURER_SCORECARD_VIEW%'", Integer.class)).isZero();
        permissionService.invalidateCache();
    }

    private void apply() throws java.io.IOException {
        try (var in = new ClassPathResource("db/migration/V204__grant_screen_cell_permissions.sql").getInputStream()) {
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "")
                    .replaceAll("(?m)^--.*$", "");
            Arrays.stream(sql.split(";\n")).map(String::trim)
                    .filter(s -> s.startsWith("UPDATE roles")).forEach(jdbc::execute);
        }
    }
}
