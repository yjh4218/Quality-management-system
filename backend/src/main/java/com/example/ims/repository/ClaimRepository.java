package com.example.ims.repository;

import com.example.ims.entity.Claim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;

/**
 * [기능 정의] 고객 클레임({@link Claim}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Claim} (`claims`)
 * [주요 조회 패턴] 제조사 격리(`sharedWithManufacturer = true`), 접수일·품목별 조회, Specification 동적 검색, `@SQLRestriction` 우회 휴지통 조회/복구, 시퀀스 채번
 */
public interface ClaimRepository extends JpaRepository<Claim, Long>, JpaSpecificationExecutor<Claim> {
    List<Claim> findByManufacturer(String manufacturer);
    List<Claim> findByManufacturerAndSharedWithManufacturerTrue(String manufacturer);
    List<Claim> findByReceiptDateAfter(LocalDate date);
    List<Claim> findByReceiptDateBetween(LocalDate startDate, LocalDate endDate);
    List<Claim> findByReceiptDateBetweenAndItemCode(LocalDate startDate, LocalDate endDate, String itemCode);
    List<Claim> findByReceiptDateAfterOrderByReceiptDateDesc(LocalDate date);
    List<Claim> findTop50ByReceiptDateAfterOrderByReceiptDateDesc(LocalDate date);

    List<Claim> findTop50ByManufacturerAndReceiptDateAfterOrderByReceiptDateDesc(String manufacturer, LocalDate date);
    
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"claimPhotos"})
    java.util.Optional<Claim> findByClaimNumber(String claimNumber);
    long countByReceiptDate(LocalDate date);
    long countBySharedWithManufacturerTrue();

    // [신규] 제조사 품질 답변 완료 알림용
    List<Claim> findTop50ByMfrTerminationDateAfterOrderByMfrTerminationDateDesc(LocalDate date);

    // [휴지통] 삭제된 항목 조회 (Native Query로 SQLRestriction 우회)
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM claims WHERE is_deleted = true ORDER BY updated_at DESC", nativeQuery = true)
    List<Claim> findDeletedClaims();

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE claims SET is_deleted = false WHERE id = :id", nativeQuery = true)
    void restoreClaim(Long id);

    /**
     * PostgreSQL 시퀀스 기반 클레임 채번 (동시성 보장)
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT nextval('claim_number_seq')", nativeQuery = true)
    Long getNextClaimSequence();

    @Override
    List<Claim> findAll(org.springframework.data.jpa.domain.Specification<Claim> spec);

    @Override
    org.springframework.data.domain.Page<Claim> findAll(org.springframework.data.jpa.domain.Specification<Claim> spec, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"claimPhotos"})
    @Override
    java.util.Optional<Claim> findById(Long id);
}
