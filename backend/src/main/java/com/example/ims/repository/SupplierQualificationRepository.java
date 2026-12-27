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
 * [주요 조회 정책] `JOIN FETCH`(`manufacturer`) 기반 상태·등급·유형·사전 패턴 바인딩(`CAST(:keywordPattern AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피) 페이징 검색, ID 내림차순 정렬 및 현황 집계
 */
@Repository
public interface SupplierQualificationRepository extends JpaRepository<SupplierQualification, Long> {

    /**
     * 협력사 코드(`supplierCode`)로 적격성 평가 정보를 단건 조회합니다.
     *
     * @param supplierCode 협력사 코드
     * @return 협력사 적격성 평가 엔티티(Optional)
     */
    Optional<SupplierQualification> findBySupplierCode(String supplierCode);

    /**
     * 동일한 협력사 코드가 이미 등록되어 있는지 여부를 확인합니다.
     *
     * @param supplierCode 협력사 코드
     * @return 존재하면 true, 아니면 false
     */
    boolean existsBySupplierCode(String supplierCode);

    /**
     * 가장 큰 협력사 코드 기준 최상위 적격성 평가 엔티티 1건을 조회합니다(신규 코드 채번용).
     *
     * @return 협력사 코드 내림차순 최상위 엔티티(Optional)
     */
    Optional<SupplierQualification> findTopByOrderBySupplierCodeDesc();

    /**
     * 특정 제조사 ID(`manufacturerId`)에 연결된 적격성 평가 목록을 조회합니다.
     *
     * @param manufacturerId 제조사 ID
     * @return 해당 제조사의 적격성 평가 목록
     */
    List<SupplierQualification> findByManufacturerId(Long manufacturerId);

    /**
     * 승인 상태, 협력사 등급, 유형, 검색 패턴으로 협력사 적격성 평가 목록을 페이징 검색합니다.
     * `manufacturer`를 `JOIN FETCH`로 함께 로딩하며, PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 사전 소문자·와일드카드 처리된 `keywordPattern`에 `CAST(:keywordPattern AS string)`을 적용합니다.
     *
     * @param status         승인 상태 (선택)
     * @param grade          협력사 등급 (선택)
     * @param type           협력사 유형 (선택)
     * @param keywordPattern 사전 가공된 LIKE 검색 패턴(예: `%keyword%`, 선택)
     * @param pageable       페이징 정보
     * @return ID 내림차순으로 정렬된 협력사 적격성 평가 페이지
     */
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

    /**
     * 승인 상태(`approvalStatus`)별 협력사 적격성 평가 건수를 그룹 집계합니다.
     *
     * @return `[승인상태, 건수]` 배열 목록
     */
    @Query("SELECT sq.approvalStatus, COUNT(sq) FROM SupplierQualification sq GROUP BY sq.approvalStatus")
    List<Object[]> countByApprovalStatus();

    /**
     * 협력사 등급(`supplierGrade`)별 건수를 그룹 집계합니다.
     *
     * @return `[협력사등급, 건수]` 배열 목록
     */
    @Query("SELECT sq.supplierGrade, COUNT(sq) FROM SupplierQualification sq GROUP BY sq.supplierGrade")
    List<Object[]> countBySupplierGrade();

    /**
     * 협력사 유형(`supplierType`)별 건수를 그룹 집계합니다.
     *
     * @return `[협력사유형, 건수]` 배열 목록
     */
    @Query("SELECT sq.supplierType, COUNT(sq) FROM SupplierQualification sq GROUP BY sq.supplierType")
    List<Object[]> countBySupplierType();

    /**
     * 특정 승인 상태에 해당하는 협력사 적격성 평가 건수를 조회합니다.
     *
     * @param status 승인 상태
     * @return 해당 상태의 건수
     */
    long countByApprovalStatus(SupplierApprovalStatus status);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT supplier_code FROM supplier_qualifications WHERE supplier_code LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedSupplierCodes(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
