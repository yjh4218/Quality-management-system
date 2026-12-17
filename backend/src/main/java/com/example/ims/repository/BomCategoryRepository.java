package com.example.ims.repository;

import com.example.ims.entity.BomCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 포장재/부자재 BOM 분류 카테고리({@link BomCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link BomCategory} (`bom_categories`)
 * [주요 조회 정책] 활성 상태(`active = true`) 카테고리 목록 조회
 */
public interface BomCategoryRepository extends JpaRepository<BomCategory, Long> {
    /**
     * 활성 상태(`active = true`)인 BOM 카테고리 목록을 조회합니다.
     *
     * @return 활성 {@link BomCategory} 목록
     */
    List<BomCategory> findByActiveTrue();
}
