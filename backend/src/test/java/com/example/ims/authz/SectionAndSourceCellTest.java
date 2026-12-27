package com.example.ims.authz;

import com.example.ims.entity.ApprovalDocType;
import com.example.ims.entity.ApprovalDocument;
import com.example.ims.entity.Claim;
import com.example.ims.entity.User;
import com.example.ims.repository.ApprovalDocTypeRepository;
import com.example.ims.repository.ApprovalDocumentRepository;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.service.DashboardService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 대시보드 구역, 결재 상태 조회, 클레임 연결은 해당 메뉴의 조회 칸을 따른다. */
class SectionAndSourceCellTest extends AuthzTestBase {

    private static final String SEE = "ROLE_PF_SECTION_SEE";
    private static final String NONE = "ROLE_PF_SECTION_NONE";

    @Autowired ClaimRepository claims;
    @Autowired ApprovalDocumentRepository documents;
    @Autowired ApprovalDocTypeRepository docTypes;
    @Autowired DashboardService dashboardService;
    @Autowired ObjectMapper json;

    private Long claimId;

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(SEE, "{\"dashboard\":[\"VIEW\"],\"claims\":[\"VIEW\"],\"approvals\":[\"VIEW\"]}", "[]");
        saveRole(NONE, "{\"dashboard\":[\"VIEW\"],\"approvals\":[\"VIEW\"],\"complaintSafetyManagement\":[\"VIEW\",\"EDIT\"]}", "[]");
        saveUser("pf_section_see", SEE, "당사");
        saveUser("pf_section_none", NONE, "당사");
        String tag = "SC" + UUID.randomUUID().toString().substring(0, 8);
        claimId = claims.save(Claim.builder().claimNumber(tag).itemCode(tag).productName(tag).manufacturer(tag).country("KR")
                .receiptDate(LocalDate.now()).build()).getId();
    }

    @Test
    @DisplayName("조회 칸이 다른 계정과 칸을 바꾼 계정은 같은 캐시를 받지 않는다")
    void dashboardSections() throws Exception {
        assertThat(body("pf_section_see", "/api/dashboard").get("recentClaims")).isNotEmpty();
        assertThat(body("pf_section_none", "/api/dashboard").get("recentClaims")).isEmpty();
        assertThat(body("pf_section_see", "/api/dashboard/stats").get("claimCountThisMonth").asLong()).isPositive();
        assertThat(body("pf_section_none", "/api/dashboard/stats").get("claimCountThisMonth").asLong()).isZero();
        assertThat(body("pf_section_none", "/api/dashboard/stats").get("productionAuditStatus")).isEmpty();

        saveRole(SEE, "{\"dashboard\":[\"VIEW\"]}", "[]");
        assertThat(body("pf_section_see", "/api/dashboard").get("recentClaims")).isEmpty();
        assertThat(body("pf_section_see", "/api/dashboard/stats").get("claimCountThisMonth").asLong()).isZero();
    }

    @Test
    @DisplayName("기본 역할별로 보이는 대시보드 구역 (클레임·생산감리·입고)")
    void defaultRoleSections() {
        Map<String, String> actual = new LinkedHashMap<>();
        for (String role : new String[]{"ROLE_ADMIN", "ROLE_RESPONSIBLE_SALES", "ROLE_QUALITY", "ROLE_SALES",
                "ROLE_DEVICE", "ROLE_USER", "ROLE_MANUFACTURER"}) {
            actual.put(role, dashboardService.sectionCells(User.builder().username("x").role(role).build()));
        }
        System.out.println("DASHBOARD_SECTIONS " + actual);
        assertThat(actual.get("ROLE_ADMIN")).isEqualTo("truetruetrue");
        assertThat(actual.get("ROLE_QUALITY")).isEqualTo("truetruetrue");
    }

    @Test
    @DisplayName("결재 상태는 참여자이거나 원문서 조회 칸이 있어야 본다")
    void statusBySource() throws Exception {
        String url = "/api/approvals/status-by-source?docTypeCode=CLAIM_REPORT&sourceRecordId=";
        assertThat(status("pf_section_see", url + claimId)).isEqualTo(200);
        assertThat(status("pf_section_none", url + claimId)).isEqualTo(403);
        assertThat(status("pf_section_see", url + 999999999L)).isEqualTo(403);
        assertThat(status("pf_section_see",
                "/api/approvals/status-by-source?docTypeCode=UNKNOWN&sourceRecordId=" + claimId)).isEqualTo(403);

        ApprovalDocType type = docTypes.findAll().stream().filter(t -> "CLAIM_REPORT".equals(t.getCode()))
                .findFirst().orElseGet(() -> docTypes.save(ApprovalDocType.builder()
                        .code("CLAIM_REPORT").name("클레임 대책보고서").sourceTable("claims").build()));
        documents.save(ApprovalDocument.builder()
                .docType(type).title("상태 조회").status("PENDING")
                .sourceRecordId(claimId).submittedBy(users.findByUsername("pf_section_none").orElseThrow())
                .build());
        assertThat(status("pf_section_none", url + claimId)).isEqualTo(200);
    }

    @Test
    @DisplayName("클레임을 연결한 안전성 평가는 클레임 조회 칸이 필요하다")
    void claimLink() throws Exception {
        String head = "{\"title\":\"t\",\"productType\":\"COSMETIC\",\"itemCode\":\"c\",\"productName\":\"p\","
                + "\"receiptDate\":\"" + LocalDate.now() + "\",\"evaluatorName\":\"e\","
                + "\"evaluationDate\":\"" + LocalDate.now() + "\",\"adverseEventCategory\":\"OTHER\",\"symptomDescription\":\"s\"";
        assertThat(create("pf_section_none", head + ",\"claimId\":" + claimId + "}")).isEqualTo(403);
        assertThat(rolledBack(() -> create("pf_section_none", head + "}"))).isEqualTo(201);
        assertThat(mockMvc.perform(as("pf_section_none", post("/api/complaints/safety/from-claim/" + claimId)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    private int create(String username, String content) throws Exception {
        return mockMvc.perform(as(username, post("/api/complaints/safety")
                .contentType(MediaType.APPLICATION_JSON).content(content))).andReturn().getResponse().getStatus();
    }

    private int status(String username, String url) throws Exception {
        return mockMvc.perform(as(username, get(url))).andReturn().getResponse().getStatus();
    }

    private JsonNode body(String username, String url) throws Exception {
        var response = mockMvc.perform(as(username, get(url))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return json.readTree(response.getContentAsByteArray());
    }
}
