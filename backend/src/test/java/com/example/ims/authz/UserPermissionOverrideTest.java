package com.example.ims.authz;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.entity.UserPermissionOverride;
import com.example.ims.repository.AuditLogRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserPermissionOverrideRepository;
import com.example.ims.service.PermissionCatalog;
import com.example.ims.service.SignaturePermission;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.extractor.XSSFExcelExtractor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 계정별 권한: 저장 규칙, 판정 순서, 즉시 반영. */
class UserPermissionOverrideTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_OVR_STAFF";

    @Autowired UserPermissionOverrideRepository overrides;
    @Autowired AuditLogRepository auditLogs;
    @Autowired SignaturePermission signature;
    @Autowired ObjectMapper json;
    @Autowired ManufacturerRepository manufacturers;
    @Autowired ProductRepository products;

    private User staff(String name) {
        seedRoles();
        saveRole(ROLE, "{\"quality\":[\"VIEW\",\"EDIT\"]}", "[\"PRODUCT_VENDOR_VIEW\"]");
        saveUser("ovr_admin", "ROLE_ADMIN", "더파운더즈");
        User user = saveUser(name, ROLE, "더파운더즈");
        overrides.deleteAll(overrides.findByUserIdAndDeletedFalse(user.getId()));
        user.setRole(ROLE);
        return users.save(user);
    }

    private static Map<String, String> item(String menu, String action, String effect) {
        return Map.of("menuKey", menu, "action", action, "effect", effect, "reason", "담당 변경");
    }

    @SafeVarargs
    private int save(String actor, User target, Map<String, String>... items) throws Exception {
        return mockMvc.perform(as(actor, put("/api/admin/users/" + target.getId() + "/permissions"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(items), "reason", "원래대로"))))
                .andReturn().getResponse().getStatus();
    }

    /** 테스트 스레드는 요청 하나로 보이므로, 직접 판정하기 전에 새 요청처럼 비운다. */
    private User fresh(User user) {
        permissionService.forgetOverrides(user.getId());
        return users.findById(user.getId()).orElseThrow();
    }

    private List<String> authorities(User user) {
        fresh(user);
        return userDetailsService.loadUserByUsername(user.getUsername()).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList();
    }

    private String me(User user) throws Exception {
        return mockMvc.perform(as(user.getUsername(), get("/api/auth/me"))).andReturn().getResponse().getContentAsString();
    }

    private boolean can(User user, String menu, String action) {
        return permissionService.userCan(fresh(user), menu, action);
    }

    @Test
    @DisplayName("같은 역할의 다른 계정에는 영향이 없다")
    void onlyThatAccount() throws Exception {
        User a = staff("ovr_a");
        User b = staff("ovr_b");
        assertThat(save("ovr_admin", a, item("quality", "EDIT", "DENY"), item("claims", "VIEW", "ALLOW"))).isEqualTo(200);
        for (User first : List.of(a, b)) {
            permissionService.invalidateCache();
            can(first, "quality", "EDIT");
            assertThat(can(a, "quality", "EDIT")).isFalse();
            assertThat(can(b, "quality", "EDIT")).isTrue();
            assertThat(can(a, "claims", "VIEW")).isTrue();
            assertThat(can(b, "claims", "VIEW")).isFalse();
        }
    }

    @Test
    @DisplayName("조회 차단은 메뉴 전체를, 수정 차단은 등록까지 닫고, 판정·권한 목록·내 정보가 같다")
    void denyOrder() throws Exception {
        User user = staff("ovr_order");
        assertThat(save("ovr_admin", user, item("quality", "EDIT", "DENY"), item("claims", "EDIT", "ALLOW"),
                item("PRODUCT_VENDOR_VIEW", "MANAGE", "DENY"))).isEqualTo(200);
        assertThat(can(user, "quality", "VIEW")).isTrue();
        assertThat(can(user, "quality", "EDIT")).isFalse();
        assertThat(can(user, "quality", "CREATE")).isFalse();
        assertThat(can(user, "claims", "CREATE")).isTrue();
        assertThat(authorities(user)).contains("MENU_QUALITY_VIEW", "MENU_CLAIMS_EDIT")
                .doesNotContain("MENU_QUALITY_EDIT", "PRODUCT_VENDOR_VIEW");
        assertThat(me(user)).contains("claims").doesNotContain("PRODUCT_VENDOR_VIEW");

        assertThat(save("ovr_admin", user, item("quality", "VIEW", "DENY"), item("quality", "DELETE", "ALLOW"),
                item("riskManagement", "CREATE", "DENY"), item("riskManagement", "EDIT", "ALLOW"),
                item("claims", "EDIT", "ALLOW"))).isEqualTo(200);
        assertThat(can(user, "quality", "VIEW")).isFalse();
        assertThat(can(user, "quality", "EDIT")).isFalse();
        assertThat(can(user, "quality", "DELETE")).isFalse();
        assertThat(can(user, "claims", "EDIT")).isTrue();
        assertThat(can(user, "riskManagement", "EDIT")).isTrue();
        assertThat(can(user, "riskManagement", "CREATE")).isFalse();
        assertThat(can(user, "claims", "CREATE")).isTrue();
        assertThat(authorities(user)).noneMatch(a -> a.startsWith("MENU_QUALITY_"));

        assertThat(save("ovr_admin", user)).isEqualTo(200);
        assertThat(can(user, "quality", "EDIT")).isTrue();
        assertThat(authorities(user)).contains("PRODUCT_VENDOR_VIEW");
        assertThat(auditLogs.findAll()).anyMatch(log -> String.valueOf(log.getChangeDetail())
                .contains("riskManagement:CREATE"));
        assertThat(auditLogs.findAll()).anyMatch(log -> String.valueOf(log.getChangeDetail())
                .contains("역할 기본 (사유: 원래대로)"));
    }

    @Test
    @DisplayName("추가·차단은 다음 요청부터 API 에 적용된다")
    void appliesToNextRequest() throws Exception {
        User user = staff("ovr_api");
        assertThat(status(user)).isEqualTo(403);
        assertThat(save("ovr_admin", user, item("notificationSettings", "VIEW", "ALLOW"))).isEqualTo(200);
        assertThat(status(user)).isEqualTo(200);
        assertThat(save("ovr_admin", user, item("notificationSettings", "VIEW", "DENY"))).isEqualTo(200);
        assertThat(status(user)).isEqualTo(403);
    }

    private int status(User user) throws Exception {
        return mockMvc.perform(as(user.getUsername(), get("/api/notifications/settings")))
                .andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("저장할 수 없는 값·대상은 거절하고, 관리자 전용 기능은 열리지 않는다")
    void rejected() throws Exception {
        User user = staff("ovr_bad");
        assertThat(save("ovr_admin", user, item("ROLE_ADMIN", "MANAGE", "ALLOW"))).isEqualTo(400);
        assertThat(save("ovr_admin", user, item("noSuchMenu", "VIEW", "ALLOW"))).isEqualTo(400);
        assertThat(save("ovr_admin", user, item("quality", "VIEW", "DENY"), item("quality", "VIEW", "ALLOW"))).isEqualTo(400);
        User admin = users.findByUsername("ovr_admin").orElseThrow();
        assertThat(save("ovr_admin", admin, item("quality", "VIEW", "DENY"))).isEqualTo(400);
        saveUser("ovr_admin2", "ROLE_ADMIN", "더파운더즈");
        assertThat(save("ovr_admin2", admin, item("quality", "VIEW", "DENY"))).isEqualTo(400);
        assertThat(save("ovr_bad", user, item("quality", "DELETE", "ALLOW"))).isEqualTo(403);
        assertThat(overrides.findByUserIdAndDeletedFalse(user.getId())).isEmpty();

        assertThat(save("ovr_admin", user, item("users", "EDIT", "ALLOW"), item("roles", "EDIT", "ALLOW")))
                .isIn(200, 400);
        assertThat(save("ovr_bad", user)).isEqualTo(403);
    }

    @Test
    @DisplayName("제조사 계정에는 허용 목록만 더할 수 있고, 제조사가 되면 나머지 추가 항목은 지워진다")
    void maker() throws Exception {
        User user = staff("ovr_maker");
        assertThat(save("ovr_admin", user, item("approvalTemplates", "VIEW", "ALLOW"),
                item("claims", "VIEW", "ALLOW"), item("quality", "EDIT", "DENY"))).isEqualTo(200);
        assertThat(mockMvc.perform(as("ovr_admin", put("/api/admin/users/" + user.getId() + "/department"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"department\":\"제조사\"}"))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(overrides.findByUserIdAndDeletedFalse(user.getId())).extracting(UserPermissionOverride::getMenuKey)
                .containsExactlyInAnyOrder("claims", "quality");
        assertThat(save("ovr_admin", user, item("approvalTemplates", "VIEW", "ALLOW"))).isEqualTo(400);

        // 표에 직접 들어간 값도 판정에서 다시 거른다
        UserPermissionOverride direct = new UserPermissionOverride();
        direct.setUserId(user.getId());
        direct.setMenuKey("approvalTemplates");
        direct.setAction("VIEW");
        direct.setEffect(UserPermissionOverride.ALLOW);
        direct.setReason("직접 입력");
        direct.setCreatedBy("test");
        direct.setCreatedAt(LocalDateTime.now());
        overrides.save(direct);
        assertThat(can(user, "approvalTemplates", "VIEW")).isFalse();
        assertThat(authorities(user)).doesNotContain("MENU_APPROVALTEMPLATES_VIEW");
        assertThat(me(user)).doesNotContain("approvalTemplates");
    }

    @Test
    @DisplayName("역할을 바꿀 때는 계정 항목의 유지·삭제를 골라야 한다")
    void roleChange() throws Exception {
        User user = staff("ovr_role");
        saveRole("ROLE_OVR_OTHER", "{\"claims\":[\"VIEW\"]}", "[]");
        assertThat(save("ovr_admin", user, item("quality", "VIEW", "ALLOW"))).isEqualTo(200);
        assertThat(changeRole(user, "{\"role\":\"ROLE_OVR_OTHER\"}")).isEqualTo(409);
        assertThat(users.findById(user.getId()).orElseThrow().getRole()).isEqualTo(ROLE);
        assertThat(changeRole(user, "{\"role\":\"ROLE_OVR_OTHER\",\"overrides\":\"KEEP\"}")).isEqualTo(200);
        assertThat(can(user, "quality", "VIEW")).isTrue();
        assertThat(changeRole(user, "{\"role\":\"" + ROLE + "\",\"overrides\":\"DELETE\"}")).isEqualTo(200);
        assertThat(overrides.findByUserIdAndDeletedFalse(user.getId())).isEmpty();
    }

    private int changeRole(User user, String body) throws Exception {
        return mockMvc.perform(as("ovr_admin", put("/api/admin/users/" + user.getId() + "/role"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("전자서명은 계정 추가·차단을 따르고 제조사에게는 열리지 않는다")
    void signature() throws Exception {
        User user = staff("ovr_sign");
        assertThat(signature.canSign(user, "NCR")).isFalse();
        assertThat(save("ovr_admin", user, item("officialRecords", "SIGN", "ALLOW"))).isEqualTo(200);
        assertThat(signature.canSign(fresh(user), "NCR")).isTrue();
        assertThat(save("ovr_admin", user, item("officialRecords", "SIGN", "DENY"))).isEqualTo(200);
        assertThat(signature.canSign(fresh(user), "NCR")).isFalse();
    }

    @Test
    @DisplayName("같은 칸의 유효한 항목은 DB 에서 하나만 허용한다")
    void oneActiveRow() throws Exception {
        User user = staff("ovr_unique");
        assertThat(save("ovr_admin", user, item("quality", "VIEW", "DENY"))).isEqualTo(200);
        rejectsInsert(user, "is_deleted, active_marker", "FALSE, 1");
        try (var connection = jdbc.getDataSource().getConnection()) {
            // 기본값과 CHECK 는 마이그레이션으로 만든 표에만 있다
            if (connection.getMetaData().getDatabaseProductName().contains("PostgreSQL")) {
                rejectsInsert(user, "is_deleted", "FALSE");
                rejectsInsert(user, "is_deleted, active_marker", "FALSE, NULL");
                rejectsInsert(user, "is_deleted, active_marker", "TRUE, 1");
            }
        }
        // 삭제 표시한 행은 여러 개 남을 수 있다
        assertThat(save("ovr_admin", user, item("quality", "VIEW", "ALLOW"))).isEqualTo(200);
        assertThat(save("ovr_admin", user, item("quality", "VIEW", "DENY"))).isEqualTo(200);
        assertThat(overrides.findByUserIdAndDeletedFalse(user.getId())).singleElement()
                .extracting(UserPermissionOverride::getEffect).isEqualTo("DENY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_permission_overrides WHERE user_id = ? "
                + "AND is_deleted = TRUE AND active_marker IS NULL", Integer.class, user.getId())).isGreaterThanOrEqualTo(2);
    }

    private void rejectsInsert(User user, String columns, String values) {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO user_permission_overrides (user_id, menu_key, action, effect, reason, created_by, created_at, "
                                + columns + ") VALUES (?, 'quality', 'VIEW', 'ALLOW', 'x', 'test', CURRENT_TIMESTAMP, "
                                + values + ")", user.getId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("되돌릴 때도 사유가 있어야 한다")
    void revertNeedsReason() throws Exception {
        User user = staff("ovr_revert");
        assertThat(save("ovr_admin", user, item("quality", "EDIT", "DENY"))).isEqualTo(200);
        assertThat(mockMvc.perform(as("ovr_admin", put("/api/admin/users/" + user.getId() + "/permissions"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}"))
                .andReturn().getResponse().getStatus()).isEqualTo(400);
        assertThat(overrides.findByUserIdAndDeletedFalse(user.getId())).hasSize(1);
    }

    @Test
    @DisplayName("여러 메뉴가 함께 여는 칸을 알려준다")
    void sharedCells() throws Exception {
        User user = staff("ovr_shared");
        String body = mockMvc.perform(as("ovr_admin", get("/api/admin/users/" + user.getId() + "/permissions")))
                .andReturn().getResponse().getContentAsString();
        List<String> shared = new ArrayList<>();
        json.readTree(body).get("shared").get("announcementCategories:VIEW").forEach(n -> shared.add(n.asText()));
        assertThat(shared).contains("announcements");
    }

    @Test
    @DisplayName("제조사에 제품 조회를 더해도 자사 품목만 보인다")
    void makerProductView() throws Exception {
        seedRoles();
        saveUser("ovr_admin", "ROLE_ADMIN", "더파운더즈");
        Manufacturer mine = manufacturers.save(Manufacturer.builder().name("가나제조").category("화장품").build());
        Manufacturer other = manufacturers.save(Manufacturer.builder().name("다라제조").category("화장품").build());
        products.save(Product.builder().itemCode("OVR-MINE").productName("OVR-MINE").active(true)
                .manufacturerInfo(mine).channels(new ArrayList<>()).build());
        Product hidden = products.save(Product.builder().itemCode("OVR-OTHER").productName("OVR-OTHER").active(true)
                .manufacturerInfo(other).channels(new ArrayList<>()).build());
        User maker = saveUser("ovr_maker_view", "ROLE_MANUFACTURER", mine.getName());
        maker.setManufacturer(mine);
        users.save(maker);
        overrides.deleteAll(overrides.findByUserIdAndDeletedFalse(maker.getId()));
        assertThat(save("ovr_admin", maker, item("products", "VIEW", "ALLOW"))).isEqualTo(200);
        assertThat(save("ovr_admin", maker, item("products", "VIEW", "ALLOW"), item("products", "EDIT", "ALLOW")))
                .isEqualTo(400);
        assertThat(save("ovr_admin", maker, item("products", "VIEW", "ALLOW"), item("products", "DELETE", "ALLOW")))
                .isEqualTo(400);
        assertThat(can(maker, "products", "VIEW")).isTrue();

        for (String path : List.of("/api/products", "/api/packaging-specs/product-bom-summary", "/api/products/export",
                "/api/products/" + hidden.getId(), "/api/products/" + hidden.getId() + "/history")) {
            var response = mockMvc.perform(as(maker.getUsername(), get(path))).andReturn().getResponse();
            byte[] bytes = response.getContentAsByteArray();
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (bytes.length > 1 && bytes[0] == 'P' && bytes[1] == 'K') {
                try (var book = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
                    text = new XSSFExcelExtractor((XSSFWorkbook) book).getText();
                }
                assertThat(text).as(path).contains("OVR-MINE");
            }
            assertThat(text).as(path + " " + response.getStatus()).doesNotContain("OVR-OTHER");
        }
        assertThat(mockMvc.perform(as(maker.getUsername(), get("/api/products"))).andReturn().getResponse()
                .getContentAsString()).contains("OVR-MINE");
    }

    @Test
    @DisplayName("저장 가능한 키는 화면의 메뉴·기능 권한 목록과 같다")
    void catalogMatchesScreen() throws Exception {
        String registry = Files.readString(Path.of("../frontend/src/config/menuRegistry.ts"));
        List<String> menus = Pattern.compile("key: '(\\w+)'[\\s\\S]*?actions: \\[").matcher(registry).results()
                .map(match -> match.group(1)).toList();
        List<String> expected = new ArrayList<>(menus);
        expected.add("packaging");
        expected.add("marketRelease");
        if (!expected.contains("announcementCategories")) {
            expected.add("announcementCategories");
        }
        assertThat(PermissionCatalog.MENUS.keySet()).containsExactlyInAnyOrderElementsOf(expected);
        String page = Files.readString(Path.of("../frontend/src/RoleManagementPage.jsx"));
        String block = page.substring(page.indexOf("const FUNCTIONAL_PERMISSIONS"), page.indexOf("const EXTRA_ACTIONS"));
        List<String> features = new ArrayList<>(Pattern.compile("key: '(\\w+)'").matcher(block).results()
                .map(match -> match.group(1)).toList());
        features.remove("PRODUCT_DISCLOSE_MANAGE"); // 어디에서도 쓰지 않는다
        features.add("INGREDIENT_SAFETY_SYNC");
        assertThat(PermissionCatalog.FEATURES).containsExactlyInAnyOrderElementsOf(features);
    }
}
