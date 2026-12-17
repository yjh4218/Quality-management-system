package com.example.ims.repository;

import com.example.ims.entity.ManagementReview;
import com.example.ims.entity.ManagementReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 경영검토(Management Review, {@link ManagementReview}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ManagementReview} (`management_reviews`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 검토일 역순/상태별 조회, 기간별 승인 건수 및 차기 예정 검토 조회
 */
@Repository
public interface ManagementReviewRepository extends JpaRepository<ManagementReview, Long> {

    /**
     * 경영검토 번호로 소프트 삭제되지 않은(`isDeleted = false`) 경영검토를 단건 조회합니다.
     *
     * @param reviewNumber 경영검토 관리번호
     * @return 경영검토 Optional
     */
    Optional<ManagementReview> findByReviewNumberAndIsDeletedFalse(String reviewNumber);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 경영검토 목록을 검토일 역순(최신순)으로 조회합니다.
     *
     * @return 검토일 내림차순 정렬된 경영검토 목록
     */
    List<ManagementReview> findByIsDeletedFalseOrderByReviewDateDesc();

    /**
     * 특정 상태이며 소프트 삭제되지 않은(`isDeleted = false`) 경영검토 목록을 조회합니다.
     *
     * @param status 경영검토 진행 상태
     * @return 해당 상태의 경영검토 목록
     */
    List<ManagementReview> findByStatusAndIsDeletedFalse(ManagementReviewStatus status);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 경영검토 건수를 집계합니다.
     *
     * @return 유효 경영검토 총 건수
     */
    @Query("SELECT COUNT(m) FROM ManagementReview m WHERE m.isDeleted = false")
    long countTotalReviews();

    /**
     * 지정된 기간 내에 승인(`APPROVED`) 완료된 미삭제(`isDeleted = false`) 경영검토 건수를 집계합니다.
     *
     * @param start 조회 시작일
     * @param end 조회 종료일
     * @return 기간 내 승인된 경영검토 건수
     */
    @Query("SELECT COUNT(m) FROM ManagementReview m WHERE m.isDeleted = false AND m.status = 'APPROVED' AND m.reviewDate BETWEEN :start AND :end")
    long countApprovedReviewsBetween(LocalDate start, LocalDate end);

    /**
     * 소프트 삭제되지 않았으며 차기 검토 예정일(`nextReviewDueDate`)이 지정된 경영검토를 예정일 오름차순으로 조회합니다.
     *
     * @return 차기 검토 예정일 오름차순 정렬된 경영검토 목록
     */
    @Query("SELECT m FROM ManagementReview m WHERE m.isDeleted = false AND m.nextReviewDueDate IS NOT NULL ORDER BY m.nextReviewDueDate ASC")
    List<ManagementReview> findUpcomingReviews();
}
