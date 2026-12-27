package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.example.ims.service.AuditLogService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 4-5: 취소는 사유·이력·승인을 거치고, 요청자·작성자는 스스로 승인하거나 종결할 수 없다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class RecordCancellationFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManager entityManager;
    @Autowired private NonConformanceReportRepository ncrRepository;
    @Autowired private NcrActionItemRepository ncrActionRepository;
    @Autowired private CapaRecordRepository capaRepository;
    @Autowired private CapaActionItemRepository capaActionRepository;
    @MockitoSpyBean private AuditLogService auditLogService;

    @Autowired private com.example.ims.repository.RoleRepository seedRoleRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate seedJdbc;
    @Autowired private com.example.ims.service.PermissionService seedPermissionService;

    @org.junit.jupiter.api.BeforeEach
    void seedRoleCells() {
        if (seedRoleRepository.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            com.example.ims.ReferenceRoleSeed.apply(seedJdbc);
        }
        seedPermissionService.invalidateCache();
    }

    @org.junit.jupiter.api.BeforeEach
    void teamLeader() {
        // 취소 승인·반려는 부서 직책자만 할 수 있다.
        User approver = User.builder().username("approver").name("팀장").password("x").role("ROLE_QUALITY")
                .companyName("더파운더즈").department("취소시험팀").enabled(true).build();
        entityManager.persist(approver);
        Department dept = Department.builder().companyName("더파운더즈").code("CXL").name("취소시험팀").build();
        entityManager.persist(dept);
        entityManager.persist(DepartmentRole.builder().department(dept).roleCode("DEPT_HEAD").user(approver).build());
        // 요청자들은 같은 부서, outsider 는 다른 부서의 팀장이다.
        for (String name : new String[] {"requester", "cxl_admin"}) {
            entityManager.persist(User.builder().username(name + "").name(name).password("x")
                    .role("cxl_admin".equals(name) ? "ROLE_ADMIN" : "ROLE_QUALITY")
                    .companyName("더파운더즈").department("취소시험팀").enabled(true).build());
        }
        // 로그인 계정은 저장된 계정이어야 권한 칸을 읽는다. nocell 은 팀 직책이 있지만 승인 칸이 없는 역할이다.
        for (String name : new String[] {"staff", "other", "author"}) {
            entityManager.persist(User.builder().username(name).name(name).password("x").role("ROLE_QUALITY")
                    .companyName("더파운더즈").department("취소시험팀").enabled(true).build());
        }
        User noCell = User.builder().username("nocell").name("칸 없는 직책자").password("x").role("ROLE_USER")
                .companyName("더파운더즈").department("취소시험팀").enabled(true).build();
        entityManager.persist(noCell);
        entityManager.persist(DepartmentRole.builder().department(dept).roleCode("DEPUTY_HEAD").user(noCell).build());
        User outsider = User.builder().username("outsider").name("타부서 팀장").password("x").role("ROLE_QUALITY")
                .companyName("더파운더즈").department("다른팀").enabled(true).build();
        entityManager.persist(outsider);
        Department other = Department.builder().companyName("더파운더즈").code("OTH").name("다른팀").build();
        entityManager.persist(other);
        entityManager.persist(DepartmentRole.builder().department(other).roleCode("DEPT_HEAD").user(outsider).build());
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String username, String role, Object body)
            throws Exception {
        request.with(user(username).roles(role)).with(csrf()).header("Origin", "https://qms-test.kro.kr");
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        ResultActions result = mockMvc.perform(request);
        entityManager.flush();
        return result;
    }

    private long requestId(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private NonConformanceReport newNcr(String number, String author) {
        NonConformanceReport ncr = ncrRepository.saveAndFlush(NonConformanceReport.builder().ncrNumber(number)
                .title("부적합").itemCode("ITEM").productName("제품").lotNumber("LOT-" + number)
                .occurredDate(LocalDate.now()).defectDescription("내용")
                .dispositionType(NcrDispositionType.SCRAP).build());
        // 감사 리스너가 작성자를 덮어쓰므로 직접 지정한다.
        entityManager.createNativeQuery("UPDATE ncr_reports SET created_by = ?1 WHERE id = ?2")
                .setParameter(1, author).setParameter(2, ncr.getId()).executeUpdate();
        entityManager.clear();
        return ncrRepository.findById(ncr.getId()).orElseThrow();
    }

    private CapaRecord newCapa(String number, String author) {
        return capaRepository.saveAndFlush(CapaRecord.builder().capaNumber(number).title("시정조치")
                .sourceType(CapaSourceType.values()[0]).category(CapaCategory.values()[0])
                .riskLevel(CapaRiskLevel.values()[0]).status(CapaStatus.INITIATED).problemDescription("문제")
                .assignedTo("담당").targetCompletionDate(LocalDate.now()).createdBy(author).updatedBy(author)
                .effectivenessResult(EffectivenessResult.EFFECTIVE).build());
    }

    private boolean releaseBlocked(NonConformanceReport ncr) throws Exception {
        String body = call(get("/api/ncr/check-release-eligibility").param("lotNumber", ncr.getLotNumber()),
                "approver", "QUALITY", null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return !objectMapper.readTree(body).get("eligible").asBoolean();
    }

    @Test
    @DisplayName("NCR 취소: 사유 필수, 요청자·작성자 승인 403, 다른 승인자만 VOID, 승인 전에는 출하 차단 유지")
    void ncrCancellation() throws Exception {
        NonConformanceReport ncr = newNcr("NCR-CXL-001", "author");
        String base = "/api/ncr/" + ncr.getId() + "/cancellation-requests";

        call(post(base), "requester", "QUALITY", Map.of("reason", " ")).andExpect(status().isBadRequest());
        long id = requestId(call(post(base), "requester", "QUALITY", Map.of("reason", "중복 접수"))
                .andExpect(status().isCreated()));
        call(post(base), "other", "QUALITY", Map.of("reason", "또 요청")).andExpect(status().isConflict());
        assertThat(releaseBlocked(ncr)).isTrue();

        call(post(base + "/" + id + "/approve"), "requester", "QUALITY", null).andExpect(status().isForbidden());
        call(post(base + "/" + id + "/approve"), "author", "ADMIN", null).andExpect(status().isForbidden());
        // 직책이 없는 품질 담당자는 승인할 수 없다.
        call(post(base + "/" + id + "/approve"), "staff", "QUALITY", null).andExpect(status().isForbidden());
        call(post(base + "/" + id + "/approve"), "outsider", "QUALITY", null).andExpect(status().isForbidden());
        call(post(base + "/" + id + "/approve"), "nocell", "USER", null).andExpect(status().isForbidden());
        assertThat(ncrRepository.findById(ncr.getId()).orElseThrow().getStatus()).isEqualTo(NcrStatus.SUBMITTED);

        call(post(base + "/" + id + "/approve"), "approver", "QUALITY", Map.of("comment", "확인"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VOID"));
        call(get(base), "approver", "QUALITY", null)
                .andExpect(jsonPath("$[0].status").value("APPROVED"))
                .andExpect(jsonPath("$[0].reason").value("중복 접수"))
                .andExpect(jsonPath("$[0].requestedBy").value("requester"))
                .andExpect(jsonPath("$[0].decidedBy").value("approver"));
        assertThat(releaseBlocked(ncr)).isFalse();
        verify(auditLogService).log(eq("NCR"), eq(ncr.getId()), eq("CANCEL_APPROVE"), eq("approver"), isNull(),
                eq("approver"), isNull(), isNull(), anyString(), eq("SUBMITTED"), anyString());
    }

    @Test
    @DisplayName("CAPA 취소: ADMIN도 자기 요청 승인 불가, 반려하면 상태 유지 후 다시 요청 가능")
    void capaCancellation() throws Exception {
        CapaRecord capa = newCapa("CAPA-CXL-001", "author");
        String base = "/api/capa/" + capa.getId() + "/cancellation-requests";

        long first = requestId(call(post(base), "cxl_admin", "ADMIN", Map.of("reason", "오입력")));
        call(post(base + "/" + first + "/approve"), "cxl_admin", "ADMIN", null).andExpect(status().isForbidden());
        call(post(base + "/" + first + "/reject"), "approver", "QUALITY", Map.of("comment", ""))
                .andExpect(status().isBadRequest());
        call(post(base + "/" + first + "/reject"), "approver", "QUALITY", Map.of("comment", "유지 필요"))
                .andExpect(status().isOk());
        assertThat(capaRepository.findById(capa.getId()).orElseThrow().getStatus()).isEqualTo(CapaStatus.INITIATED);

        long second = requestId(call(post(base), "cxl_admin", "ADMIN", Map.of("reason", "재요청")));
        call(put("/api/capa/" + capa.getId() + "/close"), "approver", "QUALITY", Map.of("closureComment", "완료"))
                .andExpect(status().isConflict());
        call(post(base + "/" + second + "/approve"), "approver", "QUALITY", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VOID"));
        call(get(base), "approver", "QUALITY", null).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("종결: 작성자 본인은 403, 다른 담당자는 가능")
    void closingOwnRecord() throws Exception {
        NonConformanceReport ncr = newNcr("NCR-CLS-001", "author");
        CapaRecord capa = newCapa("CAPA-CLS-001", "author");

        call(post("/api/ncr/" + ncr.getId() + "/close"), "author", "ADMIN", Map.of("closureRemarks", "완료"))
                .andExpect(status().isForbidden());
        call(put("/api/capa/" + capa.getId() + "/close"), "author", "ADMIN", Map.of("closureComment", "완료"))
                .andExpect(status().isForbidden());
        call(post("/api/ncr/" + ncr.getId() + "/close"), "approver", "QUALITY", Map.of("closureRemarks", "완료"))
                .andExpect(status().isOk());
        call(put("/api/capa/" + capa.getId() + "/close"), "approver", "QUALITY", Map.of("closureComment", "완료"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("조치 항목: 삭제 대신 사유를 남기고 취소하며, 취소 항목은 종결을 막지 않는다")
    void actionItemCancel() throws Exception {
        NonConformanceReport ncr = newNcr("NCR-ACT-001", "author");
        NcrActionItem ncrAction = ncrActionRepository.saveAndFlush(NcrActionItem.builder().ncrReport(ncr)
                .description("조치").assignee("담당").build());
        CapaRecord capa = newCapa("CAPA-ACT-001", "author");
        CapaActionItem capaAction = capaActionRepository.saveAndFlush(CapaActionItem.builder().capaRecord(capa)
                .actionType(CapaActionType.values()[0]).title("과제").description("내용").assignedTo("담당")
                .targetDate(LocalDate.now()).createdBy("author").updatedBy("author").build());
        entityManager.clear();

        call(post("/api/ncr/actions/" + ncrAction.getId() + "/cancel"), "approver", "QUALITY", Map.of("reason", ""))
                .andExpect(status().isBadRequest());
        String ncrCancel = "/api/ncr/actions/" + ncrAction.getId() + "/cancel";
        long ncrRequest = requestId(call(post(ncrCancel), "requester", "QUALITY", Map.of("reason", "불필요"))
                .andExpect(status().isCreated()));
        long capaRequest = requestId(call(post("/api/capa/actions/" + capaAction.getId() + "/cancel"),
                "requester", "QUALITY", Map.of("reason", "불필요")).andExpect(status().isCreated()));
        call(post(ncrCancel), "requester", "QUALITY", Map.of("reason", "또")).andExpect(status().isConflict());
        entityManager.clear();

        // 승인 전에는 과제가 그대로이고, 처리와 종결이 막힌다.
        assertThat(ncrActionRepository.findById(ncrAction.getId()).orElseThrow().getStatus())
                .isNotEqualTo(NcrActionStatus.CANCELLED);
        call(patch("/api/ncr/actions/" + ncrAction.getId() + "/complete"), "approver", "QUALITY", null)
                .andExpect(status().isConflict());
        call(put("/api/capa/" + capa.getId() + "/close"), "approver", "QUALITY", Map.of("closureComment", "완료"))
                .andExpect(status().isConflict());

        String ncrApprove = "/api/ncr/" + ncr.getId() + "/cancellation-requests/" + ncrRequest + "/approve";
        String capaApprove = "/api/capa/" + capa.getId() + "/cancellation-requests/" + capaRequest + "/approve";
        call(post(ncrApprove), "requester", "QUALITY", null).andExpect(status().isForbidden());
        call(post(ncrApprove), "outsider", "QUALITY", null).andExpect(status().isForbidden());
        call(post(ncrApprove), "approver", "QUALITY", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"));
        call(post(capaApprove), "approver", "QUALITY", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INITIATED"));
        entityManager.clear();

        assertThat(ncrActionRepository.findById(ncrAction.getId()).orElseThrow().getStatus())
                .isEqualTo(NcrActionStatus.CANCELLED);
        assertThat(capaActionRepository.findById(capaAction.getId()).orElseThrow().getStatus()).isEqualTo("CANCELLED");
        call(get("/api/capa/" + capa.getId() + "/cancellation-requests"), "approver", "QUALITY", null)
                .andExpect(jsonPath("$[0].status").value("APPROVED"))
                .andExpect(jsonPath("$[0].itemId").value(capaAction.getId()))
                .andExpect(jsonPath("$[0].decidedBy").value("approver"));
        call(put("/api/capa/" + capa.getId() + "/close"), "approver", "QUALITY", Map.of("closureComment", "완료"))
                .andExpect(status().isOk());
    }

    @Test
    void capaListDateRangeUsesCreatedDate() throws Exception {
        CapaRecord capa = newCapa("CAPA-RANGE-1", "author");
        capa.setTargetCompletionDate(LocalDate.now().plusMonths(2));
        capaRepository.save(capa);
        String today = LocalDate.now().toString();

        call(get("/api/capa?keyword=CAPA-RANGE-1&startDate=" + today + "&endDate=" + today), "approver", "QUALITY", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    @DisplayName("작성자는 직책이 있어도 남의 취소 요청을 반려할 수 없다")
    void authorCannotReject() throws Exception {
        NonConformanceReport ncr = newNcr("NCR-CXL-AUTHOR", "approver");
        String base = "/api/ncr/" + ncr.getId() + "/cancellation-requests";
        long id = requestId(call(post(base), "requester", "QUALITY", Map.of("reason", "중복 접수"))
                .andExpect(status().isCreated()));
        call(post(base + "/" + id + "/reject"), "approver", "QUALITY", Map.of("comment", "유지"))
                .andExpect(status().isForbidden());
    }
}
