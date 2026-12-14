package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * [기능 정의] 제조사 감리 평가의 대분류 그룹별 종합 피드백 엔티티입니다.
 * [매핑 테이블명] `manufacturer_audit_group_results`
 * [주요 연관관계(FK)] `audit_id` -> `manufacturer_audits.id`, `group_id` -> `audit_template_groups.id`
 * [감사/동시성 정책] `@JsonBackReference`로 양방향 직렬화 순환 참조 방지
 */
@Entity
@Table(name = "manufacturer_audit_group_results")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ManufacturerAuditGroupResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "audit_id")
    @com.fasterxml.jackson.annotation.JsonBackReference("audit-group-results")
    private ManufacturerAudit audit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private AuditTemplateGroup group;

    @Column(columnDefinition = "TEXT")
    private String feedback;
}
