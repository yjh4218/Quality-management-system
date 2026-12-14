package com.example.ims.repository;

import com.example.ims.entity.DynamicMenu;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 동적 사이드바 메뉴 트리({@link DynamicMenu}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicMenu} (`dynamic_menus`)
 * [주요 조회 패턴] `@EntityGraph` 기반 상위 메뉴·연결 화면 로딩, 루트/하위 활성 메뉴 순서 오름차순 조회
 */
@Repository
public interface DynamicMenuRepository extends JpaRepository<DynamicMenu, Long> {
    Optional<DynamicMenu> findByMenuCode(String menuCode);

    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByParentIsNullAndIsActiveTrueOrderByMenuOrderAsc();

    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByParentIdAndIsActiveTrueOrderByMenuOrderAsc(Long parentId);

    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByIsActiveTrueOrderByMenuOrderAsc();

    @EntityGraph(attributePaths = {"parent", "screen"})
    Optional<DynamicMenu> findFirstByScreenId(Long screenId);

    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByScreenId(Long screenId);
}
