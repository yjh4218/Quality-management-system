package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적 화면 상단 검색 필터 필드 매핑 엔티티
 * [매핑 테이블명] screen_search_field
 * [주요 연관관계(FK)] DynamicScreen(screen_id), SearchFieldCatalog(catalog_id)
 * [감사/동시성 정책] 검색 필터 노출 순서(displayOrder) 관리
 */
@Entity
@Table(name = "screen_search_field", indexes = {
    @Index(name = "idx_screen_search_field_screen", columnList = "screen_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenSearchField {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "screen_id", nullable = false)
    private DynamicScreen screen;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "catalog_id", nullable = false)
    private SearchFieldCatalog catalog;

    @Builder.Default
    @Column(name = "display_order")
    private Integer displayOrder = 0;
}
