package com.example.ims.repository;

import com.example.ims.entity.SupplierApprovalStatus;
import com.example.ims.entity.SupplierGrade;
import com.example.ims.entity.SupplierQualification;
import com.example.ims.entity.SupplierType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 협력사 적격성 평가(Supplier Qualification, {@link SupplierQualification}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SupplierQualification} (`supplier_qualifications`)
 * [주요 조회 패턴] `JOIN FETCH` 기반 상태·등급·유형·사전 패턴 바인딩(`CAST(:keywordPattern AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피) 검색 및 현황 집계
 */
@Repository
public interface SupplierQualificationRepository extends JpaRepository<SupplierQualification, Long> {

    Optional<SupplierQualification> findBySupplierCode(String supplierCode);

    boolean existsBySupplierCode(String supplierCode);

    Optional<SupplierQualification> findTopByOrderBySupplierCodeDesc();

    List<SupplierQualification> findByManufacturerId(Long manufacturerId);

    @Query("SELECT sq FROM SupplierQualification sq " +
           "JOIN FETCH sq.manufacturer m " +
           "WHERE (:status IS NULL OR sq.approvalStatus = :status) " +
           "  AND (:grade IS NULL OR sq.supplierGrade = :grade) " +
           "  AND (:type IS NULL OR sq.supplierType = :type) " +
           "  AND (CAST(:keywordPattern AS string) IS NULL OR LOWER(sq.supplierCode) LIKE CAST(:keywordPattern AS string) " +
           "       OR LOWER(m.name) LIKE CAST(:keywordPattern AS string) " +
           "       OR LOWER(sq.scopeOfSupply) LIKE CAST(:keywordPattern AS string)) " +
           "ORDER BY sq.id DESC")
    Page<SupplierQualification> searchQualifications(
            @Param("status") SupplierApprovalStatus status,
            @Param("grade") SupplierGrade grade,
            @Param("type") SupplierType type,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable);

    @Query("SELECT sq.approvalStatus, COUNT(sq) FROM SupplierQualification sq GROUP BY sq.approvalStatus")
    List<Object[]> countByApprovalStatus();

    @Query("SELECT sq.supplierGrade, COUNT(sq) FROM SupplierQualification sq GROUP BY sq.supplierGrade")
    List<Object[]> countBySupplierGrade();

    @Query("SELECT sq.supplierType, COUNT(sq) FROM SupplierQualification sq GROUP BY sq.supplierType")
    List<Object[]> countBySupplierType();

    long countByApprovalStatus(SupplierApprovalStatus status);
}
