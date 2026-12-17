package com.example.ims.repository;

import com.example.ims.entity.EvaluationPeriod;
import com.example.ims.entity.SupplierEvaluation;
import com.example.ims.entity.SupplierGrade;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 협력사 정기/수시 품질 평가({@link SupplierEvaluation}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SupplierEvaluation} (`supplier_evaluations`)
 * [주요 조회 정책] `JOIN FETCH`(`qualification`, `manufacturer`) 기반 연도·평가주기·등급·키워드(`CAST(:keyword AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피) 페이징 검색, 평가일 내림차순 정렬, 평균 점수 및 등급 분포 집계
 */
@Repository
public interface SupplierEvaluationRepository extends JpaRepository<SupplierEvaluation, Long> {

    /**
     * 특정 협력사 적격성 평가(`qualificationId`)에 연결된 품질 평가 이력을 평가일 내림차순으로 조회합니다.
     *
     * @param qualificationId 협력사 적격성 평가 ID
     * @return 평가일(`evaluationDate`) 내림차순으로 정렬된 품질 평가 목록
     */
    List<SupplierEvaluation> findByQualificationIdOrderByEvaluationDateDesc(Long qualificationId);

    /**
     * 적격성 평가 ID, 연도, 평가주기, 등급, 키워드 조건으로 품질 평가 목록을 페이징 검색합니다.
     * `qualification` 및 `manufacturer`를 `JOIN FETCH`로 함께 로딩하며, PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:keyword AS string)`을 적용합니다.
     *
     * @param qualificationId 협력사 적격성 평가 ID (선택)
     * @param year            평가 연도 (선택)
     * @param period          평가 주기 (선택)
     * @param grade           평가 등급 (선택)
     * @param keyword         협력사 코드/제조사명/평가자명 검색 키워드 (선택)
     * @param pageable        페이징 정보
     * @return 평가일 및 ID 내림차순으로 정렬된 품질 평가 페이지
     */
    @Query("SELECT se FROM SupplierEvaluation se " +
           "JOIN FETCH se.qualification sq " +
           "JOIN FETCH sq.manufacturer m " +
           "WHERE (:qualificationId IS NULL OR sq.id = :qualificationId) " +
           "  AND (:year IS NULL OR se.evaluationYear = :year) " +
           "  AND (:period IS NULL OR se.evaluationPeriod = :period) " +
           "  AND (:grade IS NULL OR se.evaluationGrade = :grade) " +
           "  AND (CAST(:keyword AS string) IS NULL OR LOWER(sq.supplierCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "       OR LOWER(m.name) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "       OR LOWER(se.evaluatorName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "ORDER BY se.evaluationDate DESC, se.id DESC")
    Page<SupplierEvaluation> searchEvaluations(
            @Param("qualificationId") Long qualificationId,
            @Param("year") Integer year,
            @Param("period") EvaluationPeriod period,
            @Param("grade") SupplierGrade grade,
            @Param("keyword") String keyword,
            Pageable pageable);

    /**
     * 전체 협력사 품질 평가의 총점 평균을 계산합니다.
     *
     * @return 전체 평가 총점 평균(데이터가 없으면 null)
     */
    @Query("SELECT AVG(se.totalScore) FROM SupplierEvaluation se")
    Double calculateAverageTotalScore();

    /**
     * 평가 등급(`evaluationGrade`)별 평가 건수를 그룹 집계합니다.
     *
     * @return `[평가등급, 건수]` 배열 목록
     */
    @Query("SELECT se.evaluationGrade, COUNT(se) FROM SupplierEvaluation se GROUP BY se.evaluationGrade")
    List<Object[]> countByEvaluationGrade();
}
