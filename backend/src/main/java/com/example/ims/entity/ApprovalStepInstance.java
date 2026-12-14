package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 문서의 개별 결재/합의/참조 단계 인스턴스 엔티티입니다.
 * [매핑 테이블명] `approval_step_instances`
 * [주요 연관관계(FK)] `document_id` -> `approval_documents.id`, `assignee_user_id` -> `users.id`
 * [감사/동시성 정책] 단계 순서(`step_order`), 유형(`APPROVAL`/`CONSENSUS`/`REFERENCE`), 처리 상태 및 처리/열람 시각 기록
 */
@Entity
@Table(name = "approval_step_instances", indexes = {
    @Index(name = "idx_approval_step_inst_doc", columnList = "document_id"),
    @Index(name = "idx_approval_step_inst_assignee", columnList = "assignee_user_id, status")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalStepInstance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    @ToString.Exclude
    private ApprovalDocument document;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    @Column(name = "step_type", nullable = false, length = 20)
    private String stepType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_user_id", nullable = false)
    private User assigneeUser;

    @Builder.Default
    @Column(name = "is_adhoc", nullable = false)
    private Boolean isAdhoc = false;

    @Builder.Default
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;
}
