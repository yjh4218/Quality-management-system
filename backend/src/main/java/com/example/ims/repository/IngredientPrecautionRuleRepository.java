package com.example.ims.repository;

import com.example.ims.entity.IngredientPrecautionRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * [기능 정의] 화장품 전성분 주의사항 자동 매칭 규칙({@link IngredientPrecautionRule}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link IngredientPrecautionRule} (`ingredient_precaution_rules`)
 * [주요 조회 패턴] 활성 규칙 조회 및 국문/영문 성분명 소문자 IN 조건 일괄 매칭
 */
public interface IngredientPrecautionRuleRepository extends JpaRepository<IngredientPrecautionRule, Long> {

    List<IngredientPrecautionRule> findByIsActiveTrue();

    @Query("SELECT r FROM IngredientPrecautionRule r WHERE r.isActive = true AND (LOWER(r.ingredientNameKr) IN :names OR (r.ingredientNameEn IS NOT NULL AND LOWER(r.ingredientNameEn) IN :names))")
    List<IngredientPrecautionRule> findMatchingRules(@Param("names") List<String> names);
}
