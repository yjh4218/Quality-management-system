package com.example.ims.authz;

import com.example.ims.entity.ApprovalDocType;
import com.example.ims.entity.ApprovalDocument;
import com.example.ims.entity.User;
import com.example.ims.entity.UserPermissionOverride;
import com.example.ims.repository.ApprovalDocTypeRepository;
import com.example.ims.repository.ApprovalDocumentRepository;
import com.example.ims.repository.UserPermissionOverrideRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 결재 상신·재상신은 문서 유형별 상신 권한이 있어야 한다. */
class SubmitPermissionTest extends AuthzTestBase {

    private static final Map<String, String> TYPES = Map.of(
            "MARKET_RELEASE", "APPROVAL_MARKET_RELEASE_ENABLE",
            "CLAIM_REPORT", "APPROVAL_CLAIM_ENABLE",
            "PROD_AUDIT", "APPROVAL_PROD_AUDIT_ENABLE",
            "MFR_AUDIT", "APPROVAL_MFG_AUDIT_ENABLE");

    @Autowired ApprovalDocTypeRepository docTypes;
    @Autowired ApprovalDocumentRepository documents;
    @Autowired UserPermissionOverrideRepository overrides;
    @Autowired ObjectMapper json;

    private Long approver() {
        seedRoles();
        TYPES.keySet().forEach(code -> {
            if (docTypes.findByCode(code).isEmpty()) {
                docTypes.save(ApprovalDocType.builder().code(code).name(code).sourceTable("x").isActive(true).build());
            }
        });
        return saveUser("sub_approver", "ROLE_RESPONSIBLE_SALES", "더파운더즈").getId();
    }

    private int send(String username, String url, String code, Long approver) throws Exception {
        String body = json.writeValueAsString(Map.of("docTypeCode", code, "title", "submit " + username,
                "adhocApproverUserIds", List.of(approver)));
        return mockMvc.perform(as(username, post(url).contentType(MediaType.APPLICATION_JSON)
                .content(body.getBytes(StandardCharsets.UTF_8)))).andReturn().getResponse().getStatus();
    }

    /** 상신한 뒤 반려 상태로 바꿔 재상신할 문서를 만든다. */
    private long rejected(String username, String code, Long approver) throws Exception {
        assertThat(send(username, "/api/approvals", code, approver)).as(code).isEqualTo(200);
        Long userId = users.findByUsername(username).orElseThrow().getId();
        ApprovalDocument document = documents.findAll().stream()
                .filter(d -> d.getSubmittedBy().getId().equals(userId) && "PENDING".equalsIgnoreCase(d.getStatus())
                        || d.getSubmittedBy().getId().equals(userId) && "IN_PROGRESS".equalsIgnoreCase(d.getStatus()))
                .reduce((first, second) -> second).orElseThrow();
        jdbc.update("UPDATE approval_documents SET status = 'REJECTED' WHERE id = ?", document.getId());
        return document.getId();
    }

    private void deny(User user, String key) {
        UserPermissionOverride item = new UserPermissionOverride();
        item.setUserId(user.getId());
        item.setMenuKey(key);
        item.setAction("MANAGE");
        item.setEffect(UserPermissionOverride.DENY);
        item.setReason("test");
        item.setCreatedBy("test");
        item.setCreatedAt(LocalDateTime.now());
        overrides.save(item);
    }

    @Test
    @DisplayName("기본 책임판매·품질 역할은 4종을 상신·재상신하고, 계정별로 차단하면 403 이다")
    void defaultRolesAndAccountDeny() throws Exception {
        Long approver = approver();
        for (String role : List.of("ROLE_QUALITY", "ROLE_RESPONSIBLE_SALES")) {
            String username = "sub_default_" + role.toLowerCase();
            User user = saveUser(username, role, "더파운더즈");
            overrides.deleteAll(overrides.findByUserIdAndDeletedFalse(user.getId()));
            for (var type : TYPES.entrySet()) {
                long document = rejected(username, type.getKey(), approver);
                String resubmit = "/api/approvals/" + document + "/resubmit";
                deny(user, type.getValue());
                assertThat(send(username, "/api/approvals", type.getKey(), approver)).as(type.getKey()).isEqualTo(403);
                assertThat(send(username, resubmit, type.getKey(), approver)).as(type.getKey()).isEqualTo(403);
                assertThat(mockMvc.perform(as(username, get("/api/auth/me"))).andReturn().getResponse()
                        .getContentAsString()).doesNotContain(type.getValue());
                overrides.deleteAll(overrides.findByUserIdAndDeletedFalse(user.getId()));
                assertThat(send(username, resubmit, type.getKey(), approver)).as(type.getKey()).isEqualTo(200);
            }
        }
    }

    @Test
    @DisplayName("역할에 상신 권한이 없거나 제조사면 403, 시장출하는 수정 칸으로도 통과한다")
    void withoutPermission() throws Exception {
        Long approver = approver();
        String approvals = "\"approvals\":[\"VIEW\",\"EDIT\"]";
        saveRole("ROLE_SUB_NONE", "{" + approvals + "}", "[]");
        saveRole("ROLE_SUB_CELL", "{" + approvals + ",\"marketRelease\":[\"EDIT\"]}", "[]");
        saveUser("sub_none", "ROLE_SUB_NONE", "더파운더즈");
        saveUser("sub_cell", "ROLE_SUB_CELL", "더파운더즈");
        saveUser("sub_maker", "ROLE_MANUFACTURER", "타사");
        for (String code : TYPES.keySet()) {
            assertThat(send("sub_none", "/api/approvals", code, approver)).as(code).isEqualTo(403);
            assertThat(send("sub_maker", "/api/approvals", code, approver)).as(code).isEqualTo(403);
        }
        assertThat(send("sub_cell", "/api/approvals", "MARKET_RELEASE", approver)).isEqualTo(200);
        assertThat(send("sub_cell", "/api/approvals", "MFR_AUDIT", approver)).isEqualTo(403);
    }

    @Test
    @DisplayName("V203 은 다시 적용해도 같고 다른 칸·값·역할을 바꾸지 않는다")
    void migration() {
        seedRoles();
        rolledBack(() -> {
            set("ROLE_QUALITY", "{\"manufacturerAuditItems\":[\"EDIT\"]}", "[\"VIEW_CHANGE_HISTORY\"]");
            set("ROLE_RESPONSIBLE_SALES", "{\"quality\":[\"VIEW\"]}", "[\"APPROVAL_CLAIM_ENABLE\"]");
            set("ROLE_SALES", "{\"quality\":[\"VIEW\"]}", "[]");

            apply();
            List<String> once = List.of(row("ROLE_QUALITY"), row("ROLE_RESPONSIBLE_SALES"), row("ROLE_SALES"));
            apply();
            assertThat(List.of(row("ROLE_QUALITY"), row("ROLE_RESPONSIBLE_SALES"), row("ROLE_SALES"))).isEqualTo(once);

            assertThat(once.get(0)).startsWith("{\"manufacturerAuditItems\":[\"VIEW\",\"EDIT\"]}|")
                    .contains("\"VIEW_CHANGE_HISTORY\"");
            assertThat(once.get(1)).startsWith("{\"quality\":[\"VIEW\"],\"manufacturerAuditItems\":[\"VIEW\"]}|");
            for (String key : TYPES.values()) {
                assertThat(once.get(0)).containsOnlyOnce(key);
                assertThat(once.get(1)).containsOnlyOnce(key);
            }
            assertThat(once.get(2)).isEqualTo("{\"quality\":[\"VIEW\"]}|[]");
            return null;
        });
    }

    @Test
    @DisplayName("V203 은 백업 표를 남긴다")
    void backupTable() {
        Integer history = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE LOWER(table_name) = 'flyway_schema_history'", Integer.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(history != null && history > 0, "Flyway 를 쓰는 DB 에서만 확인");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM roles_backup_v203", Integer.class)).isPositive();
    }

    private void set(String role, String menus, String permissions) {
        jdbc.update("UPDATE roles SET allowed_menus = ?, allowed_permissions = ? WHERE role_key = ?",
                menus, permissions, role);
    }

    private String row(String role) {
        return jdbc.queryForObject("SELECT allowed_menus || '|' || allowed_permissions FROM roles WHERE role_key = ?",
                String.class, role);
    }

    private void apply() {
        try (var in = new ClassPathResource("db/migration/V203__grant_approval_submit_permissions.sql").getInputStream()) {
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "")
                    .replaceAll("(?m)^--.*$", "");
            Arrays.stream(sql.split(";\n")).map(String::trim)
                    .filter(s -> s.startsWith("UPDATE roles")).forEach(jdbc::execute);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
