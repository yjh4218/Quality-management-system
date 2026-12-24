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
 * [주요 조회 정책] `@EntityGraph` 기반 품목 조회 및 다건 품목 ID별 BOM 일괄 `LEFT JOIN FETCH`
 */
public interface PackagingSpecificationRepository extends JpaRepository<PackagingSpecification, Long> {
    /**
     * 특정 제품 ID에 연결된 포장사양서 목록을 `@EntityGraph`로 `product` 연관 엔티티와 함께 조회합니다.
     *
     * @param productId 대상 제품 ID
     * @return 해당 제품의 포장사양서 목록
     */
    @EntityGraph(attributePaths = {"product"})
    List<PackagingSpecification> findByProductId(Long productId);

    List<PackagingSpecification> findByProductIdIn(java.util.Collection<Long> productIds);

    /**
     * 특정 제품 ID에 등록된 포장사양서가 존재하는지 확인합니다.
     *
     * @param productId 대상 제품 ID
     * @return 포장사양서 존재 여부
     */
    boolean existsByProductId(Long productId);

    /**
     * 다건의 제품 ID 목록에 대해 포장사양서 및 하위 `bomItems`, `masterMaterial`을 `LEFT JOIN FETCH`로 일괄 조회합니다.
     *
     * @param productIds 조회할 제품 ID 컬렉션
     * @return 중복이 제거된(`DISTINCT`) 포장사양서 목록
     */
    @Query("SELECT DISTINCT ps FROM PackagingSpecification ps " +
           "LEFT JOIN FETCH ps.product p " +
           "LEFT JOIN FETCH ps.bomItems b " +
           "LEFT JOIN FETCH b.masterMaterial m " +
           "WHERE p.id IN :productIds")
    List<PackagingSpecification> findByProductIdsWithBom(@Param("productIds") Collection<Long> productIds);
}
