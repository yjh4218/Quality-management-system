package com.example.ims.repository;

import com.example.ims.entity.RegulatoryIngredient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * [기능 정의] 화장품 규제 원료 마스터({@link RegulatoryIngredient}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link RegulatoryIngredient} (`regulatory_ingredients`)
 * [주요 조회 패턴] `@EntityGraph(attributePaths = "limitDetails")` 기반 INCI/국문명 조회, 대소문자 무시 페이징 검색 및 출처 API별 일괄 삭제
 */
public interface RegulatoryIngredientRepository extends JpaRepository<RegulatoryIngredient, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "limitDetails")
    List<RegulatoryIngredient> findByInciName(String inciName);
    List<RegulatoryIngredient> findByKoreanName(String koreanName);
    List<RegulatoryIngredient> findByKoreanNameContaining(String koreanName);
    org.springframework.data.domain.Page<RegulatoryIngredient> findByKoreanNameContainingOrInciNameContainingIgnoreCase(String koreanName, String inciName, org.springframework.data.domain.Pageable pageable);
    org.springframework.data.domain.Page<RegulatoryIngredient> findByKoreanNameContainingIgnoreCase(String koreanName, org.springframework.data.domain.Pageable pageable);
    org.springframework.data.domain.Page<RegulatoryIngredient> findByInciNameContainingIgnoreCase(String inciName, org.springframework.data.domain.Pageable pageable);
    
    @Transactional
    void deleteBySourceApi(String sourceApi);
    
    long countBySourceApi(String sourceApi);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "limitDetails")
    @org.springframework.data.jpa.repository.Query("SELECT r FROM RegulatoryIngredient r WHERE LOWER(r.koreanName) IN :names OR LOWER(r.inciName) IN :names")
    List<RegulatoryIngredient> findByNames(@org.springframework.data.repository.query.Param("names") List<String> names);
}

