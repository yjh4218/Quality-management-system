package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 제조사 감리 체크리스트 마스터 템플릿 엔티티입니다.
 * [매핑 테이블명] `audit_templates`
 * [주요 연관관계(FK)] `groups` (`@OneToMany` -> `AuditTemplateGroup`)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제, `@BatchSize(size = 50)` 그룹 로딩
 */
@Entity
@Table(name = "audit_templates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
public class AuditTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    @jakarta.validation.constraints.NotBlank(message = "분류명은 필수입니다.")
    private String classificationName; // 분류명 (화장품 제조사 등)

    private String targetCategory; // 자동 맵핑 대상 제조사 분류 (화장품, 공산품 등)

    @Builder.Default
    @Column(name = "is_active", columnDefinition = "boolean default true")
    private boolean active = true;

    @Builder.Default
    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean deleted = false;

    private LocalDateTime deletedAt;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (deleted == null) deleted = false;
    }

    // [호환성] 기존 코드에서 isDeleted() 호출 시 사용
    public boolean isDeleted() {
        return deleted != null && deleted;
    }

    public void setIsDeleted(boolean val) {
        this.deleted = val;
    }

    @OneToMany(mappedBy = "template", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonManagedReference("template-groups")
    private List<AuditTemplateGroup> groups = new ArrayList<>();
}
