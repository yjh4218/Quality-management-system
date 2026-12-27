package com.example.ims.repository;

import com.example.ims.entity.DesignReviewRecord;
import com.example.ims.entity.GateDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 설계개발 게이트 리뷰 기록({@link DesignReviewRecord}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DesignReviewRecord} (`design_review_records`)
 * [주요 조회 정책] 프로젝트별 리뷰일 역순 조회, 리뷰 번호 중복 확인, 게이트 승인 판정별 건수 집계
 */
@Repository
public interface DesignReviewRecordRepository extends JpaRepository<DesignReviewRecord, Long> {

    /**
     * 특정 설계 프로젝트의 게이트 리뷰 기록을 리뷰일 최신순으로 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 리뷰일 내림차순 게이트 리뷰 기록 목록
     */
    List<DesignReviewRecord> findByProjectIdOrderByReviewDateDesc(Long projectId);

    /**
     * 프로젝트 ID와 리뷰 번호로 게이트 리뷰 기록을 단건 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param reviewNumber 리뷰 번호
     * @return 게이트 리뷰 기록 (Optional)
     */
    Optional<DesignReviewRecord> findByProjectIdAndReviewNumber(Long projectId, String reviewNumber);

    /**
     * 특정 프로젝트 내 동일한 리뷰 번호의 존재 여부를 확인합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param reviewNumber 리뷰 번호
     * @return 중복 존재 시 true, 없으면 false
     */
    boolean existsByProjectIdAndReviewNumber(Long projectId, String reviewNumber);

    /**
     * 특정 설계 프로젝트에 등록된 전체 게이트 리뷰 건수를 집계합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 전체 게이트 리뷰 건수
     */
    long countByProjectId(Long projectId);

    /**
     * 특정 프로젝트에서 지정된 게이트 판정 결과에 해당하는 리뷰 건수를 집계합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param decision 게이트 판정 결과
     * @return 해당 판정 결과의 리뷰 건수
     */
    long countByProjectIdAndGateDecision(Long projectId, GateDecision decision);

    /**
     * 전체 프로젝트에서 지정된 게이트 판정 결과에 해당하는 리뷰 건수를 집계합니다.
     *
     * @param decision 게이트 판정 결과
     * @return 해당 판정 결과의 전체 리뷰 건수
     */
    long countByGateDecision(GateDecision decision);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT review_number FROM design_review_records WHERE project_id = :scopeId", nativeQuery = true)
    java.util.List<String> findUsedNumbers(@org.springframework.data.repository.query.Param("scopeId") Long scopeId);
}
