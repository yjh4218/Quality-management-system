package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적 메뉴별 역할(Role) 단위 CRUD 접근 권한 매핑 엔티티입니다.
 * [매핑 테이블명] `dynamic_menu_permission`
 * [주요 연관관계(FK)] `menu_id` -> `dynamic_menu.id`, `role_id` -> `roles.id`
 * [감사/동시성 정책] `(menu_id, role_id)` 복합 유니크 제약 및 조회/등록/수정/삭제 플래그 관리
 */
@Entity
@Table(name = "dynamic_menu_permission", uniqueConstraints = {
    @UniqueConstraint(name = "uk_dyn_menu_perm", columnNames = {"menu_id", "role_id"})
}, indexes = {
    @Index(name = "idx_dynamic_menu_perm", columnList = "menu_id, role_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicMenuPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "menu_id", nullable = false)
    private DynamicMenu menu;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Builder.Default
    @Column(name = "can_view")
    private Boolean canView = true;

    @Builder.Default
    @Column(name = "can_create")
    private Boolean canCreate = false;

    @Builder.Default
    @Column(name = "can_edit")
    private Boolean canEdit = false;

    @Builder.Default
    @Column(name = "can_delete")
    private Boolean canDelete = false;
}
