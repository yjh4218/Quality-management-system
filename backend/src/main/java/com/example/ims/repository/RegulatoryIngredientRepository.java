package com.example.ims.repository;

import com.example.ims.entity.RegulatoryIngredient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * [기능 정의] 화장품 규제 원료 마스터({@link RegulatoryIngredient}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link RegulatoryIngredient} (`regulatory_ingredients`)
 * [주요 조회 정책] `@EntityGraph(attributePaths = "limitDetails")` 기반 INCI/국문명 조회, 대소문자 무시 페이징 검색 및 출처 API별 일괄 삭제
 */
public interface RegulatoryIngredientRepository extends JpaRepository<RegulatoryIngredient, Long> {
    /**
     * INCI 영문 원료명으로 규제 원료 목록을 `@EntityGraph`로 `limitDetails`와 함께 조회합니다.
     *
     * @param inciName INCI 영문명
     * @return 규제 한도 상세가 즉시 로딩된 규제 원료 목록
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "limitDetails")
    List<RegulatoryIngredient> findByInciName(String inciName);

    /**
     * 국문 원료명과 정확히 일치하는 규제 원료 목록을 조회합니다.
     *
     * @param koreanName 국문 원료명
     * @return 일치하는 규제 원료 목록
     */
    List<RegulatoryIngredient> findByKoreanName(String koreanName);

    /**
     * 국문 원료명에 특정 키워드가 포함된 규제 원료 목록을 조회합니다.
     *
     * @param koreanName 국문 원료명 검색 키워드
     * @return 부분 일치 규제 원료 목록
     */
    List<RegulatoryIngredient> findByKoreanNameContaining(String koreanName);

    /**
     * 국문 원료명 또는 INCI 영문명(대소문자 무시)으로 규제 원료를 페이징 검색합니다.
     *
     * @param koreanName 국문 원료명 검색 키워드
     * @param inciName INCI 영문명 검색 키워드
     * @param pageable 페이징 정보
     * @return 검색된 규제 원료 페이지
     */
    org.springframework.data.domain.Page<RegulatoryIngredient> findByKoreanNameContainingOrInciNameContainingIgnoreCase(String koreanName, String inciName, org.springframework.data.domain.Pageable pageable);

    /**
     * 국문 원료명(대소문자 무시)으로 규제 원료를 페이징 검색합니다.
     *
     * @param koreanName 국문 원료명 검색 키워드
     * @param pageable 페이징 정보
     * @return 검색된 규제 원료 페이지
     */
    org.springframework.data.domain.Page<RegulatoryIngredient> findByKoreanNameContainingIgnoreCase(String koreanName, org.springframework.data.domain.Pageable pageable);

    /**
     * INCI 영문명(대소문자 무시)으로 규제 원료를 페이징 검색합니다.
     *
     * @param inciName INCI 영문명 검색 키워드
     * @param pageable 페이징 정보
     * @return 검색된 규제 원료 페이지
     */
    org.springframework.data.domain.Page<RegulatoryIngredient> findByInciNameContainingIgnoreCase(String inciName, org.springframework.data.domain.Pageable pageable);
    
    /**
     * 특정 출처 API(`sourceApi`)에서 동기화된 규제 원료 데이터를 트랜잭션 내에서 일괄 삭제합니다.
     *
     * @param sourceApi 데이터 출처 API 식별자
     */
    @Transactional
    void deleteBySourceApi(String sourceApi);
    
    /**
     * 특정 출처 API(`sourceApi`)에 해당하는 규제 원료 건수를 집계합니다.
     *
     * @param sourceApi 데이터 출처 API 식별자
     * @return 해당 출처의 규제 원료 건수
     */
    long countBySourceApi(String sourceApi);

    /**
     * 소문자로 변환된 국문명 또는 INCI명 목록에 포함되는 규제 원료를 `@EntityGraph`로 `limitDetails`와 함께 일괄 조회합니다.
     *
     * @param names 소문자 변환된 원료명 목록
     * @return 규제 한도 상세가 즉시 로딩된 규제 원료 목록
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "limitDetails")
    @org.springframework.data.jpa.repository.Query("SELECT r FROM RegulatoryIngredient r WHERE LOWER(r.koreanName) IN :names OR LOWER(r.inciName) IN :names")
    List<RegulatoryIngredient> findByNames(@org.springframework.data.repository.query.Param("names") List<String> names);
}

