package com.example.ims.authz;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.service.RoleService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class PermissionFoundationTest extends AuthzTestBase {

    private static final String WRITE_PATHS = "/api/(products|packaging-specs|medical-devices)(/.*)?";

    @Autowired ManufacturerRepository manufacturers;
    @Autowired RoleService roleService;
    @Autowired ProductionAuditRepository audits;
    @Autowired com.example.ims.repository.ProductRepository products;
    @Autowired DataSource dataSource;
    @Autowired org.springframework.beans.factory.BeanFactory beans;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() {
        seedRoles();
    }

    private List<EndpointCatalog.Endpoint> endpoints() {
        return EndpointCatalog.endpoints(beans.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class));
    }

    private int status(String username, MockHttpServletRequestBuilder builder) {
        return send(username, builder).getResponse().getStatus();
    }

    private MvcResult send(String username, MockHttpServletRequestBuilder builder) {
        return rolledBack(() -> mockMvc.perform(as(username, builder)).andReturn());
    }

    /** 본문 검사는 권한 확인보다 먼저라, 검사를 받는 API 는 통과하는 본문을 넣는다. */
    private MockHttpServletRequestBuilder write(EndpointCatalog.Endpoint e) {
        MockHttpServletRequestBuilder builder = EndpointCatalog.build(e, name -> null);
        String named = "{\"itemCode\":\"PF-1\",\"productName\":\"PF-1\",\"manufacturer\":\"PF-제조\","
                + "\"deviceClassification\":\"CLASS_1\"}";
        if (e.pattern().startsWith("/api/medical-devices") || e.pattern().equals("/api/products")
                || e.pattern().equals("/api/products/{id}")) {
            builder.content(named);
        } else if (e.pattern().endsWith("/test-reports")) {
            builder.content("{\"reportName\":\"a\",\"fileName\":\"a.pdf\",\"filePath\":\"/uploads/a.pdf\",\"fileType\":\"application/pdf\"}");
        }
        return builder;
    }

    @Test
    @DisplayName("제조사 계정은 역할에 제품 권한이 있어도 제품 쓰기가 거부된다")
    void makerProductWrites() {
        Role maker = roles.findByRoleKey("ROLE_MANUFACTURER").orElseThrow();
        String menus = maker.getAllowedMenus();
        String perms = maker.getAllowedPermissions();
        saveRole("ROLE_MANUFACTURER",
                "{\"products\":[\"VIEW\",\"EDIT\",\"DELETE\"],\"medicalDevices\":[\"VIEW\",\"EDIT\",\"DELETE\"]}",
                "[\"PRODUCT_MASTER_MANAGE\"]");
        try {
            Manufacturer company = manufacturers.save(Manufacturer.builder().name("PF-제조").active(true).build());
            saveUser("pf_maker", "ROLE_MANUFACTURER", "PF-제조");
            saveDepartmentMaker("pf_deptmaker", "ROLE_QUALITY", "PF-제조", company);
            saveUser("pf_quality", "ROLE_QUALITY", "당사");

            List<EndpointCatalog.Endpoint> writes = endpoints().stream()
                    .filter(e -> !e.method().equals("GET") && e.pattern().matches(WRITE_PATHS))
                    // 읽기용 POST, 감리·제조사 화면이 함께 쓰는 업로드는 제외
                    .filter(e -> !e.pattern().endsWith("/aggregate-bom") && !e.pattern().equals("/api/products/upload"))
                    .toList();
            assertThat(writes.size()).isGreaterThanOrEqualTo(20);

            for (String account : List.of("pf_maker", "pf_deptmaker")) {
                List<String> passed = new ArrayList<>();
                for (EndpointCatalog.Endpoint e : writes) {
                    if (status(account, write(e)) != 403) passed.add(e.key());
                }
                assertThat(passed).as(account).isEmpty();
            }
            List<String> blocked = new ArrayList<>();
            for (EndpointCatalog.Endpoint e : writes) {
                if (e.pattern().contains("/restore") && e.pattern().startsWith("/api/products/")
                        || e.pattern().endsWith("/hard")) continue; // 관리자 고정
                // 이 둘은 원래부터 품질 담당자에게 열려 있지 않다
                if (e.pattern().endsWith("/master-common-specs/sync") || e.pattern().endsWith("/space-ratio-check")) continue;
                if (status("pf_quality", write(e)) == 403) blocked.add(e.key());
            }
            // 자료를 찾지 못해 403 으로 답하는 것은 없어야 한다
            assertThat(blocked).as("당사 계정").isEmpty();

            assertThat(authorities("pf_deptmaker")).isEqualTo(authorities("pf_maker"));
        } finally {
            saveRole("ROLE_MANUFACTURER", menus, perms);
        }
    }

    private List<String> authorities(String username) {
        return userDetailsService.loadUserByUsername(username).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).sorted().collect(Collectors.toList());
    }

    @Test
    @DisplayName("이미 제조사 역할인 계정은 부서가 제조사여도 그 역할을 그대로 쓴다")
    void customMakerRoleKept() {
        saveRole("ROLE_PF_CUSTOM_MANUFACTURER", "{\"quality\":[\"VIEW\"]}", "[]");
        Manufacturer company = manufacturers.save(Manufacturer.builder().name("PF-별도역할").active(true).build());
        saveDepartmentMaker("pf_custommaker", "ROLE_PF_CUSTOM_MANUFACTURER", "PF-별도역할", company);

        assertThat(authorities("pf_custommaker"))
                .containsExactly("MENU_QUALITY_VIEW", "ROLE_PF_CUSTOM_MANUFACTURER");
    }

    @Test
    @DisplayName("부서가 제조사인 영업 담당자는 자사의 공개된 생산감리만 본다")
    void manufacturerSalesAudits() {
        Manufacturer company = manufacturers.findByName("PF-영업제조").orElseGet(() ->
                manufacturers.save(Manufacturer.builder().name("PF-영업제조").active(true).build()));
        saveDepartmentMaker("pf_makersales", "ROLE_SALES", "PF-영업제조", company);

        String body = rolledBack(() -> {
            for (String code : List.of("PF-OWN-OPEN", "PF-OWN-CLOSED", "PF-OTHER-OPEN")) {
                products.save(com.example.ims.entity.Product.builder().itemCode(code).productName(code).active(true).build());
            }
            audits.save(audit("PF-OWN-OPEN", "PF-영업제조", true));
            audits.save(audit("PF-OWN-CLOSED", "PF-영업제조", false));
            audits.save(audit("PF-OTHER-OPEN", "PF-타사", true));
            return mockMvc.perform(as("pf_makersales", get("/api/production-audits?all=true")))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        });

        assertThat(body).contains("PF-OWN-OPEN").doesNotContain("PF-OWN-CLOSED", "PF-OTHER-OPEN");
        assertThat(authorities("pf_makersales")).contains("ROLE_MANUFACTURER").doesNotContain("ROLE_SALES");
    }

    private static ProductionAudit audit(String code, String manufacturer, boolean disclosed) {
        ProductionAudit audit = new ProductionAudit();
        audit.setItemCode(code);
        audit.setProductName(code);
        audit.setManufacturerName(manufacturer);
        audit.setStatus("APPROVED");
        audit.setDisclosed(disclosed);
        audit.setUploadDate(LocalDateTime.now());
        return audit;
    }

    @Test
    @DisplayName("관리자 고정 API 는 역할에 어떤 권한이 있어도 거부된다")
    void adminOnly() throws Exception {
        String all = "[\"VIEW\",\"EDIT\",\"DELETE\",\"APPROVE\",\"SEND_MAIL\",\"EXPORT\",\"SIGN\"]";
        String menus = java.util.stream.Stream.of("users", "roles", "logs", "approvalDocTypes", "approvalTemplates",
                        "approvalNotificationRules", "products", "manufacturers", "systemSettings", "trashBin")
                .map(m -> "\"" + m + "\":" + all).collect(Collectors.joining(",", "{", "}"));
        saveRole("ROLE_PF_ALL", menus, "[\"GRID_SYSTEM_LEGEND_MANAGE\",\"PRODUCT_MASTER_MANAGE\",\"POLICY_MANAGE\"]");
        saveUser("pf_all", "ROLE_PF_ALL", "당사");

        var rules = EndpointCatalog.matrix();
        List<String> checked = new ArrayList<>();
        List<String> passed = new ArrayList<>();
        for (EndpointCatalog.Endpoint e : endpoints()) {
            var rule = rules.get(e.key());
            if (rule == null || !rule.permission().equals("ADMIN_ONLY") || !rule.allow().isEmpty()) continue;
            MvcResult result = send("pf_all", EndpointCatalog.build(e, name -> null));
            // 본문 검사에서 먼저 걸리는 API 는 ValidBodyAccessMatrixTest 가 확인한다
            if (result.getResolvedException() instanceof MethodArgumentNotValidException) continue;
            checked.add(e.key());
            if (result.getResponse().getStatus() != 403) passed.add(e.key());
        }
        assertThat(checked.size()).isGreaterThanOrEqualTo(30);
        assertThat(passed).isEmpty();
    }

    @Test
    @DisplayName("관리자 계정의 잠금 해제·인증 처리는 시스템 관리자만 한다")
    void adminTargets() {
        saveUser("pf_sales_mgr", "ROLE_RESPONSIBLE_SALES", "당사");
        User admin = saveUser("pf_admin", "ROLE_ADMIN", "당사");
        User normal = saveUser("pf_normal", "ROLE_USER", "당사");

        assertThat(status("pf_sales_mgr", put("/api/admin/users/" + admin.getId() + "/unlock"))).isEqualTo(403);
        assertThat(status("pf_sales_mgr", post("/api/admin/users/" + admin.getId() + "/verify-email-manual"))).isEqualTo(403);
        assertThat(status("pf_sales_mgr", post("/api/admin/users/" + admin.getId() + "/resend-verification"))).isEqualTo(403);
        assertThat(status("pf_sales_mgr", put("/api/admin/users/" + normal.getId() + "/unlock"))).isEqualTo(200);
        assertThat(status("pf_admin", put("/api/admin/users/" + admin.getId() + "/unlock"))).isEqualTo(200);
    }

    @Test
    @DisplayName("표 범례 권한만으로는 범례가 아닌 설정을 바꿀 수 없다")
    void legendSettings() {
        saveRole("ROLE_PF_LEGEND", "{}", "[\"GRID_SYSTEM_LEGEND_MANAGE\"]");
        saveUser("pf_legend", "ROLE_PF_LEGEND", "당사");
        String body = "{\"value\":\"x\"}";

        assertThat(status("pf_legend", post("/api/system-settings/PF_OTHER").contentType("application/json").content(body)))
                .isEqualTo(403);
        assertThat(status("pf_legend", delete("/api/system-settings/PF_OTHER"))).isEqualTo(403);
        assertThat(status("pf_legend", post("/api/system-settings/GRID_SYSTEM_LEGENDS_pf")
                .contentType("application/json").content(body))).isEqualTo(200);
        assertThat(status("pf_legend", delete("/api/system-settings/GRID_SYSTEM_LEGENDS_pf"))).isEqualTo(200);
    }

    @Test
    @DisplayName("역할에는 정해진 권한 키만 저장한다")
    void storableKeys() {
        rolledBack(() -> {
            for (String perms : List.of("[\"ROLE_ADMIN\"]", "[\"role_admin\"]", "[\"NO_SUCH_KEY\"]", "ALL")) {
                assertThatThrownBy(() -> roleService.createRole(newRole("ROLE_PF_BAD", "{}", perms), "pf"))
                        .isInstanceOf(IllegalArgumentException.class);
            }
            for (String menus : List.of("{\"products\":[\"EDIT\"]}", "{\"products\":[\"DELETE\"]}")) {
                assertThatThrownBy(() -> roleService.createRole(newRole("ROLE_PF_MANUFACTURER", menus, "[]"), "pf"))
                        .isInstanceOf(IllegalArgumentException.class);
            }
            assertThatThrownBy(() -> roleService.createRole(
                    newRole("ROLE_PF_MANUFACTURER", "{}", "[\"PRODUCT_MASTER_MANAGE\"]"), "pf"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(roleService.createRole(newRole("ROLE_PF_MANUFACTURER", "{\"products\":[\"VIEW\"]}", "[]"), "pf")
                    .getId()).isNotNull();

            // 전부터 저장돼 있던 값은 남겨 둘 수 있다
            Role legacy = saveRole("ROLE_PF_LEGACY", "{}", "[\"OLD_KEY\"]");
            roleService.updateRole(legacy.getId(), newRole("ROLE_PF_LEGACY", "{}", "[\"OLD_KEY\",\"MANAGE_CAPA\"]"), "pf");
            return null;
        });
        permissionService.invalidateCache();
    }

    private static Role newRole(String key, String menus, String perms) {
        return Role.builder().roleKey(key).displayName(key).allowedMenus(menus).allowedPermissions(perms).build();
    }

    @Test
    @DisplayName("V197 은 다시 적용해도 같고 기존 칸을 바꾸지 않는다")
    void actionColumns() throws Exception {
        Map<String, String> before = menusByRole();
        String sql = new String(new ClassPathResource("db/migration/V197__add_permission_action_columns.sql")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").replaceAll("(?m)^--.*$", "");
        try {
            apply(sql);
            Map<String, String> once = menusByRole();
            apply(sql);
            assertThat(menusByRole()).isEqualTo(once);

            for (String key : before.keySet()) {
                // V197 은 객체 형식 메뉴만 다룬다.
                if (before.get(key) == null || !before.get(key).trim().startsWith("{")) continue;
                var old = parse(before.get(key));
                var now = parse(once.get(key));
                for (var entry : old.entrySet()) {
                    assertThat(now.get(entry.getKey())).as(key + " " + entry.getKey()).containsAll(entry.getValue());
                }
                for (var entry : now.entrySet()) {
                    List<String> added = new ArrayList<>(entry.getValue());
                    added.removeAll(old.getOrDefault(entry.getKey(), List.of()));
                    assertThat(added).as(key + " " + entry.getKey()).doesNotContain("VIEW", "EDIT", "DELETE").doesNotHaveDuplicates();
                }
            }
            assertThat(parse(once.get("ROLE_QUALITY")).get("ncrManagement")).contains("APPROVE");
            assertThat(parse(once.get("ROLE_RESPONSIBLE_SALES")).get("ncrManagement")).contains("APPROVE");
            assertThat(parse(once.get("ROLE_DEVICE")).get("officialRecords")).contains("SIGN");
            assertThat(parse(once.get("ROLE_MANUFACTURER")).get("claims")).contains("EXPORT").doesNotContain("SEND_MAIL");
        } finally {
            before.forEach((key, menus) -> jdbc.update("UPDATE roles SET allowed_menus = ? WHERE role_key = ?", menus, key));
            permissionService.invalidateCache();
        }
    }

    private void apply(String sql) {
        for (String statement : sql.split(";\n")) {
            if (!statement.trim().isEmpty()) jdbc.execute(statement.trim());
        }
    }

    private Map<String, String> menusByRole() {
        return jdbc.queryForList("SELECT role_key, allowed_menus FROM roles WHERE allowed_menus IS NOT NULL").stream()
                .collect(Collectors.toMap(r -> (String) r.get("role_key"), r -> String.valueOf(r.get("allowed_menus"))));
    }

    private Map<String, List<String>> parse(String menus) throws Exception {
        return json.readValue(menus, new TypeReference<>() {
        });
    }
}
