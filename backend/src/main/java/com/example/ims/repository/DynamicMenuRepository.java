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
 * [주요 조회 정책] `@EntityGraph` 기반 상위 메뉴·연결 화면 로딩, 루트/하위 활성 메뉴 순서 오름차순 조회
 */
@Repository
public interface DynamicMenuRepository extends JpaRepository<DynamicMenu, Long> {
    /**
     * 메뉴 코드로 동적 메뉴를 단건 조회합니다.
     *
     * @param menuCode 메뉴 코드
     * @return 동적 메뉴 (Optional)
     */
    Optional<DynamicMenu> findByMenuCode(String menuCode);

    /**
     * 최상위(루트) 활성 동적 메뉴 목록을 정렬 순서 오름차순으로 조회합니다.
     *
     * @return 루트 활성 메뉴 목록
     */
    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByParentIsNullAndIsActiveTrueOrderByMenuOrderAsc();

    /**
     * 특정 상위 메뉴 ID에 속한 활성 하위 메뉴 목록을 정렬 순서 오름차순으로 조회합니다.
     *
     * @param parentId 상위 메뉴 ID
     * @return 하위 활성 메뉴 목록
     */
    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByParentIdAndIsActiveTrueOrderByMenuOrderAsc(Long parentId);

    /**
     * 전체 활성 동적 메뉴 목록을 정렬 순서 오름차순으로 조회합니다.
     *
     * @return 전체 활성 메뉴 목록
     */
    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByIsActiveTrueOrderByMenuOrderAsc();

    /**
     * 특정 동적 화면 ID에 연결된 첫 번째 동적 메뉴를 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @return 연결된 동적 메뉴 (Optional)
     */
    @EntityGraph(attributePaths = {"parent", "screen"})
    Optional<DynamicMenu> findFirstByScreenId(Long screenId);

    /**
     * 특정 동적 화면 ID에 연결된 모든 동적 메뉴 목록을 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @return 연결된 동적 메뉴 목록
     */
    @EntityGraph(attributePaths = {"parent", "screen"})
    List<DynamicMenu> findByScreenId(Long screenId);
}
