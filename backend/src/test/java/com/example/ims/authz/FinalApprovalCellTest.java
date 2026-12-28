package com.example.ims.authz;

import com.example.ims.entity.ApprovalDocType;
import com.example.ims.entity.Claim;
import com.example.ims.entity.Department;
import com.example.ims.entity.DepartmentRole;
import com.example.ims.entity.User;
import com.example.ims.repository.ApprovalDocTypeRepository;
import com.example.ims.repository.ApprovalDocumentRepository;
import com.example.ims.repository.ClaimRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 전자결재를 끝내는 결재자는 문서 유형의 업무 칸을 가져야 한다. */
class FinalApprovalCellTest extends AuthzTestBase {

    private static final String SUBMITTER = "ROLE_PF_FA_SUBMIT";
    private static final String PLAIN = "ROLE_PF_FA_PLAIN";
    private static final String FINAL = "ROLE_PF_FA_FINAL";
    private static final String APPROVALS = "\"approvals\":[\"VIEW\",\"EDIT\"]";

    /** 문서 유형과, 켜야 하는 메뉴 칸. */
    private static final String[][] CELLS = {
            {"MARKET_RELEASE", "quality", "APPROVE"}, {"CLAIM_REPORT", "claims", "EDIT"},
            {"PROD_AUDIT", "qualityPhotoAudit", "EDIT"}, {"MFR_AUDIT", "manufacturerAudits", "EDIT"},
            {"CONTROLLED_DOC", "controlledDocuments", "EDIT"}};

    @Autowired ApprovalDocTypeRepository docTypes;
    @Autowired ApprovalDocumentRepository documents;
    @Autowired ClaimRepository claims;
    @Autowired EntityManager entityManager;
    @Autowired ObjectMapper json;

    private Long plainId;
    private Long finalId;

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(SUBMITTER, "{" + APPROVALS + "}", "[\"APPROVAL_MARKET_RELEASE_ENABLE\",\"APPROVAL_CLAIM_ENABLE\","
                + "\"APPROVAL_PROD_AUDIT_ENABLE\",\"APPROVAL_MFG_AUDIT_ENABLE\"]");
        saveRole(PLAIN, "{" + APPROVALS + "}", "[]");
        finalRole(null);
        saveUser("pf_fa_submit", SUBMITTER, "당사");
        plainId = saveUser("pf_fa_plain", PLAIN, "당사").getId();
        finalId = saveUser("pf_fa_final", FINAL, "당사").getId();
        for (String[] cell : CELLS) {
            if (docTypes.findByCode(cell[0]).isEmpty()) {
                docTypes.save(ApprovalDocType.builder().code(cell[0]).name(cell[0]).sourceTable("claims").build());
            }
        }
    }

    private void finalRole(String[] cell) {
        String extra = cell == null ? "" : ",\"" + cell[1] + "\":[\"VIEW\",\"" + cell[2] + "\"]";
        saveRole(FINAL, "{" + APPROVALS + extra + "}", "[]");
    }

    @Test
    @DisplayName("문서 유형마다 마지막 결재자의 칸이 꺼지면 상신을 거부하고 켜면 받는다")
    void submit() throws Exception {
        for (String[] cell : CELLS) {
            long source = source(cell[0]);
            finalRole(null);
            MvcResult refused = send("pf_fa_submit", "/api/approvals", line(cell[0], source, plainId, finalId));
            assertThat(refused.getResponse().getStatus()).as(cell[0]).isEqualTo(409);
            assertThat(message(refused)).contains("pf_fa_final").contains("권한이 없어");
            assertThat(documents.findByDocTypeCodeAndSourceRecordIdOrderByCreatedAtDesc(cell[0], source)).isEmpty();

            finalRole(cell);
            assertThat(send("pf_fa_submit", "/api/approvals", line(cell[0], source, plainId, finalId))
                    .getResponse().getStatus()).as(cell[0]).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("상신 뒤 칸이 빠지면 최종 승인만 거부하고 업무 상태를 바꾸지 않는다")
    void approve() throws Exception {
        String[] cell = CELLS[1];
        long claimId = source(cell[0]);
        finalRole(cell);
        long id = submitted(line(cell[0], claimId, plainId, finalId));
        finalRole(null);

        assertThat(act("pf_fa_plain", id, "approve").getResponse().getStatus()).isEqualTo(200);
        MvcResult refused = act("pf_fa_final", id, "approve");
        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        assertThat(message(refused)).contains("클레임 조회 및 입력 - 수정");
        assertThat(documents.findById(id).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(claims.findById(claimId).orElseThrow().getQualityStatus()).isEqualTo("4단계 대책");

        finalRole(cell);
        assertThat(act("pf_fa_final", id, "approve").getResponse().getStatus()).isEqualTo(200);
        assertThat(claims.findById(claimId).orElseThrow().getQualityStatus()).isEqualTo("4. 클레임 종결");
    }

    @Test
    @DisplayName("칸이 없어도 반려할 수 있고, 재상신과 결재자 추가는 다시 확인한다")
    void rejectResubmitAndAdd() throws Exception {
        String[] cell = CELLS[1];
        long claimId = source(cell[0]);
        finalRole(cell);
        long id = submitted(line(cell[0], claimId, finalId));

        assertThat(send("pf_fa_submit", "/api/approvals/" + id + "/adhoc-approver",
                Map.of("userId", plainId, "stepType", "APPROVAL")).getResponse().getStatus()).isEqualTo(409);
        assertThat(send("pf_fa_submit", "/api/approvals/" + id + "/adhoc-approver",
                Map.of("userId", plainId, "stepType", "REFERENCE")).getResponse().getStatus()).isEqualTo(200);

        finalRole(null);
        assertThat(act("pf_fa_final", id, "reject").getResponse().getStatus()).isEqualTo(200);
        assertThat(send("pf_fa_submit", "/api/approvals/" + id + "/resubmit", line(cell[0], claimId, finalId))
                .getResponse().getStatus()).isEqualTo(409);
        assertThat(documents.findById(id).orElseThrow().getStatus()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("본부장 단계가 마지막이면 본부장의 칸을 확인한다")
    void divisionHead() throws Exception {
        String tag = "FA" + UUID.randomUUID().toString().substring(0, 8);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Department dept = Department.builder().companyName("당사").code(tag).name(tag).build();
            entityManager.persist(dept);
            entityManager.persist(DepartmentRole.builder().department(dept).roleCode("DIVISION_HEAD")
                    .user(entityManager.getReference(User.class, plainId)).build());
        });
        User submitter = saveUser("pf_fa_dept", SUBMITTER, "당사");
        submitter.setDepartment(tag);
        users.save(submitter);
        finalRole(CELLS[1]);
        Map<String, Object> body = line("CLAIM_REPORT", source("CLAIM_REPORT"), finalId);
        body.put("addDivisionHead", true);

        MvcResult refused = send("pf_fa_dept", "/api/approvals", body);
        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        assertThat(message(refused)).contains("pf_fa_plain");
    }

    @Test
    @DisplayName("연결된 업무가 없는 문서는 확인하지 않는다")
    void noSource() throws Exception {
        Map<String, Object> body = line("CLAIM_REPORT", 0, finalId);
        body.remove("sourceRecordId");
        assertThat(send("pf_fa_submit", "/api/approvals", body).getResponse().getStatus()).isEqualTo(200);
    }

    private long source(String docTypeCode) {
        String tag = "FA" + UUID.randomUUID().toString().substring(0, 8);
        if (!"CLAIM_REPORT".equals(docTypeCode)) {
            return Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L) + 1_000_000L;
        }
        return claims.save(Claim.builder().claimNumber(tag).itemCode(tag).productName(tag).manufacturer(tag)
                .country("KR").qualityStatus("4단계 대책").receiptDate(LocalDate.now()).build()).getId();
    }

    private Map<String, Object> line(String docTypeCode, long source, Long... approvers) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("docTypeCode", docTypeCode);
        body.put("sourceRecordId", source);
        body.put("title", "결재");
        body.put("adhocApproverUserIds", List.of(approvers));
        return body;
    }

    private long submitted(Map<String, Object> body) throws Exception {
        MvcResult result = send("pf_fa_submit", "/api/approvals", body);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return json.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private MvcResult act(String username, long id, String action) throws Exception {
        return send(username, "/api/approvals/" + id + "/" + action, Map.of("comment", "의견"));
    }

    private MvcResult send(String username, String url, Object body) throws Exception {
        return mockMvc.perform(as(username, post(url).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body)))).andReturn();
    }

    private String message(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("message").asText();
    }
}
