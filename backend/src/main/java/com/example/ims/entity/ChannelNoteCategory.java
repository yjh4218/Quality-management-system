package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 유통채널별 포장 특이사항 카테고리 마스터 엔티티입니다.
 * [매핑 테이블명] `channel_note_categories`
 * [주요 연관관계(FK)] 없음 (`channel_special_notes.category_id`에서 참조)
 * [감사/동시성 정책] `category_key` 유니크 제약 및 `is_active`, `display_order` 관리
 */
@Entity
@Table(name = "channel_note_categories")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChannelNoteCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "category_key", nullable = false, unique = true, length = 100)
    private String categoryKey;

    @Column(name = "category_label", nullable = false, length = 150)
    private String categoryLabel;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
