package com.example.ims.authz;

import com.example.ims.ReferenceRoleSeed;
import com.example.ims.entity.AuditTemplate;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.AuditTemplateRepository;
import com.example.ims.repository.ManufacturerAuditRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductionAuditRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 생산감리·정기 감사·점검항목·제조사 정보·분류의 칸 켬/끔과 자사 자료 범위. */
class AuditCellToggleTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_AUDIT";
    private static final String MAKER = "ROLE_PF_AUDIT_MANUFACTURER";
    private static final String PA = "/api/production-audits";
    private static final String MA = "/api/manufacturer-audits";

    /** 칸 | 제조사에게도 열리는지 | API 목록 */
    private static final String[][] CELLS = {
            {"qualityPhotoAudit:VIEW", "maker", "GET " + PA, "GET " + PA + "/pending"},
            {"qualityPhotoAudit:EDIT", "", "POST " + PA, "PUT " + PA + "/{id}"},
            {"qualityPhotoAudit:DELETE", "", "DELETE " + PA + "/{id}"},
            {"qualityPhotoAudit:SEND_MAIL", "", "GET " + PA + "/{id}/email-preview", "POST " + PA + "/{id}/send-email"},
            {"qualityPhotoAudit:EXPORT", "maker", "GET " + PA + "/export"},
            {"manufacturerAudits:VIEW", "maker", "GET " + MA + "/search"},
            {"manufacturerAudits:EDIT", "", "POST " + MA, "PUT " + MA + "/{id}", "POST " + MA + "/upload-photo"},
            {"manufacturerAudits:DELETE", "", "DELETE " + MA + "/{id}"},
            {"manufacturerAudits:EXPORT", "maker", "GET " + MA + "/export/excel"},
            {"manufacturerAuditItems:VIEW", "maker", "GET /api/audit-templates", "GET /api/audit-templates/{id}"},
            {"manufacturerAuditItems:EDIT", "", "POST /api/audit-templates"},
            {"manufacturerAuditItems:DELETE", "", "DELETE /api/audit-templates/{id}"},
            {"manufacturers:EDIT", "", "POST /api/manufacturers", "PUT /api/manufacturers/{id}"},
            {"manufacturers:DELETE", "", "DELETE /api/manufacturers/{id}"},
            {"manufacturerCategories:EDIT", "", "POST /api/manufacturer-categories", "PUT /api/manufacturer-categories/{id}"},
            {"manufacturerCategories:DELETE", "", "DELETE /api/manufacturer-categories/{id}"},
    };

    @Autowired BeanFactory beans;
    @Autowired ManufacturerRepository manufacturers;
    @Autowired ManufacturerAuditRepository manufacturerAudits;
    @Autowired ProductRepository products;
    @Autowired ProductionAuditRepository productionAudits;
    @Autowired AuditTemplateRepository templates;

    private String tag;
    private Manufacturer mine;
    private Manufacturer similar;
    private AuditTemplate template;

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(ROLE, "{}", "[]");
        saveRole(MAKER, "{}", "[]");
        tag = "AU" + UUID.randomUUID().toString().substring(0, 8);
        mine = manufacturers.save(Manufacturer.builder().name(tag + "코스").email("mine@example.com").active(true).build());
        similar = manufacturers.save(Manufacturer.builder().name(tag + "코스메틱").active(true).build());
        template = templates.save(AuditTemplate.builder().classificationName(tag).build());
        saveUser("pf_audit", ROLE, "당사");
        saveUser(tag + "_maker", MAKER, mine.getName());
    }

    @Test
    @DisplayName("칸을 켜면 통과하고 끄면 거부되며 제조사에게 열리는 칸은 정해져 있다")
    void cells() {
        Map<String, EndpointCatalog.Endpoint> endpoints = EndpointCatalog
                .endpoints(beans.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)).stream()
                .collect(Collectors.toMap(e -> e.method() + " " + e.pattern().replaceAll(":[^}]*\\}", "}"), e -> e, (a, b) -> a));
        List<String> wrong = new ArrayList<>();
        for (String[] cell : CELLS) {
            String[] box = cell[0].split(":");
            String json = "{\"" + box[0] + "\":[\"" + box[1] + "\"]}";
            for (int i = 2; i < cell.length; i++) {
                EndpointCatalog.Endpoint e = endpoints.get(cell[i]);
                assertThat(e).as(cell[i]).isNotNull();

                saveRole(ROLE, "{}", "[]");
                MvcResult off = send("pf_audit", e);
                // 본문 검사가 권한 확인보다 먼저인 API 는 ValidBodyAccessMatrixTest 가 확인한다
                if (off.getResolvedException() instanceof MethodArgumentNotValidException) {
                    continue;
                }
                saveRole(ROLE, json, "[]");
                saveRole(MAKER, json, "[]");
                if (off.getResponse().getStatus() != 403) wrong.add("끔인데 통과 " + cell[i]);
                if (send("pf_audit", e).getResponse().getStatus() == 403) wrong.add("켬인데 거부 " + cell[i]);
                boolean makerDenied = send(tag + "_maker", e).getResponse().getStatus() == 403;
                if (makerDenied == !cell[1].isEmpty()) wrong.add("제조사 " + cell[i]);
            }
        }
        assertThat(wrong).isEmpty();
    }

    @Test
    @DisplayName("정기 감사 목록·내려받기: 제조사에게는 이름이 비슷한 회사의 감사가 섞이지 않는다")
    void manufacturerAuditScope() throws Exception {
        audit(mine);
        audit(similar);
        saveRole(MAKER, "{\"manufacturerAudits\":[\"VIEW\",\"EXPORT\"]}", "[]");
        saveRole(ROLE, "{\"manufacturerAudits\":[\"VIEW\"]}", "[]");

        assertThat(body(tag + "_maker", get(MA + "/search"))).contains(mine.getName()).doesNotContain(similar.getName());
        assertThat(body("pf_audit", get(MA + "/search"))).contains(mine.getName(), similar.getName());
        assertThat(excel(tag + "_maker", get(MA + "/export/excel")))
                .contains(mine.getName()).doesNotContain(similar.getName());
    }

    @Test
    @DisplayName("정기 감사 등록은 항상 새 감사를 만든다")
    void createMakesNewAudit() throws Exception {
        ManufacturerAudit stored = audit(mine);
        saveRole(ROLE, "{\"manufacturerAudits\":[\"EDIT\"]}", "[]");
        long before = manufacturerAudits.count();
        String request = "{\"id\":" + stored.getId() + ",\"template\":{\"id\":" + template.getId() + "},\"manufacturer\":{\"id\":" + mine.getId() + "},\"auditDate\":\"2026-01-02\",\"auditType\":\"비정기\"}";

        assertThat(status("pf_audit", json(post(MA), request))).isEqualTo(200);
        assertThat(manufacturerAudits.count()).isEqualTo(before + 1);
        assertThat(manufacturerAudits.findById(stored.getId()).orElseThrow().getAuditType()).isEqualTo("정기");
    }

    @Test
    @DisplayName("생산감리: 당사 영업은 칸을 켜면 전체를, 제조사 소속 영업과 제조사는 자사 공개 건만 본다")
    void productionAuditScope() throws Exception {
        String open = productionAudit(mine, "-OPEN", true).getItemCode();
        ProductionAudit hidden = productionAudit(mine, "-HIDE", false);
        String other = productionAudit(similar, "-OTHER", true).getItemCode();
        String boxes = "{\"qualityPhotoAudit\":[\"VIEW\",\"EXPORT\"]}";
        saveRole("ROLE_SALES", boxes, "[]");
        saveRole(MAKER, boxes, "[]");
        saveUser(tag + "_sales", "ROLE_SALES", "당사");
        saveUser(tag + "_msales", "ROLE_SALES", mine.getName());
        User linked = saveUser(tag + "_linked", "ROLE_SALES", "당사");
        linked.setManufacturer(mine);
        users.save(linked);
        try {
            String all = body(tag + "_sales", get(PA + "?all=true"));
            assertThat(all).contains(open, hidden.getItemCode(), other);
            assertThat(status(tag + "_sales", get(PA + "/{id}", hidden.getId()))).isEqualTo(200);
            assertThat(excel(tag + "_sales", get(PA + "/export?all=true"))).contains(hidden.getItemCode(), other);

            for (String account : List.of(tag + "_msales", tag + "_linked", tag + "_maker")) {
                assertThat(body(account, get(PA + "?all=true"))).as(account)
                        .contains(open).doesNotContain(hidden.getItemCode(), other);
                assertThat(status(account, get(PA + "/{id}", hidden.getId()))).as(account).isNotEqualTo(200);
                assertThat(excel(account, get(PA + "/export?all=true"))).as(account)
                        .contains(open).doesNotContain(hidden.getItemCode(), other);
                assertThat(status(account, get(PA + "/packaging-context/{code}", other))).as(account).isEqualTo(404);
                assertThat(status(account, get(PA + "/packaging-context/{code}", hidden.getItemCode())))
                        .as(account).isEqualTo(404);
            }
            assertThat(status(tag + "_linked", get(PA + "/{id}/history", hidden.getId()))).isNotEqualTo(200);
        } finally {
            // 기준 역할의 기본값으로 되돌린다
            roles.delete(roles.findByRoleKey("ROLE_SALES").orElseThrow());
            ReferenceRoleSeed.apply(jdbc);
            permissionService.invalidateCache();
        }
    }

    @Test
    @DisplayName("공개 전환과 비공개 감리 메일 발송은 공개 관리 권한이 필요하다")
    void disclosureNeedsPermission() throws Exception {
        ProductionAudit hidden = productionAudit(mine, "-MAIL", false);
        String boxes = "{\"qualityPhotoAudit\":[\"EDIT\",\"SEND_MAIL\"]}";
        String mail = "{\"toEmail\":\"mine@example.com\",\"subject\":\"s\",\"body\":\"b\"}";

        saveRole(ROLE, boxes, "[]");
        assertThat(status("pf_audit", json(patch(PA + "/pending/{code}/disclosure", hidden.getItemCode()),
                "{\"isDisclosed\":true}")))
                .isEqualTo(403);
        assertThat(status("pf_audit", json(post(PA + "/{id}/send-email", hidden.getId()), mail))).isEqualTo(403);
        assertThat(productionAudits.findById(hidden.getId()).orElseThrow().isDisclosed()).isFalse();

        saveRole(ROLE, boxes, "[\"AUDIT_DISCLOSE_MANAGE\"]");
        assertThat(status("pf_audit", json(post(PA + "/{id}/send-email", hidden.getId()), mail))).isEqualTo(200);
        assertThat(productionAudits.findById(hidden.getId()).orElseThrow().isDisclosed()).isTrue();
    }

    @Test
    @DisplayName("V199: 관리자 외 역할의 제조사·클레임 삭제 칸은 저장 순서와 관계없이 빠진다")
    void manufacturerDeleteRemovedInAnyOrder() throws Exception {
        String sql;
        try (var in = getClass().getResourceAsStream(
                "/db/migration/V199__connect_product_quality_permissions.sql")) {
            String script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            sql = script.substring(script.lastIndexOf("UPDATE roles SET allowed_menus = SUBSTRING(allowed_menus, 1, "));
            sql = sql.substring(0, sql.indexOf(';'));
        }
        String[][] cases = {
                {"{\"manufacturers\":[\"DELETE\",\"VIEW\"],\"brands\":[\"DELETE\"]}",
                        "{\"manufacturers\":[\"VIEW\"],\"brands\":[\"DELETE\"]}"},
                {"{\"manufacturers\":[\"VIEW\",\"DELETE\",\"EDIT\"]}", "{\"manufacturers\":[\"VIEW\",\"EDIT\"]}"},
                {"{\"brands\":[\"VIEW\"],\"manufacturers\":[\"VIEW\",\"DELETE\"]}",
                        "{\"brands\":[\"VIEW\"],\"manufacturers\":[\"VIEW\"]}"},
                {"{\"manufacturers\":[\"DELETE\"],\"manufacturerCategories\":[\"DELETE\"]}",
                        "{\"manufacturers\":[],\"manufacturerCategories\":[\"DELETE\"]}"},
                {"{\"brands\":[\"DELETE\"]}", "{\"brands\":[\"DELETE\"]}"},
        };
        List<Role> saved = new ArrayList<>();
        for (int i = 0; i < cases.length; i++) {
            saved.add(saveRole(tag + "_ORDER" + i, cases[i][0], "[]"));
        }
        Role admin = roles.findByRoleKey("ROLE_ADMIN").orElseThrow();
        String adminMenus = admin.getAllowedMenus();
        jdbc.update(sql);
        for (int i = 0; i < cases.length; i++) {
            assertThat(jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class,
                    saved.get(i).getRoleKey())).isEqualTo(cases[i][1]);
        }
        assertThat(jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = 'ROLE_ADMIN'", String.class))
                .isEqualTo(adminMenus);
        saved.forEach(roles::delete);

        String script2;
        try (var in = getClass().getResourceAsStream(
                "/db/migration/V199__connect_product_quality_permissions.sql")) {
            script2 = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int claimsAt = script2.indexOf("SUBSTRING(allowed_menus, 1, POSITION('\"claims\":['");
        assertThat(claimsAt).isPositive();
        String claimsSql = script2.substring(script2.lastIndexOf("UPDATE roles", claimsAt));
        Role claimsRole = saveRole(tag + "_CLAIMS", "{\"claims\":[\"DELETE\",\"VIEW\"],\"brands\":[\"DELETE\"]}", "[]");
        jdbc.update(claimsSql.substring(0, claimsSql.indexOf(';')));
        assertThat(jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class,
                claimsRole.getRoleKey())).isEqualTo("{\"claims\":[\"VIEW\"],\"brands\":[\"DELETE\"]}");
        roles.delete(claimsRole);
    }

    private ManufacturerAudit audit(Manufacturer manufacturer) {
        return manufacturerAudits.save(ManufacturerAudit.builder().manufacturer(manufacturer).template(template)
                .auditDate(LocalDate.now()).auditType("정기").build());
    }

    private ProductionAudit productionAudit(Manufacturer manufacturer, String suffix, boolean disclosed) {
        String code = tag + suffix;
        products.save(Product.builder().itemCode(code).productName(code).manufacturerInfo(manufacturer)
                .manufacturer(manufacturer.getName()).photoAuditDisclosed(disclosed).active(true).build());
        ProductionAudit audit = new ProductionAudit();
        audit.setItemCode(code);
        audit.setProductName(code);
        audit.setManufacturerName(manufacturer.getName());
        audit.setUploadDate(LocalDateTime.now());
        audit.setStatus("SUBMITTED");
        audit.setDisclosed(disclosed);
        return productionAudits.save(audit);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MvcResult send(String username, EndpointCatalog.Endpoint e) {
        return rolledBack(() -> mockMvc.perform(as(username, EndpointCatalog.build(e, name -> null))).andReturn());
    }

    private MvcResult perform(String username, MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(as(username, builder)).andReturn();
    }

    private int status(String username, MockHttpServletRequestBuilder builder) throws Exception {
        return perform(username, builder).getResponse().getStatus();
    }

    private String body(String username, MockHttpServletRequestBuilder builder) throws Exception {
        return perform(username, builder).getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String excel(String username, MockHttpServletRequestBuilder builder) throws Exception {
        byte[] bytes = perform(username, builder).getResponse().getContentAsByteArray();
        StringBuilder text = new StringBuilder();
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            book.forEach(sheet -> sheet.forEach(row -> row.forEach(cell -> text.append(cell).append('\n'))));
        }
        return text.toString();
    }
}
