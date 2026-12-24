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
 * [주요 조회 정책] 품목코드·마스터·제조사·채널별 조회, 활성(`active = true`) 필터 및 제조사 격리(`companyFilter`), `@EntityGraph` 및 `ProductSummaryRecord` 생성자 프로젝션, PostgreSQL 17 `lower(bytea)` 회피(서비스 레이어 사전 소문자 변환/COALESCE), 네이티브 SQL 휴지통 복구/영구 삭제
 */
public interface ProductRepository extends JpaRepository<Product, Long> {
    /**
     * 품목코드로 제품 마스터를 단건 조회합니다.
     *
     * @param itemCode 품목코드
     * @return 일치하는 제품 Optional
     */
    Optional<Product> findByItemCode(String itemCode);

    /**
     * 대소문자를 구분하지 않고 품목코드로 제품 마스터를 단건 조회합니다.
     *
     * @param itemCode 품목코드
     * @return 일치하는 제품 Optional
     */
    Optional<Product> findByItemCodeIgnoreCase(String itemCode);

    /**
     * 품목코드에 연결된 상위 마스터 품목코드(`parentItemCode`)만 프로젝션 조회합니다.
     *
     * @param itemCode 하위/파생 품목코드
     * @return 상위 마스터 품목코드 Optional
     */
    @Query("SELECT p.parentItemCode FROM Product p WHERE p.itemCode = :itemCode")
    Optional<String> findParentItemCodeByItemCode(@Param("itemCode") String itemCode);

    /**
     * 다건의 품목코드 컬렉션에 해당하는 제품 목록을 일괄 조회합니다.
     *
     * @param itemCodes 품목코드 컬렉션
     * @return 조회된 제품 목록
     */
    List<Product> findByItemCodeIn(java.util.Collection<String> itemCodes);

    /**
     * 다건의 품목코드 컬렉션에 해당하는 제품과 연관 엔티티(`channels`, `dimensions`, `inboxInfo`)를 `@EntityGraph`로 일괄 로딩합니다.
     *
     * @param itemCodes 품목코드 컬렉션
     * @return 연관 정보가 즉시 로딩된 제품 목록(`DISTINCT`)
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"channels", "dimensions", "inboxInfo"})
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT p FROM Product p WHERE p.itemCode IN :itemCodes")
    List<Product> findByItemCodeInWithDetails(@org.springframework.data.repository.query.Param("itemCodes") java.util.Collection<String> itemCodes);

    /**
     * 상위 마스터 품목코드(`parentItemCode`)에 종속된 파생 제품 목록을 조회합니다.
     *
     * @param parentItemCode 상위 마스터 품목코드
     * @return 파생 제품 목록
     */
    List<Product> findByParentItemCode(String parentItemCode);

    /**
     * 마스터 제품(`isMaster = true`)으로 지정된 전체 제품 목록을 조회합니다.
     *
     * @return 마스터 제품 목록
     */
    List<Product> findByIsMasterTrue();

    /**
     * 특정 품목코드의 존재 여부를 확인합니다.
     *
     * @param itemCode 확인할 품목코드
     * @return 존재 여부
     */
    boolean existsByItemCode(String itemCode);

    /**
     * 특정 브랜드 ID를 참조하는 제품이 존재하는지 확인합니다.
     *
     * @param brandId 브랜드 ID
     * @return 참조 제품 존재 여부
     */
    boolean existsByBrandId(Long brandId);

    /**
     * 활성 상태(`active = true`)인 전체 제품 목록을 조회합니다.
     *
     * @return 활성 제품 목록
     */
    List<Product> findByActiveTrue();

    /**
     * 활성 상태(`active = true`)이면서 특정 제조사명 문자열과 일치하는 제품 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @return 해당 제조사의 활성 제품 목록
     */
    List<Product> findByActiveTrueAndManufacturer(String manufacturer);

    @Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.components WHERE p.isPlanningSet = true AND p.active = true")
    List<Product> findActivePlanningSets();

    /**
     * 특정 유통채널(`SalesChannel`)에 매핑된 활성 제품(`active = true`) 목록을 조인 조회합니다.
     *
     * @param channel 유통채널 엔티티
     * @return 해당 채널의 활성 제품 목록
     */
    @Query("SELECT p FROM Product p JOIN p.channels c WHERE c = :channel AND p.active = true")
    List<Product> findByChannel(@Param("channel") com.example.ims.entity.SalesChannel channel);

    /**
     * 활성 마스터 제품(`active = true`, `isMaster = true`)을 보유한 제조사 ID 목록을 중복 제거하여 조회합니다.
     *
     * @return 활성 마스터 제품을 보유한 제조사 ID 목록
     */
    @Query("SELECT DISTINCT p.manufacturerInfo.id FROM Product p WHERE p.active = true AND p.isMaster = true AND p.manufacturerInfo IS NOT NULL")
    List<Long> findActiveManufacturerIdsWithMasterProducts();
    
    /**
     * 휴지통 조회용으로 소프트 삭제(`is_deleted = true`)되었거나 비활성(`active = false`)인 제품을 수정일시 내림차순으로 네이티브 조회합니다.
     *
     * @return 삭제/비활성 제품 목록
     */
    @Query(value = "SELECT * FROM products WHERE is_deleted = true OR active = false ORDER BY updated_at DESC", nativeQuery = true)
    List<Product> findDeletedProducts();

    /**
     * 소프트 삭제 여부를 무시하고 ID로 제품을 네이티브 단건 조회합니다(휴지통 복구/영구 삭제 검증용).
     *
     * @param id 제품 ID
     * @return 삭제 포함 제품 Optional
     */
    @Query(value = "SELECT * FROM products WHERE id = :id", nativeQuery = true)
    java.util.Optional<Product> findProductIncludingDeleted(@Param("id") Long id);

    /**
     * 소프트 삭제된 제품을 네이티브 SQL로 복구(`is_deleted = false`, `active = true`)합니다.
     *
     * @param id 복구할 제품 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "UPDATE products SET is_deleted = false, active = true WHERE id = :id", nativeQuery = true)
    void restoreProduct(Long id);

    /**
     * 제품 영구 삭제 전 유통채널 매핑(`product_sales_channels`)을 네이티브 SQL로 선행 삭제합니다.
     *
     * @param id 대상 제품 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM product_sales_channels WHERE product_id = :id", nativeQuery = true)
    void deleteProductSalesChannelsByProductId(@Param("id") Long id);

    /**
     * 제품 영구 삭제 전 구성품 매핑(`product_components`)을 네이티브 SQL로 선행 삭제합니다.
     *
     * @param id 대상 제품 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM product_components WHERE product_id = :id", nativeQuery = true)
    void deleteProductComponentsByProductId(@Param("id") Long id);

    /**
     * 제품 영구 삭제 전 전성분 매핑(`product_ingredients`)을 네이티브 SQL로 선행 삭제합니다.
     *
     * @param id 대상 제품 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM product_ingredients WHERE product_id = :id", nativeQuery = true)
    void deleteProductIngredientsByProductId(@Param("id") Long id);

    /**
     * 제품 레코드(`products`)를 네이티브 SQL로 영구 삭제(Hard Delete)합니다.
     *
     * @param id 영구 삭제할 제품 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM products WHERE id = :id", nativeQuery = true)
    void hardDeleteProductById(@Param("id") Long id);

    /**
     * 제조사명 문자열로 제품 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @return 해당 제조사의 제품 목록
     */
    List<Product> findByManufacturer(String manufacturer);

    /**
     * 지정된 기준 시각 이후 생성된 제품을 생성일시 내림차순으로 최대 50건 조회합니다.
     *
     * @param createdAt 기준 생성일시
     * @return 최신순 상위 50건 제품 목록
     */
    List<Product> findTop50ByCreatedAtAfterOrderByCreatedAtDesc(LocalDateTime createdAt);

    /**
     * 치수/물류 상태(`dimensions.status`)와 일치하는 제품을 생성일시 내림차순으로 조회합니다.
     *
     * @param status 치수 상태값
     * @return 생성일시 내림차순 제품 목록
     */
    @Query("SELECT p FROM Product p WHERE p.dimensions.status = :status ORDER BY p.createdAt DESC")
    List<Product> findTop50ByDimensionsStatus(@Param("status") String status);

    /**
     * 지정된 기준 시각 이후 생성되고 특정 치수 상태(`dimensions.status`)를 가진 제품을 생성일시 내림차순으로 조회합니다.
     *
     * @param createdAt 기준 생성일시
     * @param status 치수 상태값
     * @return 생성일시 내림차순 제품 목록
     */
    @Query("SELECT p FROM Product p WHERE p.createdAt > :createdAt AND p.dimensions.status = :status ORDER BY p.createdAt DESC")
    List<Product> findTop50ByCreatedAtAfterAndDimensionsStatus(@Param("createdAt") LocalDateTime createdAt, @Param("status") String status);

    /**
     * [성능 최적화] `brand`와 `manufacturerInfo`를 `LEFT JOIN FETCH`로 함께 로딩하여 활성 제품(`active = true`) 페이지를 조회합니다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 활성 제품 페이지
     */
    @Query("SELECT p FROM Product p " +
           "LEFT JOIN FETCH p.brand " + 
           "LEFT JOIN FETCH p.manufacturerInfo " +
           "WHERE p.active = true")
    Page<Product> findByActiveTrue(Pageable pageable);

    /**
     * 단건 제품 상세 조회용으로 `brand`, `manufacturerInfo`, `channels`를 `@EntityGraph`로 즉시 로딩합니다.
     *
     * @param id 조회할 제품 ID
     * @return 연관 엔티티가 포함된 제품 Optional
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"brand", "manufacturerInfo", "channels"})
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    java.util.Optional<Product> findDetailedById(@Param("id") Long id);

    /**
     * [성능 최적화] 조건 검색 없는 일반 제품 목록 50건 초고속 페이징 조회
     * 8개의 COALESCE 및 EXISTS 서브쿼리를 완전히 제거하고 카운트 쿼리 조인을 배제하여 인덱스 스캔(0ms급)을 달성합니다.
     * `manufacturerInfo`, `brand`는 `LEFT JOIN`으로 결합하며 `createdAt DESC`로 정렬합니다.
     *
     * @param pageable 페이징 정보
     * @return 활성 제품 요약 DTO(`ProductSummaryRecord`) 페이지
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
     * [성능 최적화] 특정 제조사 필터(`companyFilter`) 전용 초고속 페이징 조회입니다.
     * 제조사 격리 시 `p.manufacturerInfo`를 내부 `JOIN`으로 결합하고 `createdAt DESC`로 정렬하며, 카운트 쿼리에서도 불필요한 `brand` 조인을 생략합니다.
     *
     * @param companyFilter 제조사명 필터
     * @param pageable 페이징 정보
     * @return 필터링된 활성 제품 요약 DTO(`ProductSummaryRecord`) 페이지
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
                "WHERE p.active = true AND (m.name = :companyFilter OR p.id IN :sharedIds) " +
                "ORDER BY p.createdAt DESC",
        countQuery = "SELECT count(p) FROM Product p LEFT JOIN p.manufacturerInfo m WHERE p.active = true AND (m.name = :companyFilter OR p.id IN :sharedIds)"
    )
    Page<ProductSummaryRecord> findActiveProductsSummaryByManufacturer(@Param("companyFilter") String companyFilter,
                    @Param("sharedIds") java.util.Collection<Long> sharedIds, Pageable pageable);

    /**
     * 다중 조건(제조사 격리 `companyFilter`, 품목코드, 국문/영문 제품명, 브랜드, 제조사, 전성분, 유통채널)으로 활성 제품(`active = true`) 요약 DTO를 페이징 검색합니다.
     * PostgreSQL 17의 `lower(bytea)` 타입 추론 오류를 피하기 위해 파라미터는 호출측에서 사전 소문자·패턴 가공 후 전달하며, `COALESCE(:param, '') = ''`와 `LOWER(col)` 조합 및 `EXISTS` 채널 서브쿼리를 사용하고 `createdAt DESC`로 정렬합니다.
     *
     * @param companyFilter 제조사 격리 필터 (null/빈값이면 전체)
     * @param itemCode 품목코드 LIKE 패턴
     * @param productName 국문 제품명 LIKE 패턴
     * @param englishProductName 영문 제품명 LIKE 패턴
     * @param brand 브랜드명 LIKE 패턴
     * @param manufacturer 제조사명 LIKE 패턴
     * @param ingredients 전성분 LIKE 패턴
     * @param channelNames 유통채널명 목록 (null이면 채널 필터 미적용)
     * @param pageable 페이징 정보
     * @return 검색 조건에 부합하는 활성 제품 요약 DTO(`ProductSummaryRecord`) 페이지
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
                "WHERE p.active = true AND " +
                "(COALESCE(:companyFilter, '') = '' OR m.name = :companyFilter OR p.id IN :sharedIds) AND " +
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
                    + "(COALESCE(:companyFilter, '') = '' OR m.name = :companyFilter OR p.id IN :sharedIds) AND "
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
                    @Param("sharedIds") java.util.Collection<Long> sharedIds,
                    Pageable pageable);

    /**
     * 활성 상태(`active = true`)이면서 마스터 제품(`isMaster = true`) 또는 상위 마스터 코드가 지정된 파생 제품 목록을 `brand`, `manufacturerInfo`, `channels`와 함께 `LEFT JOIN FETCH`로 일괄 조회합니다.
     *
     * @return 연관 정보가 즉시 로딩된 마스터 및 파생 제품 목록(`DISTINCT`)
     */
    @Query("SELECT DISTINCT p FROM Product p " +
           "LEFT JOIN FETCH p.brand " +
           "LEFT JOIN FETCH p.manufacturerInfo " +
           "LEFT JOIN FETCH p.channels " +
           "WHERE p.active = true " +
           "AND (p.isMaster = true OR (p.parentItemCode IS NOT NULL AND TRIM(p.parentItemCode) <> ''))")
    List<Product> findMasterAndDerivedProductsWithDetails();
}
