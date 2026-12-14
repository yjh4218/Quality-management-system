package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 자사 및 취급 브랜드 마스터 엔티티입니다.
 * [매핑 테이블명] `brands`
 * [주요 연관관계(FK)] 없음 (`products.brand_id`에서 참조)
 * [감사/동시성 정책] `@Formula`로 활성 제품 수(`productCount`) 동적 집계, JPA Auditing 적용
 */
@Entity
@Table(name = "brands")
@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@lombok.EqualsAndHashCode(onlyExplicitlyIncluded = true)
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class Brand {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @lombok.EqualsAndHashCode.Include
    private Long id;

    @org.springframework.data.annotation.CreatedDate
    private LocalDateTime createdAt;

    @org.springframework.data.annotation.LastModifiedDate
    private LocalDateTime updatedAt;

    @Column(nullable = false, unique = true)
    @jakarta.validation.constraints.NotBlank(message = "브랜드명은 필수입니다.")
    private String name; // 브랜드명

    @Builder.Default
    @Column(nullable = false)
    private String type = "기타"; // 브랜드 유형 (스킨케어, 메이크업, 바디케어 등)

    @org.hibernate.annotations.Formula("(SELECT COUNT(*) FROM products p WHERE p.brand_id = id AND (p.is_deleted = false OR p.is_deleted IS NULL))")
    private Integer productCount;
}
