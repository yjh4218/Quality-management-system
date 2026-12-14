package com.example.ims.repository;

import com.example.ims.entity.PackagingComponent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 품목별 포장공간비율 계산용 포장 구성품({@link PackagingComponent}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingComponent} (`packaging_components`)
 * [주요 조회 패턴] 품목 ID 기준 포장 구성품 목록 조회
 */
public interface PackagingComponentRepository extends JpaRepository<PackagingComponent, Long> {
    List<PackagingComponent> findByProductId(Long productId);
}
