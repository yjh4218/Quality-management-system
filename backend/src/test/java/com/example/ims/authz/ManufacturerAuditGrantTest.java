package com.example.ims.authz;

import com.example.ims.entity.ApprovalDocType;
import com.example.ims.entity.AuditTemplate;
import com.example.ims.entity.Manufacturer;
import com.example.ims.repository.ApprovalDocTypeRepository;
import com.example.ims.repository.ApprovalDocumentRepository;
import com.example.ims.repository.AuditTemplateRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 제조사 Audit 의 조회·수정 칸은 책임판매·품질 역할의 기본값이다. */
class ManufacturerAuditGrantTest extends AuthzTestBase {

    private static final String MENU = "manufacturerAudits";

    @Autowired ApprovalDocTypeRepository docTypes;
    @Autowired ManufacturerRepository manufacturers;
    @Autowired AuditTemplateRepository templates;
    @Autowired ApprovalDocumentRepository documents;
    @Autowired ObjectMapper json;

    @Test
    @DisplayName("기본 역할 가운데 책임판매·품질만 조회·수정 칸을 가진다")
    void defaultCells() {
        seedRoles();
        for (String role : List.of("ROLE_RESPONSIBLE_SALES", "ROLE_QUALITY")) {
            assertThat(parse(menus(role)).get(MENU)).as(role).containsExactlyInAnyOrder("VIEW", "EDIT");
        }
        for (String role : List.of("ROLE_SALES", "ROLE_DEVICE", "ROLE_USER", "ROLE_MANUFACTURER")) {
            assertThat(parse(menus(role)).getOrDefault(MENU, List.of())).as(role).isEmpty();
        }
    }

    @Test
    @DisplayName("이미 있는 칸과 다른 메뉴·역할은 그대로이고, 다시 적용해도 같다")
    void keepsOtherCells() {
        seedRoles();
        rolledBack(() -> {
            String products = "\"products\":[\"VIEW\",\"EDIT\"]";
            update("ROLE_QUALITY", "{\"manufacturerAudits\":[\"DELETE\"]," + products + "}");
            update("ROLE_RESPONSIBLE_SALES", "{" + products + ",\"quality\":[\"VIEW\"]}");
            update("ROLE_SALES", "{\"manufacturerAudits\":[],\"quality\":[\"VIEW\",\"EDIT\"]}");

            apply();
            String quality = menus("ROLE_QUALITY");
            String sales = menus("ROLE_RESPONSIBLE_SALES");
            apply();

            assertThat(menus("ROLE_QUALITY")).isEqualTo(quality);
            assertThat(menus("ROLE_RESPONSIBLE_SALES")).isEqualTo(sales);
            assertThat(parse(quality).get(MENU)).containsExactlyInAnyOrder("VIEW", "EDIT", "DELETE");
            assertThat(parse(quality).get("products")).containsExactly("VIEW", "EDIT");
            assertThat(parse(sales).get(MENU)).containsExactlyInAnyOrder("VIEW", "EDIT");
            assertThat(parse(sales).get("quality")).containsExactly("VIEW");
            assertThat(menus("ROLE_SALES")).isEqualTo("{\"manufacturerAudits\":[],\"quality\":[\"VIEW\",\"EDIT\"]}");
            return null;
        });
    }

    @Test
    @DisplayName("마이그레이션으로 만든 DB 에는 적용 전 값의 사본이 있다")
    void backupTable() {
        Integer history = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE LOWER(table_name) = 'flyway_schema_history'", Integer.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(history != null && history > 0, "Flyway 를 쓰는 DB 에서만 확인");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM roles_backup_v201", Integer.class)).isPositive();
    }

    @Test
    @DisplayName("기본 역할만으로 품질이 작성·상신하고 책임판매관리자가 최종 승인한다")
    void writeSubmitApprove() throws Exception {
        seedRoles();
        saveUser("pf_mfr_quality", "ROLE_QUALITY", "당사");
        Long approver = saveUser("pf_mfr_sales", "ROLE_RESPONSIBLE_SALES", "당사").getId();
        saveUser("pf_mfr_maker", "ROLE_MANUFACTURER", "타사");
        if (docTypes.findByCode("MFR_AUDIT").isEmpty()) {
            docTypes.save(ApprovalDocType.builder().code("MFR_AUDIT").name("제조사 Audit")
                    .sourceTable("manufacturer_audits").build());
        }

        String tag = "MA" + java.util.UUID.randomUUID().toString().substring(0, 8);
        Long makerId = manufacturers.save(Manufacturer.builder().name(tag).active(true).build()).getId();
        Long templateId = templates.save(AuditTemplate.builder().classificationName(tag).build()).getId();
        assertThat(mockMvc.perform(as("pf_mfr_quality", get("/api/audit-templates/" + templateId)))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        Map<String, Object> audit = Map.of("auditDate", LocalDate.now().toString(), "auditType", "정기",
                "manufacturer", Map.of("id", makerId), "template", Map.of("id", templateId));

        MvcResult written = send("pf_mfr_quality", "/api/manufacturer-audits", audit);
        assertThat(written.getResponse().getStatus()).isEqualTo(200);
        long auditId = json.readTree(written.getResponse().getContentAsByteArray()).get("id").asLong();

        Map<String, Object> line = new LinkedHashMap<>();
        line.put("docTypeCode", "MFR_AUDIT");
        line.put("sourceRecordId", auditId);
        line.put("title", "제조사 Audit");
        line.put("adhocApproverUserIds", List.of(approver));
        MvcResult submitted = send("pf_mfr_quality", "/api/approvals", line);
        assertThat(submitted.getResponse().getStatus()).isEqualTo(200);
        long id = json.readTree(submitted.getResponse().getContentAsByteArray()).get("id").asLong();

        String approve = "/api/approvals/" + id + "/approve";
        assertThat(send("pf_mfr_quality", approve, Map.of()).getResponse().getStatus()).isEqualTo(403);
        assertThat(send("pf_mfr_sales", approve, Map.of()).getResponse().getStatus()).isEqualTo(200);
        assertThat(documents.findById(id).orElseThrow().getStatus()).isEqualTo("APPROVED");

        assertThat(send("pf_mfr_maker", "/api/manufacturer-audits", audit)
                .getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(as("pf_mfr_maker", get("/api/manufacturer-audits/search")))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    private MvcResult send(String username, String url, Object body) throws Exception {
        return mockMvc.perform(as(username, post(url).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8)))).andReturn();
    }

    private void update(String role, String menus) {
        jdbc.update("UPDATE roles SET allowed_menus = ? WHERE role_key = ?", menus, role);
    }

    private String menus(String role) {
        return jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class, role);
    }

    private Map<String, List<String>> parse(String menus) {
        try {
            return json.readValue(menus, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException(menus, e);
        }
    }

    private void apply() {
        try (var in = new ClassPathResource("db/migration/V201__grant_manufacturer_audit_view_edit.sql").getInputStream()) {
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "")
                    .replaceAll("(?m)^--.*$", "");
            java.util.Arrays.stream(sql.split(";\n")).map(String::trim)
                    .filter(s -> s.startsWith("UPDATE roles")).forEach(jdbc::execute);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
