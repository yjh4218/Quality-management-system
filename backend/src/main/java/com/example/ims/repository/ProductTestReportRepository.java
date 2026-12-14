package com.example.ims.repository;

import com.example.ims.entity.ProductTestReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 제품별 시험성적서 첨부({@link ProductTestReport}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ProductTestReport} (`product_test_reports`)
 * [주요 조회 패턴] 논리 삭제(`isDeleted = false`) 제외 제품 ID별 성적서 목록 조회
 */
public interface ProductTestReportRepository extends JpaRepository<ProductTestReport, Long> {
    List<ProductTestReport> findByProductIdAndIsDeletedFalse(Long productId);
}
