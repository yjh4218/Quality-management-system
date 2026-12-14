package com.example.ims.repository;

import com.example.ims.entity.Product;
import com.example.ims.dto.ProductSummaryRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제품코드 마스터({@link Product}) 데이터 접근 및 초고속 요약 프로젝션 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Product} (`products`)
 * [주요 조회 패턴] 품목코드·마스터·제조사·채널별 조회, `@EntityGraph` 및 `ProductSummaryRecord` 생성자 프로젝션, 네이티브 SQL 휴지통 복구/영구 삭제
 */
public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findByItemCode(String itemCode);
    Optional<Product> findByItemCodeIgnoreCase(String itemCode);

    @Query("SELECT p.parentItemCode FROM Product p WHERE p.itemCode = :itemCode")
    Optional<String> findParentItemCodeByItemCode(@Param("itemCode") String itemCode);

    List<Product> findByItemCodeIn(java.util.Collection<String> itemCodes);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"channels", "dimensions", "inboxInfo"})
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT p FROM Product p WHERE p.itemCode IN :itemCodes")
    List<Product> findByItemCodeInWithDetails(@org.springframework.data.repository.query.Param("itemCodes") java.util.Collection<String> itemCodes);
    List<Product> findByParentItemCode(String parentItemCode);
    List<Product> findByIsMasterTrue();
    boolean existsByItemCode(String itemCode);
    boolean existsByBrandId(Long brandId);
    List<Product> findByActiveTrue();
    List<Product> findByActiveTrueAndManufacturer(String manufacturer);

    @Query("SELECT p FROM Product p JOIN p.channels c WHERE c = :channel AND p.active = true")
    List<Product> findByChannel(@Param("channel") com.example.ims.entity.SalesChannel channel);

    @Query("SELECT DISTINCT p.manufacturerInfo.id FROM Product p WHERE p.active = true AND p.isMaster = true AND p.manufacturerInfo IS NOT NULL")
    List<Long> findActiveManufacturerIdsWithMasterProducts();
    
    @Query(value = "SELECT * FROM products WHERE is_deleted = true OR active = false ORDER BY updated_at DESC", nativeQuery = true)
    List<Product> findDeletedProducts();

    @Query(value = "SELECT * FROM products WHERE id = :id", nativeQuery = true)
    java.util.Optional<Product> findProductIncludingDeleted(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "UPDATE products SET is_deleted = false, active = true WHERE id = :id", nativeQuery = true)
    void restoreProduct(Long id);

    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM product_sales_channels WHERE product_id = :id", nativeQuery = true)
    void deleteProductSalesChannelsByProductId(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM product_components WHERE product_id = :id", nativeQuery = true)
    void deleteProductComponentsByProductId(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM product_ingredients WHERE product_id = :id", nativeQuery = true)
    void deleteProductIngredientsByProductId(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM products WHERE id = :id", nativeQuery = true)
    void hardDeleteProductById(@Param("id") Long id);
    List<Product> findByManufacturer(String manufacturer);
    List<Product> findTop50ByCreatedAtAfterOrderByCreatedAtDesc(LocalDateTime createdAt);

    @Query("SELECT p FROM Product p WHERE p.dimensions.status = :status ORDER BY p.createdAt DESC")
    List<Product> findTop50ByDimensionsStatus(@Param("status") String status);

    @Query("SELECT p FROM Product p WHERE p.createdAt > :createdAt AND p.dimensions.status = :status ORDER BY p.createdAt DESC")
    List<Product> findTop50ByCreatedAtAfterAndDimensionsStatus(@Param("createdAt") LocalDateTime createdAt, @Param("status") String status);

    /**
     * [성능 최적화] 생성자 프로젝션을 사용하여 N+1 문제를 해결합니다.
     */
    @Query("SELECT p FROM Product p " +
           "LEFT JOIN FETCH p.brand " + 
           "LEFT JOIN FETCH p.manufacturerInfo " +
           "WHERE p.active = true")
    Page<Product> findByActiveTrue(Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"brand", "manufacturerInfo", "channels"})
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    java.util.Optional<Product> findDetailedById(@Param("id") Long id);

    /**
     * [성능 최적화] 조건 검색 없는 일반 제품 목록 50건 초고속 페이징 조회
     * 8개의 COALESCE 및 EXISTS 서브쿼리를 완전히 제거하고 카운트 쿼리 조인을 배제하여 인덱스 스캔(0ms급)을 달성합니다.
     */
    @Query(
        value = "SELECT new com.example.ims.dto.ProductSummaryRecord(" +
                "p.id, p.itemCode, p.productName, p.englishProductName, p.productType, " +
                "b.name, m.name, p.shelfLifeMonths, p.ingredients, p.isMaster, p.active, p.isPlanningSet, p.createdAt, " +
                "COALESCE(p.dimensions.status, '가안'), p.dimensions.width, p.dimensions.length, p.dimensions.height, p.weight, " +
                "p.inboxInfo.inboxQuantity, p.inboxInfo.inboxWeight, " +
                "p.outboxInfo.outboxQuantity, p.outboxInfo.outboxWeight, " +
                "p.palletInfo.palletQuantity, " +
                "p.packagingMaterial.materialBody, p.packagingMaterial.weightBody, " +
                "p.packagingMaterial.materialLabel, p.packagingMaterial.weightLabel, " +
                "p.packagingMaterial.materialCap, p.packagingMaterial.weightCap, " +
                "p.packagingMaterial.materialSealing, p.packagingMaterial.weightSealing, " +
                "p.packagingMaterial.materialPump, p.packagingMaterial.weightPump, " +
                "p.packagingMaterial.materialOuterBox, p.packagingMaterial.weightOuterBox, " +
                "p.packagingMaterial.materialTool, p.packagingMaterial.weightTool, " +
                "p.packagingMaterial.materialPacking, p.packagingMaterial.weightPacking, " +
                "p.packagingMaterial.materialEtc, p.packagingMaterial.weightEtc, " +
                "p.packagingMaterial.manufacturerContainer, p.packagingMaterial.manufacturerLabel, " +
                "p.packagingMaterial.manufacturerOuterBox, p.packagingMaterial.manufacturerEtc, " +
                "p.packagingMaterial.materialRemarks) " +
                "FROM Product p " +
                "LEFT JOIN p.manufacturerInfo m " +
                "LEFT JOIN p.brand b " +
                "WHERE p.active = true " +
                "ORDER BY p.createdAt DESC",
        countQuery = "SELECT count(p) FROM Product p WHERE p.active = true"
    )
    Page<ProductSummaryRecord> findActiveProductsSummary(Pageable pageable);

    /**
     * [성능 최적화] 특정 제조사 필터 전용 초고속 페이징 조회
     */
    @Query(
        value = "SELECT new com.example.ims.dto.ProductSummaryRecord(" +
                "p.id, p.itemCode, p.productName, p.englishProductName, p.productType, " +
                "b.name, m.name, p.shelfLifeMonths, p.ingredients, p.isMaster, p.active, p.isPlanningSet, p.createdAt, " +
                "COALESCE(p.dimensions.status, '가안'), p.dimensions.width, p.dimensions.length, p.dimensions.height, p.weight, " +
                "p.inboxInfo.inboxQuantity, p.inboxInfo.inboxWeight, " +
                "p.outboxInfo.outboxQuantity, p.outboxInfo.outboxWeight, " +
                "p.palletInfo.palletQuantity, " +
                "p.packagingMaterial.materialBody, p.packagingMaterial.weightBody, " +
                "p.packagingMaterial.materialLabel, p.packagingMaterial.weightLabel, " +
                "p.packagingMaterial.materialCap, p.packagingMaterial.weightCap, " +
                "p.packagingMaterial.materialSealing, p.packagingMaterial.weightSealing, " +
                "p.packagingMaterial.materialPump, p.packagingMaterial.weightPump, " +
                "p.packagingMaterial.materialOuterBox, p.packagingMaterial.weightOuterBox, " +
                "p.packagingMaterial.materialTool, p.packagingMaterial.weightTool, " +
                "p.packagingMaterial.materialPacking, p.packagingMaterial.weightPacking, " +
                "p.packagingMaterial.materialEtc, p.packagingMaterial.weightEtc, " +
                "p.packagingMaterial.manufacturerContainer, p.packagingMaterial.manufacturerLabel, " +
                "p.packagingMaterial.manufacturerOuterBox, p.packagingMaterial.manufacturerEtc, " +
                "p.packagingMaterial.materialRemarks) " +
                "FROM Product p " +
                "JOIN p.manufacturerInfo m " +
                "LEFT JOIN p.brand b " +
                "WHERE p.active = true AND m.name = :companyFilter " +
                "ORDER BY p.createdAt DESC",
        countQuery = "SELECT count(p) FROM Product p JOIN p.manufacturerInfo m WHERE p.active = true AND m.name = :companyFilter"
    )
    Page<ProductSummaryRecord> findActiveProductsSummaryByManufacturer(@Param("companyFilter") String companyFilter, Pageable pageable);

    @Query(
        value = "SELECT new com.example.ims.dto.ProductSummaryRecord(" +
                "p.id, p.itemCode, p.productName, p.englishProductName, p.productType, " +
                "b.name, m.name, p.shelfLifeMonths, p.ingredients, p.isMaster, p.active, p.isPlanningSet, p.createdAt, " +
                "COALESCE(p.dimensions.status, '가안'), p.dimensions.width, p.dimensions.length, p.dimensions.height, p.weight, " +
                "p.inboxInfo.inboxQuantity, p.inboxInfo.inboxWeight, " +
                "p.outboxInfo.outboxQuantity, p.outboxInfo.outboxWeight, " +
                "p.palletInfo.palletQuantity, " +
                "p.packagingMaterial.materialBody, p.packagingMaterial.weightBody, " +
                "p.packagingMaterial.materialLabel, p.packagingMaterial.weightLabel, " +
                "p.packagingMaterial.materialCap, p.packagingMaterial.weightCap, " +
                "p.packagingMaterial.materialSealing, p.packagingMaterial.weightSealing, " +
                "p.packagingMaterial.materialPump, p.packagingMaterial.weightPump, " +
                "p.packagingMaterial.materialOuterBox, p.packagingMaterial.weightOuterBox, " +
                "p.packagingMaterial.materialTool, p.packagingMaterial.weightTool, " +
                "p.packagingMaterial.materialPacking, p.packagingMaterial.weightPacking, " +
                "p.packagingMaterial.materialEtc, p.packagingMaterial.weightEtc, " +
                "p.packagingMaterial.manufacturerContainer, p.packagingMaterial.manufacturerLabel, " +
                "p.packagingMaterial.manufacturerOuterBox, p.packagingMaterial.manufacturerEtc, " +
                "p.packagingMaterial.materialRemarks) " +
                "FROM Product p " +
                "LEFT JOIN p.manufacturerInfo m " +
                "LEFT JOIN p.brand b " +
                "WHERE p.active = true AND " +
                "(COALESCE(:companyFilter, '') = '' OR m.name = :companyFilter) AND " +
                "(COALESCE(:itemCode, '') = '' OR LOWER(p.itemCode) LIKE :itemCode) AND " +
                "(COALESCE(:productName, '') = '' OR LOWER(p.productName) LIKE :productName) AND " +
                "(COALESCE(:englishProductName, '') = '' OR LOWER(p.englishProductName) LIKE :englishProductName) AND " +
                "(COALESCE(:brand, '') = '' OR (b IS NOT NULL AND LOWER(b.name) LIKE :brand)) AND " +
                "(COALESCE(:manufacturer, '') = '' OR (m IS NOT NULL AND LOWER(m.name) LIKE :manufacturer)) AND " +
                "(COALESCE(:ingredients, '') = '' OR LOWER(p.ingredients) LIKE :ingredients) AND " +
                "(:#{#channelNames == null} = true OR EXISTS (SELECT 1 FROM p.channels ch WHERE ch.name IN :channelNames)) " +
                "ORDER BY p.createdAt DESC",
        countQuery = "SELECT count(p) FROM Product p LEFT JOIN p.manufacturerInfo m LEFT JOIN p.brand b WHERE "
                    + "p.active = true AND "
                    + "(COALESCE(:companyFilter, '') = '' OR m.name = :companyFilter) AND "
                    + "(COALESCE(:itemCode, '') = '' OR LOWER(p.itemCode) LIKE :itemCode) AND "
                    + "(COALESCE(:productName, '') = '' OR LOWER(p.productName) LIKE :productName) AND "
                    + "(COALESCE(:englishProductName, '') = '' OR LOWER(p.englishProductName) LIKE :englishProductName) AND "
                    + "(COALESCE(:brand, '') = '' OR (b IS NOT NULL AND LOWER(b.name) LIKE :brand)) AND "
                    + "(COALESCE(:manufacturer, '') = '' OR (m IS NOT NULL AND LOWER(m.name) LIKE :manufacturer)) AND "
                    + "(COALESCE(:ingredients, '') = '' OR LOWER(p.ingredients) LIKE :ingredients) AND "
                    + "(:#{#channelNames == null} = true OR EXISTS (SELECT 1 FROM p.channels ch WHERE ch.name IN :channelNames))"
    )
    Page<ProductSummaryRecord> searchProductsSummary(
                    @Param("companyFilter") String companyFilter,
                    @Param("itemCode") String itemCode,
                    @Param("productName") String productName,
                    @Param("englishProductName") String englishProductName,
                    @Param("brand") String brand,
                    @Param("manufacturer") String manufacturer,
                    @Param("ingredients") String ingredients,
                    @Param("channelNames") List<String> channelNames,
                    Pageable pageable);

    @Query("SELECT DISTINCT p FROM Product p " +
           "LEFT JOIN FETCH p.brand " +
           "LEFT JOIN FETCH p.manufacturerInfo " +
           "LEFT JOIN FETCH p.channels " +
           "WHERE p.active = true " +
           "AND (p.isMaster = true OR (p.parentItemCode IS NOT NULL AND TRIM(p.parentItemCode) <> ''))")
    List<Product> findMasterAndDerivedProductsWithDetails();
}
