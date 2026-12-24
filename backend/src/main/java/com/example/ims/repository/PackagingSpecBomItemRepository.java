package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecBomItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

/**
 * [기능 정의] 포장사양서 BOM 구성품목({@link PackagingSpecBomItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpecBomItem} (`packaging_spec_bom_items`)
 * [주요 조회 정책] `JOIN FETCH` 기반 사양서·제품·브랜드·제조사·자재마스터 일괄 로딩 조회 및 품목코드·버전·정렬순서 기준 정렬
 */
public interface PackagingSpecBomItemRepository extends JpaRepository<PackagingSpecBomItem, Long> {
    /**
     * 특정 포장사양서 ID에 속한 BOM 구성품목 목록을 조회합니다.
     *
     * @param packagingSpecId 포장사양서 ID
     * @return 해당 사양서의 BOM 구성품목 목록
     */
    List<PackagingSpecBomItem> findByPackagingSpecId(Long packagingSpecId);

    /**
     * 전체 포장사양서 BOM 구성품목을 연관 엔티티(`packagingSpec`, `product`, `brand`, `manufacturerInfo`, `masterMaterial`)와 함께 `JOIN FETCH`로 일괄 조회합니다.
     * 품목코드 오름차순, 사양서 버전 내림차순, BOM 정렬순서(`sortOrder`) 오름차순, ID 오름차순으로 정렬됩니다.
     *
     * @return 연관 엔티티가 즉시 로딩된 전체 BOM 구성품목 목록
     */
    @Query("SELECT b FROM PackagingSpecBomItem b " +
           "JOIN FETCH b.packagingSpec s " +
           "JOIN FETCH s.product p " +
           "LEFT JOIN FETCH p.brand br " +
           "LEFT JOIN FETCH p.manufacturerInfo m " +
           "LEFT JOIN FETCH b.masterMaterial mm " +
           "ORDER BY p.itemCode ASC, s.version DESC, b.sortOrder ASC, b.id ASC")
    List<PackagingSpecBomItem> findAllWithProduct();

    /**
     * 특정 제품 ID에 해당하는 포장사양서 BOM 구성품목을 연관 엔티티와 함께 `JOIN FETCH`로 조회합니다.
     * 품목코드 오름차순, 사양서 버전 내림차순, BOM 정렬순서(`sortOrder`) 오름차순, ID 오름차순으로 정렬됩니다.
     *
     * @param productId 대상 제품 ID
     * @return 해당 제품의 BOM 구성품목 목록
     */
    @Query("SELECT b FROM PackagingSpecBomItem b " +
           "JOIN FETCH b.packagingSpec s " +
           "JOIN FETCH s.product p " +
           "LEFT JOIN FETCH p.brand br " +
           "LEFT JOIN FETCH p.manufacturerInfo m " +
           "LEFT JOIN FETCH b.masterMaterial mm " +
           "WHERE p.id = :productId " +
           "ORDER BY p.itemCode ASC, s.version DESC, b.sortOrder ASC, b.id ASC")
    List<PackagingSpecBomItem> findAllByProductIdWithProduct(@Param("productId") Long productId);

    @Query("SELECT b FROM PackagingSpecBomItem b " +
           "JOIN FETCH b.packagingSpec s " +
           "JOIN FETCH s.product p " +
           "LEFT JOIN FETCH p.brand br " +
           "LEFT JOIN FETCH p.manufacturerInfo m " +
           "LEFT JOIN FETCH b.masterMaterial mm " +
           "WHERE p.id IN :productIds " +
           "ORDER BY p.itemCode ASC, s.version DESC, b.sortOrder ASC, b.id ASC")
    List<PackagingSpecBomItem> findAllByProductIdsWithProduct(
            @Param("productIds") java.util.Collection<Long> productIds);
}
