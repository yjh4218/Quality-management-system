package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제품 유형별 표준 포장공정 마스터 템플릿(Feature 2) 엔티티입니다.
 * [매핑 테이블명] `packaging_method_templates`
 * [주요 연관관계(FK)] `steps` (`@OneToMany` -> `PackagingMethodTemplateStep`)
 * [감사/동시성 정책] `productType` 유니크 제약, `@BatchSize(size = 50)` 단계 목록 로딩
 */
@Entity
@Table(name = "packaging_method_templates")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingMethodTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @Enumerated(EnumType.STRING)
    @Column(unique = true, nullable = false)
    private ProductType productType;

    @Builder.Default
    @OneToMany(mappedBy = "template", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 50)
    @OrderBy("stepNumber ASC")
    private java.util.List<PackagingMethodTemplateStep> steps = new java.util.ArrayList<>();

    private String updatedBy;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
