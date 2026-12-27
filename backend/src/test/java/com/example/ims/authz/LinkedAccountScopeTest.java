package com.example.ims.authz;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.StoredFile;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.StoredFileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 제조사에 연결된 계정의 판정: 당사 연결과 시스템 관리자는 사내, 그 밖은 제조사. */
class LinkedAccountScopeTest extends AuthzTestBase {

    private static final String HQ = "더파운더즈";

    @Autowired ManufacturerRepository manufacturers;
    @Autowired StoredFileRepository files;
    @Autowired ProductionAuditRepository audits;
    @Autowired com.example.ims.repository.DepartmentRepository departments;
    @Autowired com.example.ims.repository.ProductRepository products;

    private Manufacturer maker;
    private Manufacturer other;

    @BeforeEach
    void setUp() {
        seedRoles();
        maker = manufacturer("연결판정제조A");
        other = manufacturer("연결판정제조B");
        linked("lk_sales", "ROLE_SALES", maker);
        linked("lk_hq", "ROLE_QUALITY", manufacturer("(주)" + HQ));
        linked("lk_admin", "ROLE_ADMIN", maker);
    }

    private Manufacturer manufacturer(String name) {
        return manufacturers.findByName(name)
                .orElseGet(() -> manufacturers.save(Manufacturer.builder().name(name).active(true).build()));
    }

    private void linked(String username, String role, Manufacturer manufacturer) {
        User user = saveUser(username, role, HQ);
        user.setDepartment("영업");
        user.setManufacturer(manufacturer);
        users.save(user);
    }

    private boolean makerRole(String username) {
        return userDetailsService.loadUserByUsername(username).getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_MANUFACTURER"));
    }

    @Test
    @DisplayName("연결 계정의 권한은 당사 연결과 관리자를 빼고 제조사 역할이다")
    void effectiveRole() {
        assertTrue(makerRole("lk_sales"));
        assertFalse(makerRole("lk_hq"));
        assertFalse(makerRole("lk_admin"));
    }

    @Test
    @DisplayName("연결 계정은 다른 제조사 파일을 받지 못하고 당사 연결 사내 계정은 받는다")
    void files() throws Exception {
        if (files.findOwnerId("lk/other.png") == null) {
            files.save(StoredFile.builder().filePath("lk/other.png").fileName("other.png")
                    .fileData(new byte[] { 1 }).manufacturerId(other.getId()).build());
        }
        assertEquals(403, status("lk_sales", "/uploads/lk/other.png"));
        assertEquals(200, status("lk_hq", "/uploads/lk/other.png"));
        assertEquals(200, status("lk_admin", "/uploads/lk/other.png"));
    }

    @Test
    @DisplayName("생산감리: 당사 연결 사내 계정과 관리자는 다른 제조사 건을 보고 연결 계정은 보지 못한다")
    void productionAudits() {
        rolledBack(() -> {
            products.save(com.example.ims.entity.Product.builder().itemCode("LK-1").productName("LK product")
                    .manufacturerInfo(other).active(true).build());
            ProductionAudit audit = new ProductionAudit();
            audit.setItemCode("LK-1");
            audit.setProductName("LKMARK");
            audit.setManufacturerName(other.getName());
            audit.setStatus("APPROVED");
            audit.setDisclosed(true);
            audit.setUploadDate(LocalDateTime.now());
            audits.saveAndFlush(audit);
            assertTrue(body("lk_hq", "/api/production-audits").contains("LKMARK"));
            assertTrue(body("lk_admin", "/api/production-audits").contains("LKMARK"));
            assertFalse(body("lk_sales", "/api/production-audits").contains("LKMARK"));
            return List.of();
        });
    }

    @Test
    @DisplayName("연결 계정의 부서 API 는 계정 회사명이 아니라 연결된 제조사를 따른다")
    void departmentsFollowLink() {
        rolledBack(() -> {
            departments.save(com.example.ims.entity.Department.builder()
                    .companyName(maker.getName()).code("LK-M").name("LKDEPT-MAKER").isActive(true).build());
            departments.saveAndFlush(com.example.ims.entity.Department.builder()
                    .companyName(HQ).code("LK-H").name("LKDEPT-HQ").isActive(true).build());
            String listed = body("lk_sales", "/api/departments?companyName=" + HQ);
            assertTrue(listed.contains("LKDEPT-MAKER"), listed);
            assertFalse(listed.contains("LKDEPT-HQ"), listed);
            return List.of();
        });
    }

    @Test
    @DisplayName("당사 이름의 제조사는 시스템 관리자만 등록하거나 그 이름으로 바꾼다")
    void headquartersNameIsAdminOnly() {
        saveRole("ROLE_LK_EDITOR", "{\"manufacturers\":[\"VIEW\",\"EDIT\"]}", "[]");
        saveUser("lk_editor", "ROLE_LK_EDITOR", HQ);
        rolledBack(() -> {
            String created = "{\"name\":\"" + HQ + " 주식회사\"}";
            assertEquals(403, send("lk_editor", post("/api/manufacturers"), created));
            String renamed = "{\"name\":\"주식회사 " + HQ + "\"}";
            assertEquals(403, send("lk_editor", put("/api/manufacturers/" + maker.getId()), renamed));
            assertEquals(200, send("lk_admin", put("/api/manufacturers/" + other.getId()), renamed));
            return List.of();
        });
    }

    private int send(String username,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String json)
            throws Exception {
        return mockMvc.perform(as(username,
                request.contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(json)))
                .andReturn().getResponse().getStatus();
    }

    private int status(String username, String path) throws Exception {
        return mockMvc.perform(as(username, get(path))).andReturn().getResponse().getStatus();
    }

    private String body(String username, String path) throws Exception {
        return mockMvc.perform(as(username, get(path))).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
