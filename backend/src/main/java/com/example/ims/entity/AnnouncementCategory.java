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
 * [기능 정의] 전체공지사항 분류 카테고리(배지 색상·굵기·정렬순서) JPA 엔티티입니다.
 * [매핑 테이블명] `announcement_categories`
 * [주요 연관관계(FK)] 없음 (`announcements.category_id`에서 참조)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제 적용
 */
@Entity
@Table(name = "announcement_categories")
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnnouncementCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    @Builder.Default
    private String color = "#475569";

    @Column(name = "is_bold")
    @Builder.Default
    private boolean isBold = false;

    @Column(name = "sort_order")
    @Builder.Default
    private int sortOrder = 0;

    @Builder.Default
    @Column(name = "is_deleted")
    private boolean isDeleted = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
