package com.example.ims.authz;

import com.example.ims.ReferenceRoleSeed;
import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.WmsInboundRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 입고 최종 판정·최종 완료는 승인 칸이 필요하다. */
class InboundApprovalCellTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_INBOUND";
    private static final String EDIT = "{\"quality\":[\"VIEW\",\"EDIT\"]}";
    private static final String APPROVE = "{\"quality\":[\"VIEW\",\"EDIT\",\"APPROVE\"]}";

    @Autowired WmsInboundRepository inbounds;
    @Autowired ObjectMapper json;

    private Long id;

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(ROLE, EDIT, "[]");
        saveUser("pf_inbound", ROLE, "당사");
        String tag = "IA" + UUID.randomUUID().toString().substring(0, 8);
        WmsInbound inbound = WmsInbound.builder().grnNumber(tag).itemCode(tag).productName(tag)
                .manufacturer(tag).inboundDate(LocalDateTime.now()).quantity(1).build();
        inbound.setFinalInspectionResult("판정 중");
        inbound.setOverallStatus(WmsInbound.OverallStatus.STEP1_WAITING);
        id = inbounds.save(inbound).getId();
    }

    @Test
    @DisplayName("수정 칸만 있으면 판정·완료가 아닌 항목만 바꾼다")
    void editOnly() throws Exception {
        assertThat(update(false, row -> row.setRemark("메모"))).isEqualTo(200);
        assertThat(update(false, row -> row.setFinalInspectionResult("적합"))).isEqualTo(403);
        assertThat(update(true, row -> row.setFinalInspectionResult("적합"))).isEqualTo(403);
        assertThat(update(false, row -> row.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE)))
                .isEqualTo(403);
        assertThat(status(post("/api/quality/report").contentType(MediaType.APPLICATION_JSON)
                .content("{\"wmsInboundId\":" + id + "}"))).isEqualTo(403);
        WmsInbound stored = inbounds.findById(id).orElseThrow();
        assertThat(stored.getFinalInspectionResult()).isEqualTo("판정 중");
        assertThat(stored.getOverallStatus()).isNotEqualTo(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
    }

    @Test
    @DisplayName("관리품 완료로 자동 완료되는 저장도 승인 칸이 필요하다")
    void automaticCompletion() throws Exception {
        WmsInbound inbound = inbounds.findById(id).orElseThrow();
        inbound.setFinalInspectionResult("적합");
        inbounds.save(inbound);

        assertThat(update(false, row -> row.setControlSampleStatus("검사 완료"))).isEqualTo(403);
        saveRole(ROLE, APPROVE, "[]");
        assertThat(update(false, row -> row.setControlSampleStatus("검사 완료"))).isEqualTo(200);
        assertThat(inbounds.findById(id).orElseThrow().getOverallStatus())
                .isEqualTo(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
    }

    @Test
    @DisplayName("승인 칸이 있으면 최종 판정을 바꾼다")
    void approve() throws Exception {
        saveRole(ROLE, APPROVE, "[]");
        assertThat(update(false, row -> row.setFinalInspectionResult("적합"))).isEqualTo(200);
        assertThat(inbounds.findById(id).orElseThrow().getFinalInspectionResult()).isEqualTo("적합");
        assertThat(status(post("/api/quality/report").contentType(MediaType.APPLICATION_JSON)
                .content("{\"wmsInboundId\":" + id + "}"))).isEqualTo(200);
    }

    @Test
    @DisplayName("V199: QA·QC 역할에 입고 수정 칸을 더하지 않는다")
    void qaRolesGetNoEdit() {
        saveRole("ROLE_QA", "{\"brands\":[\"VIEW\"]}", "[]");
        try {
            ReferenceRoleSeed.apply(jdbc);
            assertThat(jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = 'ROLE_QA'", String.class))
                    .contains("\"quality\":[").doesNotContain("EDIT");
        } finally {
            roles.delete(roles.findByRoleKey("ROLE_QA").orElseThrow());
            permissionService.invalidateCache();
        }
    }

    @Autowired com.example.ims.repository.ManufacturerRepository manufacturers;

    @Test
    @DisplayName("확정된 입고 건은 관리자만, 미확정 건은 삭제 칸으로 삭제한다")
    void deletion() throws Exception {
        saveRole(ROLE, "{\"quality\":[\"VIEW\",\"EDIT\",\"DELETE\"]}", "[]");
        WmsInbound inbound = inbounds.findById(id).orElseThrow();
        inbound.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
        inbounds.save(inbound);
        assertThat(status(delete("/api/quality/inbound/" + id))).isEqualTo(403);
        saveUser("pf_inbound_admin", "ROLE_ADMIN", "당사");
        assertThat(mockMvc.perform(as("pf_inbound_admin", delete("/api/quality/inbound/" + id)))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        setUp();
        saveRole(ROLE, "{\"quality\":[\"VIEW\",\"EDIT\",\"DELETE\"]}", "[]");
        assertThat(status(delete("/api/quality/inbound/" + id))).isEqualTo(200);
    }

    @Test
    @DisplayName("회사 연결만 있는 제조사 계정은 표시 값이 참이고 결재를 올릴 수 없다")
    void linkedMaker() throws Exception {
        var company = manufacturers.save(com.example.ims.entity.Manufacturer.builder()
                .name("IA-MAKER-" + id).active(true).build());
        saveRole(ROLE + "_AP", "{\"approvals\":[\"VIEW\",\"EDIT\"]}", "[]");
        var linked = saveUser("pf_inbound_linked", ROLE + "_AP", "당사");
        linked.setManufacturer(company);
        users.save(linked);
        assertThat(mockMvc.perform(as("pf_inbound_linked", get("/api/auth/me"))).andReturn()
                .getResponse().getContentAsString()).contains("\"manufacturerAccount\":true");
        assertThat(mockMvc.perform(as("pf_inbound_linked", post("/api/approvals")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))).andReturn().getResponse().getStatus())
                .isEqualTo(403);
    }

    @Autowired com.example.ims.repository.WmsInboundHistoryRepository histories;

    @Test
    @DisplayName("내부 계정은 수정 칸으로 성적서 2종을 올려 저장하고 이력이 남으며, 최종 완료 건은 막힌다")
    void internalCoa() throws Exception {
        String ko = uploadCoa("ko.pdf");
        String en = uploadCoa("en.pdf");
        assertThat(update(false, row -> {
            row.setCoaFileUrl(ko);
            row.setCoaFileUrlEng(en);
        })).isEqualTo(200);
        WmsInbound saved = inbounds.findById(id).orElseThrow();
        assertThat(saved.getCoaFileUrl()).isEqualTo(ko);
        assertThat(saved.getCoaFileUrlEng()).isEqualTo(en);
        assertThat(histories.findAll().stream().filter(h -> id.equals(h.getWmsInboundId())).map(h -> h.getFieldName()))
                .contains("coaFileUrl", "coaFileUrlEng");

        saved.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
        inbounds.save(saved);
        assertThat(update(false, row -> row.setCoaFileUrl(en))).isNotEqualTo(200);
        assertThat(inbounds.findById(id).orElseThrow().getCoaFileUrl()).isEqualTo(ko);

        saveRole(ROLE, "{\"quality\":[\"VIEW\"]}", "[]");
        assertThat(status(multipart("/api/quality/inbound/upload-coa").file(pdf("ko.pdf")))).isEqualTo(403);
    }

    private static org.springframework.mock.web.MockMultipartFile pdf(String name) {
        return new org.springframework.mock.web.MockMultipartFile("file", name, "application/pdf",
                "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String uploadCoa(String name) throws Exception {
        var response = mockMvc.perform(as("pf_inbound", multipart("/api/quality/inbound/upload-coa").file(pdf(name))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return response.getContentAsString();
    }

    private int update(boolean batch, Consumer<WmsInbound> change) throws Exception {
        WmsInbound row = inbounds.findById(id).orElseThrow();
        WmsInbound payload = new WmsInbound();
        org.springframework.beans.BeanUtils.copyProperties(row, payload);
        change.accept(payload);
        return status((batch ? put("/api/quality/inbound/batch") : put("/api/quality/inbound/" + id))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(batch ? List.of(payload) : payload)));
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(as("pf_inbound", request)).andReturn().getResponse().getStatus();
    }
}
