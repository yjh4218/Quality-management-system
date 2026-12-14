package com.example.ims.repository;

import com.example.ims.entity.DynamicMenuPermission;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 동적 메뉴별 역할 접근 권한({@link DynamicMenuPermission}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicMenuPermission} (`dynamic_menu_permissions`)
 * [주요 조회 패턴] 메뉴+역할 단건 조회 및 `@EntityGraph` 기반 역할별/메뉴별 권한 목록 조회
 */
@Repository
public interface DynamicMenuPermissionRepository extends JpaRepository<DynamicMenuPermission, Long> {
    Optional<DynamicMenuPermission> findByMenuIdAndRoleId(Long menuId, Long roleId);

    @EntityGraph(attributePaths = {"menu", "role"})
    List<DynamicMenuPermission> findByRoleId(Long roleId);

    @EntityGraph(attributePaths = {"menu", "role"})
    List<DynamicMenuPermission> findByMenuId(Long menuId);
}

