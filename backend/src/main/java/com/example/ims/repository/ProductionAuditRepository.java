package com.example.ims.repository;

import com.example.ims.entity.ProductionAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 신제품 생산감리({@link ProductionAudit}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ProductionAudit} (`production_audit`)
 * [주요 조회 정책] 활성 품목 연동 조회, 소프트 삭제(`deleted`) 제외, 제조사 격리(`isDisclosed = true` / `photoAuditDisclosed = true`), 미등록 대기 품목 조회 및 네이티브 SQL 휴지통 조회/복구
 */
public interface ProductionAuditRepository extends JpaRepository<ProductionAudit, Long> {
    /**
     * 품목코드로 생산감리 정보를 단건 조회합니다.
     *
     * @param itemCode 제품 품목코드
     * @return 일치하는 생산감리 Optional
     */
    java.util.Optional<ProductionAudit> findByItemCode(String itemCode);

    /**
     * 소프트 삭제되지 않았으며(`deleted = false OR NULL`) 활성 제품(`Product.active = true`)과 매칭되는 전체 생산감리 목록을 조회합니다.
     *
     * @return 활성 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM ProductionAudit a WHERE (a.deleted = false OR a.deleted IS NULL) AND EXISTS (SELECT p FROM Product p WHERE p.itemCode = a.itemCode AND p.active = true)")
    List<ProductionAudit> findByIsDeletedFalse();

    /**
     * 내부 관리자용으로 특정 제조사의 소프트 삭제되지 않은 활성 제품 연동 생산감리 목록을 조회합니다(`isDisclosed` 무관).
     *
     * @param manufacturerName 제조사명 (양끝 공백 제거 비교)
     * @return 해당 제조사의 활성 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM ProductionAudit a WHERE (a.deleted = false OR a.deleted IS NULL) AND TRIM(a.manufacturerName) = TRIM(:manufacturerName) AND EXISTS (SELECT p FROM Product p WHERE p.itemCode = a.itemCode AND p.active = true)")
    List<ProductionAudit> findByManufacturerNameAndIsDeletedFalseInternal(String manufacturerName);

    /**
     * 제조사 격리 정책에 따라 공개 설정(`isDisclosed = true`)된 특정 제조사의 활성 생산감리 목록을 조회합니다.
     *
     * @param manufacturerName 제조사명 (양끝 공백 제거 비교)
     * @return 공개된 제조사 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM ProductionAudit a WHERE (a.deleted = false OR a.deleted IS NULL) AND TRIM(a.manufacturerName) = TRIM(:manufacturerName) AND a.isDisclosed = true AND EXISTS (SELECT p FROM Product p WHERE p.itemCode = a.itemCode AND p.active = true)")
    List<ProductionAudit> findByManufacturerNameAndIsDisclosedTrueAndIsDeletedFalse(String manufacturerName);

    /**
     * 활성 제품 중 아직 유효한 생산감리가 등록되지 않은 미등록 대기 품목 목록을 제조사 정보(`LEFT JOIN FETCH p.manufacturerInfo`)와 함께 조회합니다.
     *
     * @return 생산감리 미등록 대기 제품 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.manufacturerInfo WHERE p.active = true AND NOT EXISTS " +
            "(SELECT a FROM ProductionAudit a WHERE a.itemCode = p.itemCode AND (a.deleted = false OR a.deleted IS NULL))")
    List<com.example.ims.entity.Product> findPendingProducts();

    /**
     * 내부 관리자용으로 특정 제조사의 활성 제품 중 생산감리 미등록 대기 품목 목록을 조회합니다(`photoAuditDisclosed` 무관).
     *
     * @param manufacturerName 제조사명
     * @return 해당 제조사의 생산감리 미등록 대기 제품 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.manufacturerInfo WHERE p.active = true " +
            "AND (TRIM(p.manufacturerInfo.name) = TRIM(:manufacturerName) OR TRIM(p.manufacturer) = TRIM(:manufacturerName)) " +
            "AND NOT EXISTS (SELECT a FROM ProductionAudit a WHERE a.itemCode = p.itemCode AND (a.deleted = false OR a.deleted IS NULL))")
    List<com.example.ims.entity.Product> findPendingProductsByManufacturerInternal(String manufacturerName);

    /**
     * 제조사 격리 정책에 따라 사진 감리 공개(`photoAuditDisclosed = true`)된 특정 제조사의 미등록 대기 품목 목록을 조회합니다.
     *
     * @param manufacturerName 제조사명
     * @return 공개된 제조사의 생산감리 미등록 대기 제품 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.manufacturerInfo WHERE p.active = true " +
            "AND (TRIM(p.manufacturerInfo.name) = TRIM(:manufacturerName) OR TRIM(p.manufacturer) = TRIM(:manufacturerName)) AND p.photoAuditDisclosed = true " +
            "AND NOT EXISTS (SELECT a FROM ProductionAudit a WHERE a.itemCode = p.itemCode AND (a.deleted = false OR a.deleted IS NULL))")
    List<com.example.ims.entity.Product> findPendingProductsByManufacturerAndIsDisclosedTrue(String manufacturerName);

    // Dashboard Queries - 표준 JPQL로 변환 (DB 교차 호환성 확보)
    /**
     * 대시보드용으로 특정 상태의 생산감리 목록을 업로드 일시(`uploadDate`) 내림차순으로 조회합니다.
     *
     * @param status 조회할 감리 상태
     * @return 업로드 일시 내림차순 정렬된 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM ProductionAudit a WHERE a.status = :status ORDER BY a.uploadDate DESC")
    List<ProductionAudit> findTop50ByStatusAndIsDeletedFalseOrderByUploadDateDesc(@org.springframework.data.repository.query.Param("status") String status);
    
    /**
     * 제조사 격리 정책이 적용된 대시보드용 조회로, 공개(`isDisclosed = true`) 상태인 특정 제조사·상태의 생산감리를 업로드 일시 내림차순으로 조회합니다.
     *
     * @param manufacturerName 제조사명
     * @param status 조회할 감리 상태
     * @return 공개된 제조사의 업로드 일시 내림차순 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT a FROM ProductionAudit a WHERE a.manufacturerName = :manufacturerName AND a.status = :status AND a.isDisclosed = true ORDER BY a.uploadDate DESC")
    List<ProductionAudit> findTop50ByManufacturerNameAndStatusAndIsDisclosedTrueAndIsDeletedFalseOrderByUploadDateDesc(@org.springframework.data.repository.query.Param("manufacturerName") String manufacturerName, @org.springframework.data.repository.query.Param("status") String status);

    /**
     * 휴지통에 보관된 소프트 삭제(`is_deleted = true`) 생산감리 목록을 업로드 일시 내림차순으로 네이티브 조회합니다.
     *
     * @return 삭제된 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM production_audit WHERE is_deleted = true ORDER BY upload_date DESC", nativeQuery = true)
    List<ProductionAudit> findDeletedAudits();

    /**
     * 특정 품목코드에 해당하는 소프트 삭제(`is_deleted = true`) 생산감리 이력을 업로드 일시 내림차순으로 네이티브 조회합니다.
     *
     * @param itemCode 제품 품목코드
     * @return 해당 품목의 삭제된 생산감리 목록
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM production_audit WHERE is_deleted = true AND item_code = :itemCode ORDER BY upload_date DESC", nativeQuery = true)
    List<ProductionAudit> findDeletedAuditsByItemCode(@org.springframework.data.repository.query.Param("itemCode") String itemCode);

    /**
     * 소프트 삭제된 생산감리 건을 네이티브 SQL로 복구(`is_deleted = false`)합니다.
     *
     * @param id 복구할 생산감리 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE production_audit SET is_deleted = false WHERE id = :id", nativeQuery = true)
    void restoreAudit(Long id);
}
