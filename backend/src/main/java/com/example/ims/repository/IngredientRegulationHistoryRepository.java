package com.example.ims.repository;

import com.example.ims.entity.IngredientRegulationHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * [기능 정의] 전성분 규제 기준 변경 이력({@link IngredientRegulationHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link IngredientRegulationHistory} (`ingredient_regulation_histories`)
 * [주요 조회 패턴] 국문명/INCI명 대소문자 무시 부분일치 페이징 검색 및 최근 수정자 이력 조회
 */
public interface IngredientRegulationHistoryRepository extends JpaRepository<IngredientRegulationHistory, Long> {
    
    Page<IngredientRegulationHistory> findByKoreanNameContainingOrInciNameContainingIgnoreCase(
            String koreanName, String inciName, Pageable pageable);

    java.util.Optional<IngredientRegulationHistory> findFirstByUpdatedByOrderByUpdatedAtDesc(String updatedBy);
}
