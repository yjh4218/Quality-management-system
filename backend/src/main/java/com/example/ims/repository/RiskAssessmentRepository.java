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
 * [주요 조회 정책] 평가번호 조회, 다중 조건 페이징 검색(PostgreSQL 17 `lower(bytea)` 방지를 위해 `CAST(:keyword AS string)` 적용), 상태/단계별 통계 집계
 */
@Repository
public interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, Long> {

    /**
     * 위험관리 평가번호로 평가서를 단건 조회합니다.
     *
     * @param assessmentNo 평가번호
     * @return 일치하는 위험관리 평가서 Optional
     */
    Optional<RiskAssessment> findByAssessmentNo(String assessmentNo);

    /**
     * 위험관리 평가번호의 중복 여부를 확인합니다.
     *
     * @param assessmentNo 평가번호
     * @return 존재 여부
     */
    boolean existsByAssessmentNo(String assessmentNo);

    /**
     * 키워드, 대상 제품군, 위험관리 단계, 상태로 위험관리 평가서를 페이징 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 타입 추론 오류 방지를 위해 `CAST(:keyword AS string)`을 적용하며 평가일(`assessmentDate`) 내림차순, ID 내림차순으로 정렬합니다.
     *
     * @param keyword 평가번호/제목/제품명/작성자 검색어
     * @param targetFamily 대상 제품군 필터
     * @param riskPhase 위험관리 단계 필터
     * @param status 평가 상태 필터
     * @param pageable 페이징 정보
     * @return 검색된 위험관리 평가서 페이지
     */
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

    /**
     * 특정 평가 상태(`status`)에 해당하는 위험관리 평가서 건수를 집계합니다.
     *
     * @param status 평가 상태
     * @return 해당 상태의 평가서 건수
     */
    long countByStatus(String status);

    /**
     * 평가 상태(`status`)별 위험관리 평가서 건수를 그룹 집계합니다.
     *
     * @return `[status, Long]` 형태의 상태별 건수 목록
     */
    @Query("SELECT r.status, COUNT(r) FROM RiskAssessment r GROUP BY r.status")
    List<Object[]> countByStatusGroup();

    /**
     * 위험관리 단계(`riskPhase`)별 평가서 건수를 그룹 집계합니다.
     *
     * @return `[riskPhase, Long]` 형태의 단계별 건수 목록
     */
    @Query("SELECT r.riskPhase, COUNT(r) FROM RiskAssessment r GROUP BY r.riskPhase")
    List<Object[]> countByRiskPhaseGroup();

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT assessment_no FROM risk_assessments WHERE assessment_no LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedAssessmentNos(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
