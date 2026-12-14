package com.example.ims.repository;

import com.example.ims.entity.ProductRecall;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 제품 회수(Product Recall, {@link ProductRecall}) 데이터 접근 및 KPI 통계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ProductRecall} (`product_recalls`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외 최신순 조회, Specification 동적 검색, 단일 쿼리 회수율/등급 KPI 프로젝션
 */
@Repository
public interface ProductRecallRepository extends JpaRepository<ProductRecall, Long>, JpaSpecificationExecutor<ProductRecall> {

    Optional<ProductRecall> findByRecallNumber(String recallNumber);

    Optional<ProductRecall> findTopByRecallNumberStartingWithOrderByRecallNumberDesc(String prefix);

    List<ProductRecall> findAllByIsDeletedFalseOrderByCreatedAtDesc();

    @Query("""
        SELECT
            COUNT(r) AS totalRecalls,
            SUM(CASE WHEN r.status IN (
                com.example.ims.entity.RecallStatus.INITIATED,
                com.example.ims.entity.RecallStatus.AUTHORITY_NOTIFIED,
                com.example.ims.entity.RecallStatus.CUSTOMER_NOTIFIED,
                com.example.ims.entity.RecallStatus.IN_RECALL,
                com.example.ims.entity.RecallStatus.RECONCILIATION
            ) THEN 1L ELSE 0L END) AS activeRecalls,
            SUM(CASE WHEN r.status = com.example.ims.entity.RecallStatus.COMPLETED THEN 1L ELSE 0L END) AS completedRecalls,
            SUM(CASE WHEN r.recallClass = com.example.ims.entity.RecallClass.CLASS_1 THEN 1L ELSE 0L END) AS class1Recalls,
            AVG(CASE WHEN r.shippedQuantity > 0 THEN r.recoveryRate ELSE 0.0 END) AS avgRecoveryRate
        FROM ProductRecall r
        WHERE r.isDeleted = false
    """)
    RecallKpiProjection getRecallKpiSummary();

    interface RecallKpiProjection {
        Long getTotalRecalls();
        Long getActiveRecalls();
        Long getCompletedRecalls();
        Long getClass1Recalls();
        Double getAvgRecoveryRate();
    }
}
