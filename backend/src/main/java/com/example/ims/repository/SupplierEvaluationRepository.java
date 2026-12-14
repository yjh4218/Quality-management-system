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
 * [주요 조회 패턴] `JOIN FETCH` 기반 연도·평가주기·등급·키워드(`CAST(:keyword AS string)` 적용) 페이징 검색, 평균 점수 및 등급 분포 집계
 */
@Repository
public interface SupplierEvaluationRepository extends JpaRepository<SupplierEvaluation, Long> {

    List<SupplierEvaluation> findByQualificationIdOrderByEvaluationDateDesc(Long qualificationId);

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

    @Query("SELECT AVG(se.totalScore) FROM SupplierEvaluation se")
    Double calculateAverageTotalScore();

    @Query("SELECT se.evaluationGrade, COUNT(se) FROM SupplierEvaluation se GROUP BY se.evaluationGrade")
    List<Object[]> countByEvaluationGrade();
}
