package com.example.ims.repository;

import com.example.ims.entity.ClaimHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Pageable;
import java.util.List;

/**
 * [기능 정의] 고객 클레임 변경 이력({@link ClaimHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ClaimHistory} (`claim_histories`)
 * [주요 조회 패턴] 클레임 ID 기준 수정일시 역순(최신순) 페이징 이력 조회
 */
public interface ClaimHistoryRepository extends JpaRepository<ClaimHistory, Long> {
    List<ClaimHistory> findByClaimIdOrderByModifiedAtDesc(Long claimId, Pageable pageable);
}
