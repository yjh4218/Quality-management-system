package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * [기능 정의] 품목별 포장사양서 마스터({@link PackagingSpecification}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpecification} (`packaging_specifications`)
 * [주요 조회 패턴] `@EntityGraph` 기반 품목 조회 및 다건 품목 ID별 BOM 일괄 `LEFT JOIN FETCH`
 */
public interface PackagingSpecificationRepository extends JpaRepository<PackagingSpecification, Long> {
    @EntityGraph(attributePaths = {"product"})
    List<PackagingSpecification> findByProductId(Long productId);
    boolean existsByProductId(Long productId);

    @Query("SELECT DISTINCT ps FROM PackagingSpecification ps " +
           "LEFT JOIN FETCH ps.product p " +
           "LEFT JOIN FETCH ps.bomItems b " +
           "LEFT JOIN FETCH b.masterMaterial m " +
           "WHERE p.id IN :productIds")
    List<PackagingSpecification> findByProductIdsWithBom(@Param("productIds") Collection<Long> productIds);
}
