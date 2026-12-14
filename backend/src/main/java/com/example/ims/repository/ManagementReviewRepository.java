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
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 검토일 역순/상태별 조회, 기간별 승인 건수 및 차기 예정 검토 조회
 */
@Repository
public interface ManagementReviewRepository extends JpaRepository<ManagementReview, Long> {

    Optional<ManagementReview> findByReviewNumberAndIsDeletedFalse(String reviewNumber);

    List<ManagementReview> findByIsDeletedFalseOrderByReviewDateDesc();

    List<ManagementReview> findByStatusAndIsDeletedFalse(ManagementReviewStatus status);

    @Query("SELECT COUNT(m) FROM ManagementReview m WHERE m.isDeleted = false")
    long countTotalReviews();

    @Query("SELECT COUNT(m) FROM ManagementReview m WHERE m.isDeleted = false AND m.status = 'APPROVED' AND m.reviewDate BETWEEN :start AND :end")
    long countApprovedReviewsBetween(LocalDate start, LocalDate end);

    @Query("SELECT m FROM ManagementReview m WHERE m.isDeleted = false AND m.nextReviewDueDate IS NOT NULL ORDER BY m.nextReviewDueDate ASC")
    List<ManagementReview> findUpcomingReviews();
}
