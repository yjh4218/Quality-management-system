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
 * [기능 정의] 포장재/부자재 BOM 대분류·세부유형 마스터 엔티티입니다.
 * [매핑 테이블명] `bom_categories`
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `active` 플래그 기반 소프트 비활성화 및 수정자(`updated_by`) 기록
 */
@Entity
@Table(name = "bom_categories")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BomCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Column(name = "main_type", nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "BOM 유형은 필수입니다.")
    private String mainType; // 유형 (예: 용기, 캡, 라벨)

    @Column(name = "sub_type", nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "BOM 세부유형은 필수입니다.")
    private String subType; // 세부유형 (예: PET병, PP)

    @Column(name = "active")
    @Builder.Default
    private boolean active = true; // 삭제(숨김) 여부

    @Column(name = "updated_by")
    private String updatedBy;
}
