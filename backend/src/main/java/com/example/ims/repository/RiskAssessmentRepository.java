package com.example.ims.repository;

import com.example.ims.entity.RiskAssessment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] ISO 14971 위험관리 평가서({@link RiskAssessment}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link RiskAssessment} (`risk_assessments`)
 * [주요 조회 패턴] 평가번호 조회, 다중 조건 페이징 검색(`CAST(:keyword AS string)` 적용), 상태/단계별 통계 집계
 */
@Repository
public interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, Long> {

    Optional<RiskAssessment> findByAssessmentNo(String assessmentNo);

    boolean existsByAssessmentNo(String assessmentNo);

    @Query("SELECT r FROM RiskAssessment r WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           "LOWER(r.assessmentNo) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(r.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(r.productName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(r.author) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:targetFamily IS NULL OR :targetFamily = '' OR r.targetFamily = :targetFamily) AND " +
           "(:riskPhase IS NULL OR :riskPhase = '' OR r.riskPhase = :riskPhase) AND " +
           "(:status IS NULL OR :status = '' OR r.status = :status) " +
           "ORDER BY r.assessmentDate DESC, r.id DESC")
    Page<RiskAssessment> searchAssessments(@Param("keyword") String keyword,
                                          @Param("targetFamily") String targetFamily,
                                          @Param("riskPhase") String riskPhase,
                                          @Param("status") String status,
                                          Pageable pageable);

    long countByStatus(String status);

    @Query("SELECT r.status, COUNT(r) FROM RiskAssessment r GROUP BY r.status")
    List<Object[]> countByStatusGroup();

    @Query("SELECT r.riskPhase, COUNT(r) FROM RiskAssessment r GROUP BY r.riskPhase")
    List<Object[]> countByRiskPhaseGroup();
}
