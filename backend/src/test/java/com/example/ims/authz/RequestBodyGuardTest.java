package com.example.ims.authz;

import com.example.ims.entity.Brand;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.entity.AuditTemplate;
import com.example.ims.entity.MasterPackagingMaterial;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 본문의 번호·삭제 표시는 받지 않는다. 포장사양 저장은 제품 편집 칸, 업체명 검색은 업체명 표시 권한을 본다. */
class RequestBodyGuardTest extends AuthzTestBase {

    @Autowired EntityManager em;

    /** 배열 형식 메뉴 역할은 다른 테스트가 읽지 않도록 지운다. */
    @org.junit.jupiter.api.AfterEach
    void removeArrayMenuRoles() {
        for (String name : new String[] {"rb_pack", "rb_novendor"}) {
            users.findByUsername(name).ifPresent(users::delete);
        }
        for (String key : new String[] {"ROLE_RB_PACK", "ROLE_RB_NOVENDOR"}) {
            roles.findByRoleKey(key).ifPresent(roles::delete);
        }
        permissionService.invalidateCache();
    }

    @BeforeEach
    void setUp() {
        seedRoles();
        saveUser("rb_admin", "ROLE_ADMIN", "더파운더즈");
    }

    @Test
    @DisplayName("등록 본문의 번호로 다른 행을 덮어쓰지 않는다")
    void createIgnoresId() {
        rolledBack(() -> {
            Brand stored = Brand.builder().name("RB-기존").build();
            em.persist(stored);
            em.flush();
            perform("rb_admin", post("/api/brands"), "{\"id\":" + stored.getId() + ",\"name\":\"RB-신규\"}");
            assertEquals("RB-기존", jdbc.queryForObject("SELECT name FROM brands WHERE id = ?", String.class, stored.getId()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM brands WHERE name = 'RB-신규'", Integer.class));
            return null;
        });
    }

    @Test
    @DisplayName("제조사·제조사 감리 수정 본문의 삭제 표시는 저장하지 않는다")
    void updateKeepsDeletedFlag() {
        rolledBack(() -> {
            Manufacturer maker = Manufacturer.builder().name("RB-제조").active(true).build();
            em.persist(maker);
            AuditTemplate template = AuditTemplate.builder().classificationName("RB-양식").build();
            em.persist(template);
            ManufacturerAudit audit = ManufacturerAudit.builder().template(template).manufacturer(maker)
                    .auditDate(LocalDate.of(2026, 1, 2)).auditType("정기").build();
            em.persist(audit);
            em.flush();

            assertEquals(200, perform("rb_admin", put("/api/manufacturers/{id}", maker.getId()),
                    "{\"name\":\"RB-제조\",\"deleted\":true}"));
            assertEquals(200, perform("rb_admin", put("/api/manufacturer-audits/{id}", audit.getId()),
                    "{\"manufacturer\":{\"id\":" + maker.getId() + "},\"template\":{\"id\":" + template.getId()
                            + "},\"auditDate\":\"2026-01-02\",\"auditType\":\"정기\",\"deleted\":true}"));
            em.flush();
            assertEquals(false, jdbc.queryForObject("SELECT is_deleted FROM manufacturers WHERE id = ?", Boolean.class, maker.getId()));
            assertEquals(false, jdbc.queryForObject("SELECT is_deleted FROM manufacturer_audits WHERE id = ?", Boolean.class, audit.getId()));
            return null;
        });
    }

    @Test
    @DisplayName("포장사양 저장·이미지 삭제는 제품 편집 칸이 있어야 한다")
    void packagingNeedsProductEdit() {
        saveRole("ROLE_RB_PACK", "[{\"id\":\"packagingTemplates\",\"actions\":[\"VIEW\",\"EDIT\",\"DELETE\"]}]",
                "[\"MENU_PACKAGING_EDIT\"]");
        saveUser("rb_pack", "ROLE_RB_PACK", "더파운더즈");
        assertEquals(403, perform("rb_pack", post("/api/packaging-specs"), "{}"));
        assertEquals(403, perform("rb_pack", post("/api/packaging-specs/save-full"), "{}"));
        assertEquals(403, perform("rb_pack", delete("/api/packaging-specs/method-images/{id}", 999999), ""));
    }

    @Test
    @DisplayName("업체명을 못 보는 계정의 업체명 검색 조건은 쓰지 않는다")
    void vendorSearchNeedsVendorView() {
        saveRole("ROLE_RB_NOVENDOR", "[{\"id\":\"products\",\"actions\":[\"VIEW\"]}]", "[]");
        saveUser("rb_novendor", "ROLE_RB_NOVENDOR", "더파운더즈");
        rolledBack(() -> {
            MasterPackagingMaterial material = MasterPackagingMaterial.builder().bomCode("RB-BOM-1")
                    .componentName("RB부자재").manufacturer("RB업체").build();
            em.persist(material);
            em.flush();
            String hit = mockMvc.perform(as("rb_novendor",
                    get("/api/admin/master-data/materials/search").param("manufacturer", "없는업체").param("bomCode", "RB-BOM-1")))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertTrue(hit.contains("RB-BOM-1"), hit);
            return null;
        });
    }

    private int perform(String username, MockHttpServletRequestBuilder builder, String body) {
        try {
            return mockMvc.perform(as(username, builder.contentType(MediaType.APPLICATION_JSON).content(body)))
                    .andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
