package com.example.ims.repository;

import com.example.ims.entity.IngredientPrecautionRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * [기능 정의] 화장품 전성분 주의사항 자동 매칭 규칙({@link IngredientPrecautionRule}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link IngredientPrecautionRule} (`ingredient_precaution_rules`)
 * [주요 조회 정책] 활성 규칙 조회 및 국문/영문 성분명 소문자 IN 조건 일괄 매칭
 */
public interface IngredientPrecautionRuleRepository extends JpaRepository<IngredientPrecautionRule, Long> {

    /**
     * 현재 활성화된 모든 전성분 주의사항 자동 매칭 규칙을 조회합니다.
     *
     * @return 활성 주의사항 규칙 목록
     */
    List<IngredientPrecautionRule> findByIsActiveTrue();

    /**
     * 소문자 변환된 성분명 목록(국문 또는 영문)과 일치하는 활성 주의사항 규칙을 일괄 조회합니다.
     *
     * @param names 소문자 변환된 성분명 목록
     * @return 매칭된 주의사항 규칙 목록
     */
    @Query("SELECT r FROM IngredientPrecautionRule r WHERE r.isActive = true AND (LOWER(r.ingredientNameKr) IN :names OR (r.ingredientNameEn IS NOT NULL AND LOWER(r.ingredientNameEn) IN :names))")
    List<IngredientPrecautionRule> findMatchingRules(@Param("names") List<String> names);
}
