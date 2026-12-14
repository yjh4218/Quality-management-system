package com.example.ims.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 포장공정 마스터 템플릿의 개별 작업 지시 단계 엔티티입니다.
 * [매핑 테이블명] `packaging_method_template_steps`
 * [주요 연관관계(FK)] `template_id` -> `packaging_method_templates.id` (`@ManyToOne`)
 * [감사/동시성 정책] 단계 순번(`stepNumber`), 작업 지시 내용 및 예시 이미지 URL 관리
 */
@Entity
@Table(name = "packaging_method_template_steps")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingMethodTemplateStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int stepNumber; // 순서 (1, 2, 3...)

    @Column(columnDefinition = "TEXT")
    private String instruction; // 작업 지시 내용

    private String imageUrl; // 작업 이미지 경로

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    @JsonIgnore
    private PackagingMethodTemplate template;
}
