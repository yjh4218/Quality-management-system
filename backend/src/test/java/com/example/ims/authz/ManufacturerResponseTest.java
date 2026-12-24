package com.example.ims.authz;

import com.example.ims.entity.Claim;
import com.example.ims.entity.DocumentRequirement;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 제조사 계정에 돌려주는 응답의 항목 범위. */
class ManufacturerResponseTest extends AuthzTestBase {

    private static final String MINE = "응답A제조";
    private static final String ANALYSIS = "RSP-ANALYSIS";
    private static final String ACTION = "RSP-ACTION";

    @Autowired EntityManager em;
    private final ObjectMapper json = new ObjectMapper();
    private final String run = UUID.randomUUID().toString().substring(0, 8);

    private <T> T persist(T entity) {
        return new TransactionTemplate(transactionManager).execute(s -> {
            em.persist(entity);
            return entity;
        });
    }

    @BeforeEach
    void setUp() {
        seedRoles();
        var maker = saveUser("rsp_maker", "ROLE_MANUFACTURER", MINE);
        if (maker.getManufacturer() == null) {
            maker.setManufacturer(persist(Manufacturer.builder().name(MINE).active(true).build()));
            users.save(maker);
        }
        saveUser("rsp_quality", "ROLE_QUALITY", "더파운더즈");
    }

    private String body(String username, MockHttpServletRequestBuilder builder) throws Exception {
        var response = mockMvc.perform(as(username, builder)).andReturn().getResponse();
        assertEquals(200, response.getStatus());
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private void assertStored(Long claimId) {
        Map<String, Object> row = jdbc.queryForMap("SELECT root_cause_analysis, preventative_action FROM claims WHERE id = ?", claimId);
        assertEquals(ANALYSIS, String.valueOf(row.get("root_cause_analysis")));
        assertEquals(ACTION, String.valueOf(row.get("preventative_action")));
    }

    @Test
    @DisplayName("클레임 단건·수정·회신 응답은 제조사에게 분석 항목을 비워 주고 저장값은 그대로 둔다")
    void claimAnalysisFields() throws Exception {
        Claim claim = persist(Claim.builder().claimNumber("RSP-" + run).manufacturer(MINE).itemCode("RSP-IT")
                .productName("rsp").claimContent("rsp").lotNumber("L1").country("KR").receiptDate(LocalDate.now())
                .sharedWithManufacturer(true).rootCauseAnalysis(ANALYSIS).preventativeAction(ACTION).build());

        String single = body("rsp_maker", get("/api/claims/{id}", claim.getId()));
        assertFalse(single.contains(ANALYSIS) || single.contains(ACTION));
        assertStored(claim.getId());
        String list = body("rsp_maker", get("/api/claims"));
        assertTrue(list.contains("RSP-" + run));
        assertFalse(list.contains(ANALYSIS) || list.contains(ACTION));
        assertStored(claim.getId());

        var changes = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(single);
        changes.put("mfrRemarks", "회신");
        String updated = body("rsp_maker", put("/api/claims/{id}", claim.getId())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(changes)));
        assertFalse(updated.contains(ANALYSIS) || updated.contains(ACTION));
        assertStored(claim.getId());

        body("rsp_maker", multipart("/api/claims/{id}/upload-response", claim.getId())
                .file(new MockMultipartFile("file", "r.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII))));
        assertStored(claim.getId());

        assertTrue(body("rsp_quality", get("/api/claims/{id}", claim.getId())).contains(ANALYSIS));
    }

    @Test
    @DisplayName("부서가 제조사인 계정은 자사 파일만 열고, 계정이 없으면 열지 못한다")
    void uploadsForDepartmentAccount() throws Exception {
        Manufacturer other = persist(Manufacturer.builder().name("파일B-" + run).active(true).build());
        saveDepartmentMaker("rsp_dept", "ROLE_QUALITY", MINE, users.findByUsername("rsp_maker").orElseThrow().getManufacturer());
        saveDepartmentMaker("rsp_dept_other_" + run, "ROLE_QUALITY", other.getName(), other);
        Claim claim = persist(Claim.builder().claimNumber("RSPF-" + run).manufacturer(MINE).itemCode("RSP-IT")
                .productName("rsp").claimContent("rsp").lotNumber("L1").country("KR").receiptDate(LocalDate.now())
                .sharedWithManufacturer(true).build());
        String url = body("rsp_maker", multipart("/api/claims/{id}/upload-response", claim.getId())
                .file(new MockMultipartFile("file", "r.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII))));

        body("rsp_dept", get(url));
        body("rsp_quality", get(url));
        assertEquals(403, mockMvc.perform(as("rsp_dept_other_" + run, get(url))).andReturn().getResponse().getStatus());
        assertEquals(403, mockMvc.perform(get(url).with(org.springframework.security.test.web.servlet.request
                .SecurityMockMvcRequestPostProcessors.user("rsp_missing_" + run))).andReturn().getResponse().getStatus());
    }

    @Test
    @DisplayName("서류 요청 화면의 파생 품목은 요청한 제조사의 것만 담는다")
    void vendorPortalChildProducts() throws Exception {
        Manufacturer mine = persist(Manufacturer.builder().name("포털A-" + run).active(true).build());
        Manufacturer other = persist(Manufacturer.builder().name("포털B-" + run).active(true).build());
        Product parent = persist(Product.builder().itemCode("P-" + run).productName("parent").manufacturer(mine.getName())
                .manufacturerInfo(mine).active(true).build());
        for (Manufacturer m : List.of(mine, other)) {
            String code = "C-" + m.getId() + "-" + run;
            persist(Product.builder().itemCode(code).parentItemCode(parent.getItemCode()).productName("CHILD-" + m.getName())
                    .manufacturer(m.getName()).manufacturerInfo(m).active(true).build());
        }
        DocumentRequirement requirement = new DocumentRequirement();
        requirement.setProductId(parent.getId());
        persist(requirement);
        jdbc.update("UPDATE document_requirements SET security_token = ? WHERE id = ?", "tok-" + run, requirement.getId());

        String response = body(null, get("/api/document-requests/vendor-portal").param("token", "tok-" + run));
        assertTrue(response.contains("CHILD-" + mine.getName()));
        assertFalse(response.contains("CHILD-" + other.getName()));
    }
}
