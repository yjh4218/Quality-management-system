package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * [기능 정의] 제조사 감리 템플릿의 개별 세부 점검 항목 엔티티입니다.
 * [매핑 테이블명] `audit_template_items`
 * [주요 연관관계(FK)] `group_id` -> `audit_template_groups.id`
 * [감사/동시성 정책] `is_active` 활성 여부 및 `displayOrder` 표시 순서 관리
 */
@Entity
@Table(name = "audit_template_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class AuditTemplateItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    @com.fasterxml.jackson.annotation.JsonBackReference("group-items")
    private AuditTemplateGroup group;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String itemContent; // 세부항목 내용

    private int displayOrder;

    @Builder.Default
    @Column(name = "is_active")
    private boolean active = true;
}
