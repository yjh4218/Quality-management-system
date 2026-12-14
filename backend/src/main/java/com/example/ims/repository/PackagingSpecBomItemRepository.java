package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecBomItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

/**
 * [기능 정의] 포장사양서 BOM 구성품목({@link PackagingSpecBomItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpecBomItem} (`packaging_spec_bom_items`)
 * [주요 조회 패턴] `JOIN FETCH` 기반 사양서·제품·브랜드·제조사·자재마스터 일괄 로딩 조회
 */
public interface PackagingSpecBomItemRepository extends JpaRepository<PackagingSpecBomItem, Long> {
    List<PackagingSpecBomItem> findByPackagingSpecId(Long packagingSpecId);

    @Query("SELECT b FROM PackagingSpecBomItem b " +
           "JOIN FETCH b.packagingSpec s " +
           "JOIN FETCH s.product p " +
           "LEFT JOIN FETCH p.brand br " +
           "LEFT JOIN FETCH p.manufacturerInfo m " +
           "LEFT JOIN FETCH b.masterMaterial mm " +
           "ORDER BY p.itemCode ASC, s.version DESC, b.sortOrder ASC, b.id ASC")
    List<PackagingSpecBomItem> findAllWithProduct();

    @Query("SELECT b FROM PackagingSpecBomItem b " +
           "JOIN FETCH b.packagingSpec s " +
           "JOIN FETCH s.product p " +
           "LEFT JOIN FETCH p.brand br " +
           "LEFT JOIN FETCH p.manufacturerInfo m " +
           "LEFT JOIN FETCH b.masterMaterial mm " +
           "WHERE p.id = :productId " +
           "ORDER BY p.itemCode ASC, s.version DESC, b.sortOrder ASC, b.id ASC")
    List<PackagingSpecBomItem> findAllByProductIdWithProduct(@Param("productId") Long productId);
}
