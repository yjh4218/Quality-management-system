package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * [기능 정의] 제조사 감리 평가의 개별 점검 항목별 점수(1~5) 및 비고 엔티티입니다.
 * [매핑 테이블명] `manufacturer_audit_results`
 * [주요 연관관계(FK)] `audit_id` -> `manufacturer_audits.id`, `item_id` -> `audit_template_items.id`
 * [감사/동시성 정책] `@JsonBackReference`로 양방향 직렬화 순환 참조 방지
 */
@Entity
@Table(name = "manufacturer_audit_results")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ManufacturerAuditResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "audit_id")
    @com.fasterxml.jackson.annotation.JsonBackReference("audit-results")
    private ManufacturerAudit audit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    private AuditTemplateItem item;

    private int score; // 1-5

    @Column(columnDefinition = "TEXT")
    private String remarks;
}
