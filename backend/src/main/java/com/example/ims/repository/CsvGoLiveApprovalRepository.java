package com.example.ims.repository;

import com.example.ims.entity.CsvGoLiveApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] CSV 시스템 가동 승인(Go-Live Approval, {@link CsvGoLiveApproval}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CsvGoLiveApproval} (`csv_go_live_approvals`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외 프로젝트별 승인 내역 및 최신순 전체 조회
 */
@Repository
public interface CsvGoLiveApprovalRepository extends JpaRepository<CsvGoLiveApproval, Long> {
    /**
     * 특정 CSV 프로젝트의 활성(`isDeleted = false`) 가동 승인(Go-Live) 내역을 단건 조회합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @return 활성 가동 승인 내역(없으면 빈 Optional)
     */
    Optional<CsvGoLiveApproval> findByProjectIdAndIsDeletedFalse(Long projectId);

    /**
     * 전체 활성(`isDeleted = false`) 가동 승인 내역을 생성일시(`createdAt`) 역순(최신순)으로 조회합니다.
     *
     * @return 생성일시 역순으로 정렬된 가동 승인 목록
     */
    List<CsvGoLiveApproval> findByIsDeletedFalseOrderByCreatedAtDesc();

    /**
     * 활성(`isDeleted = false`) 가동 승인 내역 전체 건수를 집계합니다.
     *
     * @return 활성 가동 승인 건수
     */
    long countByIsDeletedFalse();
}
