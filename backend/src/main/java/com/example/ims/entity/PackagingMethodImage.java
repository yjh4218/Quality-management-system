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
 * [기능 정의] 포장사양서 내 포장방법·적재 예시 이미지 및 캔버스 주석 데이터 엔티티입니다.
 * [매핑 테이블명] `packaging_method_images`
 * [주요 연관관계(FK)] `packaging_spec_id` (`packaging_specifications.id` 논리 참조)
 * [감사/동시성 정책] `deleted_at` 기반 소프트 삭제, 표시 순서(`display_order`) 및 주석 JSON(`annotations_json`) 보관
 */
@Entity
@Table(name = "packaging_method_images")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingMethodImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "packaging_spec_id", nullable = false)
    private Long packagingSpecId;

    @Column(name = "image_url", nullable = false, length = 500)
    private String imageUrl;

    @Column(name = "image_path", length = 500)
    private String imagePath;

    @Column(name = "display_order")
    private Double displayOrder;

    @Column(name = "layout_width_px")
    private Integer layoutWidthPx;

    @Column(name = "layout_height_px")
    private Integer layoutHeightPx;

    @Column(name = "annotations_json", columnDefinition = "TEXT")
    private String annotationsJson;

    @Column(name = "caption_text", columnDefinition = "TEXT")
    private String captionText;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}
