package com.example.ims.repository;

import com.example.ims.entity.ComplaintSafetyEvaluation;
import com.example.ims.entity.ComplaintEvaluationStatus;
import com.example.ims.entity.ReportabilityStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 고객 불만 안전성 평가({@link ComplaintSafetyEvaluation}) 데이터 접근 및 KPI 통계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ComplaintSafetyEvaluation} (`complaint_safety_evaluations`)
 * [주요 조회 정책] 평가번호·클레임·품목코드·로트번호 조회, Specification 동적 검색, 단일 쿼리 6종 KPI 요약 집계
 */
@Repository
public interface ComplaintSafetyEvaluationRepository extends JpaRepository<ComplaintSafetyEvaluation, Long>, JpaSpecificationExecutor<ComplaintSafetyEvaluation> {

    /**
     * 평가번호로 고객 불만 안전성 평가를 단건 조회합니다.
     *
     * @param evaluationNumber 안전성 평가 번호
     * @return 조회된 안전성 평가(없으면 빈 Optional)
     */
    Optional<ComplaintSafetyEvaluation> findByEvaluationNumber(String evaluationNumber);

    /**
     * 연결된 클레임 ID로 안전성 평가 목록을 조회합니다.
     *
     * @param claimId 클레임 식별자
     * @return 해당 클레임의 안전성 평가 목록
     */
    List<ComplaintSafetyEvaluation> findByClaimId(Long claimId);

    /**
     * 품목코드 기준으로 안전성 평가 목록을 조회합니다.
     *
     * @param itemCode 품목코드
     * @return 해당 품목코드의 안전성 평가 목록
     */
    List<ComplaintSafetyEvaluation> findByItemCode(String itemCode);

    /**
     * 로트번호 기준으로 안전성 평가 목록을 조회합니다.
     *
     * @param lotNumber 로트번호
     * @return 해당 로트번호의 안전성 평가 목록
     */
    List<ComplaintSafetyEvaluation> findByLotNumber(String lotNumber);

    /**
     * 동일 평가번호의 존재 여부를 확인합니다.
     *
     * @param evaluationNumber 안전성 평가 번호
     * @return 존재 여부
     */
    boolean existsByEvaluationNumber(String evaluationNumber);

    /**
     * 단일 JPQL 집계 쿼리로 불만 안전성 평가 6종 KPI(전체, 중대 사례, 보고 대상, 검토중, 로트 미상, CAPA 필요)를 요약 조회합니다.
     *
     * @return 6종 KPI 집계 프로젝션 {@link ComplaintSafetyKpiProjection}
     */
    // 단일 쿼리 6개 KPI 집계 인터페이스
    @Query("SELECT " +
           "COUNT(e) AS totalEvaluations, " +
           "SUM(CASE WHEN e.isSerious = true THEN 1 ELSE 0 END) AS seriousCases, " +
           "SUM(CASE WHEN e.reportabilityStatus = 'REPORTABLE' OR e.reportabilityStatus = 'REPORTED' THEN 1 ELSE 0 END) AS reportableCases, " +
           "SUM(CASE WHEN e.evaluationStatus = 'UNDER_REVIEW' OR e.causalityGrade = 'EVALUATING' OR e.causalityGrade = 'CONDITIONAL' THEN 1 ELSE 0 END) AS underReviewCases, " +
           "SUM(CASE WHEN e.isLotUnknown = true OR e.lotNumber IS NULL OR TRIM(e.lotNumber) = '' THEN 1 ELSE 0 END) AS unknownLotCases, " +
           "SUM(CASE WHEN e.capaRequired = true THEN 1 ELSE 0 END) AS capaRequiredCases " +
           "FROM ComplaintSafetyEvaluation e")
    ComplaintSafetyKpiProjection getKpiSummary();

    /**
     * 불만 안전성 평가 KPI 6종 집계 결과를 매핑하는 프로젝션 인터페이스입니다.
     */
    interface ComplaintSafetyKpiProjection {
        Long getTotalEvaluations();
        Long getSeriousCases();
        Long getReportableCases();
        Long getUnderReviewCases();
        Long getUnknownLotCases();
        Long getCapaRequiredCases();
    }

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT evaluation_number FROM complaint_safety_evaluations WHERE evaluation_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedEvaluationNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
