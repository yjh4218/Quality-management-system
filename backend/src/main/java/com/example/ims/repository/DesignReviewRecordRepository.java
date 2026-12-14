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
 * [주요 조회 패턴] 프로젝트별 리뷰일 역순 조회, 리뷰 번호 중복 확인, 게이트 승인 판정별 건수 집계
 */
@Repository
public interface DesignReviewRecordRepository extends JpaRepository<DesignReviewRecord, Long> {

    List<DesignReviewRecord> findByProjectIdOrderByReviewDateDesc(Long projectId);

    Optional<DesignReviewRecord> findByProjectIdAndReviewNumber(Long projectId, String reviewNumber);

    boolean existsByProjectIdAndReviewNumber(Long projectId, String reviewNumber);

    long countByProjectId(Long projectId);

    long countByProjectIdAndGateDecision(Long projectId, GateDecision decision);

    long countByGateDecision(GateDecision decision);
}
