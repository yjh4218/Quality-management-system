package com.example.ims.repository;

import com.example.ims.entity.IngredientRegulationHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * [기능 정의] 전성분 규제 기준 변경 이력({@link IngredientRegulationHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link IngredientRegulationHistory} (`ingredient_regulation_histories`)
 * [주요 조회 정책] 국문명/INCI명 대소문자 무시 부분일치 페이징 검색 및 최근 수정자 이력 조회
 */
public interface IngredientRegulationHistoryRepository extends JpaRepository<IngredientRegulationHistory, Long> {
    
    /**
     * 국문 성분명 또는 INCI명(대소문자 무시)을 기준으로 규제 변경 이력을 부분 일치 페이징 검색합니다.
     *
     * @param koreanName 국문 성분명 검색어
     * @param inciName INCI명 검색어
     * @param pageable 페이징 정보
     * @return 검색 조건에 일치하는 규제 변경 이력 페이지
     */
    Page<IngredientRegulationHistory> findByKoreanNameContainingOrInciNameContainingIgnoreCase(
            String koreanName, String inciName, Pageable pageable);

    /**
     * 특정 수정자가 가장 최근에 기록한 규제 변경 이력을 단건 조회합니다.
     *
     * @param updatedBy 수정자 식별자
     * @return 가장 최근의 규제 변경 이력 (Optional)
     */
    java.util.Optional<IngredientRegulationHistory> findFirstByUpdatedByOrderByUpdatedAtDesc(String updatedBy);
}
