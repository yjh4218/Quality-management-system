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
 * [주요 조회 정책] 메뉴+역할 단건 조회 및 `@EntityGraph` 기반 역할별/메뉴별 권한 목록 조회
 */
@Repository
public interface DynamicMenuPermissionRepository extends JpaRepository<DynamicMenuPermission, Long> {
    /**
     * 동적 메뉴 ID와 역할 ID로 접근 권한 설정을 단건 조회합니다.
     *
     * @param menuId 동적 메뉴 ID
     * @param roleId 역할 ID
     * @return 동적 메뉴 권한 (Optional)
     */
    Optional<DynamicMenuPermission> findByMenuIdAndRoleId(Long menuId, Long roleId);

    /**
     * 특정 역할 ID에 부여된 모든 동적 메뉴 접근 권한 목록을 조회합니다.
     *
     * @param roleId 역할 ID
     * @return 역할별 동적 메뉴 권한 목록
     */
    @EntityGraph(attributePaths = {"menu", "role"})
    List<DynamicMenuPermission> findByRoleId(Long roleId);

    /**
     * 특정 동적 메뉴 ID에 설정된 모든 역할별 접근 권한 목록을 조회합니다.
     *
     * @param menuId 동적 메뉴 ID
     * @return 메뉴별 동적 메뉴 권한 목록
     */
    @EntityGraph(attributePaths = {"menu", "role"})
    List<DynamicMenuPermission> findByMenuId(Long menuId);
}

