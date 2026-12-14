package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 제조사 정기/신규/비정기 현장 감리 평가 마스터 엔티티입니다.
 * [매핑 테이블명] `manufacturer_audits`
 * [주요 연관관계(FK)] `manufacturer_id` -> `manufacturers.id`, `template_id` -> `audit_templates.id`, `results`/`groupResults` (`@OneToMany`)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제, `@BatchSize(size = 50)` 사진 컬렉션 로딩
 */
@Entity
@Table(name = "manufacturer_audits", indexes = {
    @Index(name = "idx_mfr_audit_date", columnList = "auditDate DESC"),
    @Index(name = "idx_mfr_audit_deleted", columnList = "is_deleted"),
    @Index(name = "idx_mfr_audit_manufacturer", columnList = "manufacturer_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class ManufacturerAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Builder.Default
    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean deleted = false;

    public boolean isDeleted() {
        return deleted != null && deleted;
    }

    public void setIsDeleted(boolean val) {
        this.deleted = val;
    }

    private LocalDateTime deletedAt;

    @Column(nullable = false)
    @jakarta.validation.constraints.NotNull(message = "감사 일자는 필수입니다.")
    private LocalDate auditDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manufacturer_id")
    private Manufacturer manufacturer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    private AuditTemplate template;

    @Column(nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "감사 구분은 필수입니다.")
    private String auditType; // 신규, 정기, 비정기

    private int totalScore;
    private String grade; // A, B, C...

    @Column(columnDefinition = "TEXT")
    private String finalEvaluation;

    @Column(columnDefinition = "TEXT")
    private String positiveFeedback;

    @Column(columnDefinition = "TEXT")
    private String negativeFeedback;

    @ElementCollection
    @CollectionTable(name = "manufacturer_audit_positive_photos", joinColumns = @JoinColumn(name = "audit_id"))
    @Column(name = "photo_url")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private List<String> positivePhotos = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "manufacturer_audit_negative_photos", joinColumns = @JoinColumn(name = "audit_id"))
    @Column(name = "photo_url")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private List<String> negativePhotos = new ArrayList<>();

    private String reportFileUrl;
    private String auditor; // 점검 담당자
    private String modifierInfo;

    @org.springframework.data.annotation.CreatedDate
    private LocalDateTime createdAt;

    @org.springframework.data.annotation.LastModifiedDate
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "audit", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonManagedReference("audit-results")
    private List<ManufacturerAuditResult> results = new ArrayList<>();

    @OneToMany(mappedBy = "audit", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonManagedReference("audit-group-results")
    private List<ManufacturerAuditGroupResult> groupResults = new ArrayList<>();

    @OneToMany(fetch = FetchType.LAZY)
    @JoinColumn(name = "auditId", referencedColumnName = "id", insertable = false, updatable = false)
    @Builder.Default
    private List<ManufacturerAuditHistory> history = new ArrayList<>();
}
