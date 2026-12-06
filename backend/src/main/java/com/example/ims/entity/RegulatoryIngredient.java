package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "regulatory_ingredients", indexes = {
    @Index(name = "idx_reg_inci", columnList = "inciName"),
    @Index(name = "idx_reg_korean", columnList = "koreanName")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegulatoryIngredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 1000)
    private String inciName; // International Nomenclature Cosmetic Ingredient

    @Column(length = 2000)
    private String koreanName;

    private String casNumber;

    @Column(length = 50)
    private String sourceApi; // REGL, INGD, MANUAL, LEGACY

    @Column(columnDefinition = "TEXT")
    private String origin;

    @Column(length = 500)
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
        this.inciName = truncate(this.inciName, MAX_INCI_LEN);
        this.koreanName = truncate(this.koreanName, MAX_KOR_LEN);
        this.casNumber = truncate(this.casNumber, MAX_CAS_LEN);
        this.sourceApi = truncate(this.sourceApi, MAX_STATUS_LEN);
        this.synonym = truncate(this.synonym, MAX_SYNONYM_LEN);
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
