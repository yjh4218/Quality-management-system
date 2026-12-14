package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * [기능 정의] 전자결재 템플릿에 정의된 개별 결재선 단계 엔티티입니다.
 * [매핑 테이블명] `approval_template_steps`
 * [주요 연관관계(FK)] `template_id` -> `approval_templates.id`
 * [감사/동시성 정책] 결재자 지정 방식(`assignee_type`: 역할·부서·지정사용자) 및 조건식(`condition_json`) 보관
 */
@Entity
@Table(name = "approval_template_steps", indexes = {
    @Index(name = "idx_tpl_steps_template_id", columnList = "template_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalTemplateStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false)
    @ToString.Exclude
    private ApprovalTemplate template;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    @Column(name = "step_type", nullable = false, length = 20)
    private String stepType;

    @Column(name = "assignee_type", nullable = false, length = 20)
    private String assigneeType;

    @Column(name = "assignee_role", length = 50)
    private String assigneeRole;

    @Column(name = "assignee_department_id")
    private Long assigneeDepartmentId;

    @Column(name = "assignee_user_id")
    private Long assigneeUserId;

    @Column(name = "condition_json", columnDefinition = "TEXT")
    private String conditionJson;

    @Builder.Default
    @Column(name = "is_required", nullable = false)
    private Boolean isRequired = true;
}
