package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 협력 제조사·부자재 공급업체 마스터 엔티티입니다.
 * [매핑 테이블명] `manufacturers`
 * [주요 연관관계(FK)] `files` (`@OneToMany` -> `ManufacturerFile`)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제, 식별코드(`identificationCode`), JPA Auditing 적용
 */
@Entity
@Table(name = "manufacturers")
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
@Getter
@Setter
@ToString(exclude = "files")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@lombok.EqualsAndHashCode(onlyExplicitlyIncluded = true)
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class Manufacturer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @lombok.EqualsAndHashCode.Include
    private Long id;

    @org.springframework.data.annotation.CreatedDate
    private LocalDateTime createdAt;

    @org.springframework.data.annotation.LastModifiedDate
    private LocalDateTime updatedAt;

    @Column(nullable = false, unique = true)
    @jakarta.validation.constraints.NotBlank(message = "제조사명은 필수입니다.")
    private String name; // 제조사명

    private String category; // 제조사 구분 (화장품, 부자재, 공산품, 반려동물 제품)
    private String identificationCode; // 제조사 식별코드
    private String manufacturerCode; // 제조사 고유 코드 (신규 추가)

    private String contactPerson; // 담당자명
    private String department; // 소속팀
    private String position; // 직급
    private String homepage;
    private String description;

    @Builder.Default
    private boolean active = true; // Legacy active flag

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

    private String phoneNumber; // 전화번호
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.example.ims.config.MakerEmailSerializer.class)
    private String email; // 메일주소

    @OneToMany(mappedBy = "manufacturer", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 50)
    @com.fasterxml.jackson.annotation.JsonManagedReference("manufacturer-files")
    @Builder.Default
    private java.util.List<ManufacturerFile> files = new java.util.ArrayList<>();
}
