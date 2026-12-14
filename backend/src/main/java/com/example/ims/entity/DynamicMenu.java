package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 사이드바 동적 메뉴 트리 및 화면 연결 메타데이터 엔티티입니다.
 * [매핑 테이블명] `dynamic_menu`
 * [주요 연관관계(FK)] `parent_id` -> `dynamic_menu.id` (자기참조), `screen_id` -> `dynamic_screen.id`
 * [감사/동시성 정책] `menu_code` 유니크 제약 및 `is_active`, `menu_order` 정렬 순서 관리
 */
@Entity
@Table(name = "dynamic_menu", indexes = {
    @Index(name = "idx_dyn_menu_code", columnList = "menu_code", unique = true),
    @Index(name = "idx_dyn_menu_parent", columnList = "parent_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicMenu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private DynamicMenu parent;

    @Column(name = "menu_name", nullable = false, length = 100)
    private String menuName;

    @Column(name = "menu_code", unique = true, nullable = false, length = 50)
    private String menuCode;

    @Builder.Default
    @Column(name = "menu_order")
    private Integer menuOrder = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "screen_id")
    private DynamicScreen screen;

    @Column(length = 50)
    private String icon;

    @Builder.Default
    @Column(name = "menu_type", length = 20)
    private String menuType = "DYNAMIC";

    @Builder.Default
    @Column(name = "is_active")
    private Boolean isActive = true;
}
