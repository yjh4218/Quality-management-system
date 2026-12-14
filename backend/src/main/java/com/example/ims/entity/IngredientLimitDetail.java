package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 규제 원료별 국가(KR/EU/CN/US/JP)·제품유형별 배합한도(%) 상세 엔티티입니다.
 * [매핑 테이블명] `ingredient_limit_details`
 * [주요 연관관계(FK)] `ingredient_id` -> `regulatory_ingredients.id` (`@ManyToOne`)
 * [감사/동시성 정책] 수동 등록 여부(`isManual`) 및 `@PrePersist` 생성시각 기록
 */
@Entity
@Table(name = "ingredient_limit_details")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngredientLimitDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ingredient_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private RegulatoryIngredient ingredient;

    private String country; // KR, EU, CN, US, JP
    
    private String productType; // RINSE_OFF, LEAVE_ON, LIP, EYE, etc.
    
    private Double limitPercent;
    
    @Column(columnDefinition = "TEXT")
    private String conditionText;
    
    private boolean isManual;
    
    private LocalDateTime createdAt;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
