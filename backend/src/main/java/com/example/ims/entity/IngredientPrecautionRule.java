package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 화장품 전성분 함량 기준에 따른 사용상 주의사항 자동 매칭 규칙 엔티티입니다.
 * [매핑 테이블명] `ingredient_precaution_rules`
 * [주요 연관관계(FK)] 없음 (`ingredient_name_kr`, `ingredient_name_en` 인덱스 기반 매칭)
 * [감사/동시성 정책] 비교 연산자(`GTE`/`GT`/`LTE`/`LT`/`EQ`/`ALWAYS`), 임계치(`%`/`ppm`) 및 활성 여부 관리
 */
@Entity
@Table(name = "ingredient_precaution_rules", indexes = {
    @Index(name = "idx_prec_rule_name_kr", columnList = "ingredientNameKr"),
    @Index(name = "idx_prec_rule_name_en", columnList = "ingredientNameEn")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngredientPrecautionRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ingredient_name_kr", length = 500, nullable = false)
    private String ingredientNameKr;

    @Column(name = "ingredient_name_en", length = 500)
    private String ingredientNameEn;

    @Column(name = "cas_number", length = 100)
    private String casNumber;

    @Column(length = 20, nullable = false)
    @Builder.Default
    private String operator = "GTE"; // GTE, GT, LTE, LT, EQ, ALWAYS

    @Column(name = "threshold_percent")
    private Double thresholdPercent;

    @Column(name = "threshold_ppm")
    private Double thresholdPpm;

    @Column(name = "product_category", length = 100)
    @Builder.Default
    private String productCategory = "ALL";

    @Column(name = "precaution_type", length = 100, nullable = false)
    private String precautionType; // MANDATORY_WARNING, ALLERGEN_LABEL, USAGE_LIMIT

    @Column(name = "precaution_title", length = 500, nullable = false)
    private String precautionTitle;

    @Column(name = "precaution_content", columnDefinition = "TEXT", nullable = false)
    private String precautionContent;

    @Column(name = "regulation_source", length = 500)
    private String regulationSource;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
