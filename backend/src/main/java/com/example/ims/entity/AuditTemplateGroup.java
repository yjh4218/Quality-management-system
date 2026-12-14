package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 제조사 감리 템플릿 내 대분류 점검 그룹 엔티티입니다.
 * [매핑 테이블명] `audit_template_groups`
 * [주요 연관관계(FK)] `template_id` -> `audit_templates.id`, `items` (`@OneToMany` -> `AuditTemplateItem`)
 * [감사/동시성 정책] `displayOrder` 순 정렬 및 `@BatchSize(size = 50)` 세부 항목 로딩
 */
@Entity
@Table(name = "audit_template_groups")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class AuditTemplateGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    @com.fasterxml.jackson.annotation.JsonBackReference("template-groups")
    private AuditTemplate template;

    @Column(nullable = false)
    private String groupName; // 점검항목명 (운영관리 등)

    private int displayOrder;

    @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonManagedReference("group-items")
    private List<AuditTemplateItem> items = new ArrayList<>();
}
