package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import lombok.ToString;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 문서 유형별 전자결재선 버전 관리 템플릿 엔티티입니다.
 * [매핑 테이블명] `approval_templates`
 * [주요 연관관계(FK)] `doc_type_id` -> `approval_doc_types.id`, `created_by` -> `users.id`, `steps` (`@OneToMany`)
 * [감사/동시성 정책] 버전(`version`) 이력 보존 및 `is_current` 현행 템플릿 플래그 관리
 */
@Entity
@Table(name = "approval_templates")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doc_type_id", nullable = false)
    private ApprovalDocType docType;

    @Builder.Default
    @Column(nullable = false)
    private Integer version = 1;

    @Builder.Default
    @Column(name = "is_current", nullable = false)
    private Boolean isCurrent = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "template", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("stepOrder ASC")
    @Builder.Default
    @ToString.Exclude
    private List<ApprovalTemplateStep> steps = new ArrayList<>();
}
