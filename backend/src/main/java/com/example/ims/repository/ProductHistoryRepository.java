package com.example.ims.repository;

import com.example.ims.entity.ProductHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 제품코드 마스터 변경 이력({@link ProductHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ProductHistory} (`product_histories`)
 * [주요 조회 정책] 제품 ID 기준 수정일시 역순(최신순) 이력 조회
 */
public interface ProductHistoryRepository extends JpaRepository<ProductHistory, Long> {
    /**
     * 특정 제품 ID의 변경 이력을 수정일시(`modifiedAt`) 내림차순으로 조회합니다.
     *
     * @param productId 대상 제품 ID
     * @return 최신순 정렬된 제품 변경 이력 목록
     */
    List<ProductHistory> findByProductIdOrderByModifiedAtDesc(Long productId);
}
