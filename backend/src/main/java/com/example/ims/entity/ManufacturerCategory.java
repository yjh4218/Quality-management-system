package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제조사 업종 분류 카테고리(화장품/부자재/공산품 등) 엔티티입니다.
 * [매핑 테이블명] `manufacturer_categories`
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `name` 유니크 제약 및 `is_active` 활성 여부 관리
 */
@Entity
@Table(name = "manufacturer_categories")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ManufacturerCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    @jakarta.validation.constraints.NotBlank(message = "제조사 카테고리명은 필수입니다.")
    private String name;

    @Builder.Default
    @Column(name = "is_active")
    private boolean active = true;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
