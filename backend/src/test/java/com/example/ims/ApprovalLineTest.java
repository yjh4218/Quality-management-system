package com.example.ims;

import com.example.ims.dto.ApprovalSubmitRequestDto;
import com.example.ims.entity.*;
import com.example.ims.service.ApprovalService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 결재선: 파트장 → 팀장, 자기 직책 이하는 생략, 팀장 상신은 본부장, 대신 결재할 사람을 자동 지정하지 않는다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ApprovalLineTest {

    @Autowired private ApprovalService approvalService;
    @Autowired private EntityManager entityManager;
    @Autowired private MockMvc mockMvc;

    private Department dept;
    private User staff;
    private User partLeader;
    private User teamLeader;
    private User divisionHead;

    @BeforeEach
    void setUp() {
        dept = Department.builder().companyName("더파운더즈").code("LINE").name("결재선시험파트").build();
        entityManager.persist(dept);
        staff = user("line_staff");
        partLeader = user("line_part");
        teamLeader = user("line_team");
        divisionHead = user("line_division");
        ApprovalDocType docType = ApprovalDocType.builder().code("LINE_TEST").name("결재선 시험").sourceTable("claims").build();
        entityManager.persist(docType);
        ApprovalTemplate template = ApprovalTemplate.builder().docType(docType).version(1).isCurrent(true)
                .createdBy(staff).build();
        entityManager.persist(template);
        int order = 1;
        for (String role : List.of("DEPUTY_HEAD", "DEPT_HEAD")) {
            entityManager.persist(ApprovalTemplateStep.builder().template(template).stepOrder(order++)
                    .stepType("APPROVAL").assigneeType("SUBMITTER_MANAGER").assigneeRole(role).isRequired(true).build());
        }
        entityManager.flush();
        entityManager.clear();
    }

    private User user(String username) {
        User u = User.builder().username(username).name(username).password("x").role("ROLE_QUALITY")
                .companyName("더파운더즈").department("결재선시험파트").enabled(true).build();
        entityManager.persist(u);
        return u;
    }

    private void assign(String roleCode, User user) {
        entityManager.persist(DepartmentRole.builder().department(entityManager.getReference(Department.class, dept.getId()))
                .roleCode(roleCode).user(entityManager.getReference(User.class, user.getId())).build());
        entityManager.flush();
    }

    private List<Long> submit(User submitter, boolean addDivisionHead) {
        Long id = approvalService.submitApproval(ApprovalSubmitRequestDto.builder().docTypeCode("LINE_TEST")
                .title("시험").addDivisionHead(addDivisionHead).build(), submitter.getUsername()).getId();
        entityManager.flush();
        return entityManager.createQuery("select s.assigneeUser.id from ApprovalStepInstance s "
                        + "where s.document.id = :id order by s.stepOrder", Long.class)
                .setParameter("id", id).getResultList();
    }

    @Test
    @DisplayName("직책 미지정이면 다른 사람에게 넘기지 않고 상신을 막는다")
    void blocksWithoutPosition() {
        assign("DEPT_HEAD", teamLeader);
        assertThatThrownBy(() -> submit(staff, false)).hasMessageContaining("결재자를 지정하세요").hasMessageContaining("파트장");
    }

    @Test
    @DisplayName("실무자는 파트장→팀장, 선택하면 본부장이 마지막에 붙는다")
    void staffLine() {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        assertThat(submit(staff, false)).containsExactly(partLeader.getId(), teamLeader.getId());
        assertThatThrownBy(() -> submit(staff, true)).hasMessageContaining("본부장");
        assign("DIVISION_HEAD", divisionHead);
        assertThat(submit(staff, true)).containsExactly(partLeader.getId(), teamLeader.getId(), divisionHead.getId());
    }

    @Test
    @DisplayName("직접 지정으로 본인·관리자를 결재자에 넣을 수 없다")
    void rejectsSelfAndAdmin() {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        User admin = user("line_admin");
        admin.setRole("ROLE_ADMIN");
        entityManager.flush();
        for (Long uid : List.of(staff.getId(), admin.getId())) {
            assertThatThrownBy(() -> approvalService.submitApproval(ApprovalSubmitRequestDto.builder()
                    .docTypeCode("LINE_TEST").title("시험").adhocApproverUserIds(List.of(uid)).build(), staff.getUsername()))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("파트장 상신은 팀장만, 팀장 상신은 본부장")
    void leaderLines() {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        assertThat(submit(partLeader, false)).containsExactly(teamLeader.getId());
        assertThatThrownBy(() -> submit(teamLeader, false)).hasMessageContaining("본부장");
        assign("DIVISION_HEAD", divisionHead);
        assertThat(submit(teamLeader, false)).containsExactly(divisionHead.getId());
    }

    @Test
    @DisplayName("지정 결재자가 상신자 본인이면 단계를 빼지 않고 상신을 막는다")
    void blocksSelfAsDesignatedApprover() {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        entityManager.createQuery("update ApprovalTemplateStep s set s.assigneeType = 'USER', s.assigneeUserId = :uid "
                        + "where s.stepOrder = 2 and s.template.docType.code = 'LINE_TEST'")
                .setParameter("uid", staff.getId()).executeUpdate();
        entityManager.clear();
        assertThatThrownBy(() -> submit(staff, false))
                .hasMessageContaining("결재자를 다시 지정하세요").hasMessageContaining("본인");
    }

    @Test
    @DisplayName("재상신은 최신 결재선을 쓰고 이전 결재선을 이력에 남긴다")
    void resubmitUsesCurrentLine() {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        Long id = approvalService.submitApproval(ApprovalSubmitRequestDto.builder().docTypeCode("LINE_TEST")
                .title("시험").build(), staff.getUsername()).getId();
        entityManager.flush();
        approvalService.recall(id, staff.getUsername());
        entityManager.flush();
        entityManager.clear();

        ApprovalTemplate old = entityManager.createQuery(
                "select t from ApprovalTemplate t where t.docType.code = 'LINE_TEST'", ApprovalTemplate.class)
                .getSingleResult();
        old.setIsCurrent(false);
        ApprovalTemplate next = ApprovalTemplate.builder().docType(old.getDocType()).version(2).isCurrent(true)
                .createdBy(old.getCreatedBy()).build();
        entityManager.persist(next);
        entityManager.persist(ApprovalTemplateStep.builder().template(next).stepOrder(1).stepType("APPROVAL")
                .assigneeType("SUBMITTER_MANAGER").assigneeRole("DEPT_HEAD").isRequired(true).build());
        entityManager.flush();
        entityManager.clear();

        approvalService.resubmit(id, ApprovalSubmitRequestDto.builder().docTypeCode("LINE_TEST").build(),
                staff.getUsername());
        entityManager.flush();
        entityManager.clear();

        assertThat(entityManager.createQuery("select s.assigneeUser.id from ApprovalStepInstance s "
                        + "where s.document.id = :id", Long.class).setParameter("id", id).getResultList())
                .containsExactly(teamLeader.getId());
        assertThat(entityManager.createQuery("select l.detailJson from ApprovalHistoryLog l "
                        + "where l.document.id = :id and l.action = 'PREVIOUS_LINE'", String.class)
                .setParameter("id", id).getSingleResult())
                .contains("v1", "line_part", "line_team");
    }

    @Test
    @DisplayName("직책 담당자가 시스템 관리자면 그 직책은 없는 것으로 보고 상신을 막는다")
    void adminInPositionIsNotAnApprover() {
        User admin = user("line_admin");
        admin.setRole("ROLE_ADMIN");
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", admin);
        assertThatThrownBy(() -> submit(staff, false)).hasMessageContaining("결재자를 지정하세요").hasMessageContaining("팀장");
    }

    @Test
    @DisplayName("자기 차례가 아닌 결재자와 결재선에 없는 관리자는 승인할 수 없다")
    void onlyCurrentApproverCanApprove() {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        User admin = user("line_admin");
        admin.setRole("ROLE_ADMIN");
        Long id = approvalService.submitApproval(ApprovalSubmitRequestDto.builder().docTypeCode("LINE_TEST")
                .title("시험").build(), staff.getUsername()).getId();
        entityManager.flush();

        for (String username : List.of(teamLeader.getUsername(), admin.getUsername())) {
            assertThatThrownBy(() -> approvalService.approve(id, null, username))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("승인 권한이 없");
        }

        approvalService.approve(id, null, partLeader.getUsername());
        entityManager.flush();
        entityManager.clear();

        assertThat(entityManager.createQuery("select s.status from ApprovalStepInstance s "
                        + "where s.document.id = :id order by s.stepOrder", String.class)
                .setParameter("id", id).getResultList()).containsExactly("APPROVED", "PENDING");
        assertThat(entityManager.find(com.example.ims.entity.ApprovalDocument.class, id).getStatus()).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("상세 응답에 결재자·처리자 이름이 들어가고, 참여자가 아닌 계정은 열람할 수 없다")
    void detailContainsNames() throws Exception {
        assign("DEPUTY_HEAD", partLeader);
        assign("DEPT_HEAD", teamLeader);
        Long id = approvalService.submitApproval(ApprovalSubmitRequestDto.builder().docTypeCode("LINE_TEST")
                .title("시험").build(), staff.getUsername()).getId();
        entityManager.flush();
        entityManager.clear();

        // 메뉴 권한 검사는 통과시키고, 열람 권한은 서비스가 DB 사용자(관리자 아님)로 판정하게 한다.
        mockMvc.perform(get("/api/approvals/" + id).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(staff.getUsername()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps[0].assigneeUsername").value("line_part"))
                .andExpect(jsonPath("$.steps[0].assigneeUserName").value("line_part"))
                .andExpect(jsonPath("$.historyLogs[0].actorUsername").value("line_staff"))
                .andExpect(jsonPath("$.historyLogs[0].actorUserName").value("line_staff"));
        mockMvc.perform(get("/api/approvals/" + id).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(divisionHead.getUsername()).roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

}
