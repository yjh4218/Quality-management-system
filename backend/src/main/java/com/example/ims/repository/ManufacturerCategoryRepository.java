package com.example.ims.repository;

import com.example.ims.entity.ManufacturerCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 제조사 업종 분류 카테고리({@link ManufacturerCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ManufacturerCategory} (`manufacturer_categories`)
 * [주요 조회 정책] 활성 카테고리(`active = true`) 이름 오름차순 조회
 */
public interface ManufacturerCategoryRepository extends JpaRepository<ManufacturerCategory, Long> {
    /**
     * 활성화된(`active = true`) 제조사 업종 카테고리를 이름 오름차순으로 조회합니다.
     *
     * @return 이름 오름차순 정렬된 활성 카테고리 목록
     */
    List<ManufacturerCategory> findByActiveTrueOrderByNameAsc();
}
