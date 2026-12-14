package com.example.ims.repository;

import com.example.ims.entity.CsvGoLiveApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] CSV 시스템 가동 승인(Go-Live Approval, {@link CsvGoLiveApproval}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CsvGoLiveApproval} (`csv_go_live_approvals`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외 프로젝트별 승인 내역 및 최신순 전체 조회
 */
@Repository
public interface CsvGoLiveApprovalRepository extends JpaRepository<CsvGoLiveApproval, Long> {
    Optional<CsvGoLiveApproval> findByProjectIdAndIsDeletedFalse(Long projectId);
    List<CsvGoLiveApproval> findByIsDeletedFalseOrderByCreatedAtDesc();
    long countByIsDeletedFalse();
}
