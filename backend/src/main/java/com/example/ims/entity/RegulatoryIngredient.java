package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 글로벌 화장품/의약외품 규제 성분 마스터 엔티티
 * [매핑 테이블명] regulatory_ingredients
 * [주요 연관관계(FK)] IngredientLimitDetail(ingredient)
 * [감사/동시성 정책] @PrePersist/@PreUpdate 시 문자열 길이 자동 절삭 및 최종 갱신일시 기록
 */
@Entity
@Table(name = "regulatory_ingredients")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegulatoryIngredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(columnDefinition = "TEXT")
    private String inciName; // International Nomenclature Cosmetic Ingredient

    @Column(columnDefinition = "TEXT")
    private String koreanName;

    @Column(columnDefinition = "TEXT")
    private String casNumber;

    @Column(length = 50)
    private String sourceApi; // REGL, INGD, MANUAL, LEGACY

    @Column(columnDefinition = "TEXT")
    private String origin;

    @Column(columnDefinition = "TEXT")
    private String synonym;

    @Column(length = 50)
    private String krStatus; // ALLOWED, RESTRICTED, PROHIBITED
    private Double krLimit; // Percentage limit

    @Column(length = 50)
    private String euStatus;
    private Double euLimit;

    @Column(length = 50)
    private String cnStatus;
    private Double cnLimit;

    @Column(length = 50)
    private String usStatus;
    private Double usLimit;

    @Column(length = 50)
    private String jpStatus;
    private Double jpLimit;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @OneToMany(mappedBy = "ingredient", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonProperty("limitDetails")
    private java.util.List<IngredientLimitDetail> limitDetails = new java.util.ArrayList<>();

    private LocalDateTime lastUpdated;

    public static final int MAX_INCI_LEN = 1000;
    public static final int MAX_KOR_LEN = 2000;
    public static final int MAX_CAS_LEN = 255;
    public static final int MAX_SYNONYM_LEN = 500;
    public static final int MAX_STATUS_LEN = 50;

    @PrePersist
    @PreUpdate
    public void onUpdate() {
        // P2-4: inciName, koreanName, casNumber, synonym 은 TEXT 확장으로 절삭 없이 원문 보존
        this.sourceApi = truncate(this.sourceApi, MAX_STATUS_LEN);
        this.krStatus = truncate(this.krStatus, MAX_STATUS_LEN);
        this.euStatus = truncate(this.euStatus, MAX_STATUS_LEN);
        this.cnStatus = truncate(this.cnStatus, MAX_STATUS_LEN);
        this.usStatus = truncate(this.usStatus, MAX_STATUS_LEN);
        this.jpStatus = truncate(this.jpStatus, MAX_STATUS_LEN);
        this.lastUpdated = LocalDateTime.now();
    }

    private static String truncate(String val, int maxLen) {
        if (val == null || val.length() <= maxLen) return val;
        return val.substring(0, maxLen);
    }
}
