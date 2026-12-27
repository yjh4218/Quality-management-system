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
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외 최신순 조회, Specification 동적 검색, 단일 쿼리 회수율/등급 KPI 프로젝션
 */
@Repository
public interface ProductRecallRepository extends JpaRepository<ProductRecall, Long>, JpaSpecificationExecutor<ProductRecall> {

    /**
     * 회수 관리번호로 제품 회수 건을 단건 조회합니다.
     *
     * @param recallNumber 회수 관리번호
     * @return 일치하는 제품 회수 건 Optional
     */
    Optional<ProductRecall> findByRecallNumber(String recallNumber);

    /**
     * 특정 접두어로 시작하는 회수 관리번호 중 가장 큰 번호 1건을 조회하여 채번 시퀀스 계산에 사용합니다.
     *
     * @param prefix 회수 관리번호 접두어
     * @return 회수 관리번호 내림차순 최상위 1건 Optional
     */
    Optional<ProductRecall> findTopByRecallNumberStartingWithOrderByRecallNumberDesc(String prefix);

    /**
     * 소프트 삭제(`isDeleted = false`)되지 않은 모든 제품 회수 목록을 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 최신순 정렬된 활성 제품 회수 목록
     */
    List<ProductRecall> findAllByIsDeletedFalseOrderByCreatedAtDesc();

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 회수 건을 대상으로 전체/진행중/완료/1등급 건수 및 평균 회수율을 단일 쿼리로 집계합니다.
     *
     * @return 제품 회수 KPI 요약 프로젝션
     */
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

    /**
     * 제품 회수 대시보드 KPI 집계 결과를 매핑하는 인터페이스 기반 프로젝션입니다.
     */
    interface RecallKpiProjection {
        /** @return 전체 활성 회수 건수 */
        Long getTotalRecalls();
        /** @return 진행 중인 회수 건수 */
        Long getActiveRecalls();
        /** @return 완료된 회수 건수 */
        Long getCompletedRecalls();
        /** @return 1등급(Class I) 위해성 회수 건수 */
        Long getClass1Recalls();
        /** @return 출고 수량 대비 평균 회수율(%) */
        Double getAvgRecoveryRate();
    }

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT recall_number FROM product_recalls WHERE recall_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedRecallNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
