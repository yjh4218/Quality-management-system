package com.example.ims.repository;

import com.example.ims.entity.ProductTestReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 제품별 시험성적서 첨부({@link ProductTestReport}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ProductTestReport} (`product_test_reports`)
 * [주요 조회 정책] 논리 삭제(`isDeleted = false`) 제외 제품 ID별 성적서 목록 조회
 */
public interface ProductTestReportRepository extends JpaRepository<ProductTestReport, Long> {
    /**
     * 특정 제품 ID에 등록된 성적서 중 소프트 삭제(`isDeleted = false`)되지 않은 시험성적서 목록을 조회합니다.
     *
     * @param productId 대상 제품 ID
     * @return 활성 상태의 제품 시험성적서 목록
     */
    List<ProductTestReport> findByProductIdAndIsDeletedFalse(Long productId);
}
