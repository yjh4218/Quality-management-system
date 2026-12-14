package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 포장 공간 비율 및 용적률 법적/사내 기준 규칙 엔티티
 * [매핑 테이블명] packaging_space_rules
 * [주요 연관관계(FK)] 독립 기준표 (포장유형/제품유형별 기준치)
 * [감사/동시성 정책] 기준 데이터로 별도 소프트 삭제 없이 관리
 */
@Entity
@Table(name = "packaging_space_rules", indexes = {
    @Index(name = "idx_packaging_space_rules_country", columnList = "country_code")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingSpaceRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_key", nullable = false, unique = true, length = 60)
    private String ruleKey;

    @Column(name = "country_code", nullable = false, length = 10)
    private String countryCode;

    @Column(name = "rule_name", nullable = false, length = 150)
    private String ruleName;

    @Column(name = "max_ratio_pct")
    private Double maxRatioPct;

    @Column(name = "exempt_volume_ml")
    private Double exemptVolumeMl;

    @Column(name = "cushion_allowance_mm")
    private Double cushionAllowanceMm;

    @Builder.Default
    @Column(name = "count_void_fill_as_empty", nullable = false)
    private Boolean countVoidFillAsEmpty = false;

    @Column(name = "max_layers")
    private Integer maxLayers;

    @Column(name = "law_name", length = 255)
    private String lawName;

    @Column(name = "effective_date", length = 30)
    private String effectiveDate;

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String notes;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
