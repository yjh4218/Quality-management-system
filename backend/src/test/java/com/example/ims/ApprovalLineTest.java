package com.example.ims;

import com.example.ims.dto.ApprovalSubmitRequestDto;
import com.example.ims.entity.*;
import com.example.ims.service.ApprovalService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 결재선: 파트장 → 팀장, 자기 직책 이하는 생략, 팀장 상신은 본부장, 대신 결재할 사람을 자동 지정하지 않는다. */
@SpringBootTest
@ActiveProfiles("ci")
@Transactional
class ApprovalLineTest {

    @Autowired private ApprovalService approvalService;
    @Autowired private EntityManager entityManager;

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
}
