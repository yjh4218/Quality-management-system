package com.example.ims.repository;

import com.example.ims.entity.Claim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;

/**
 * [기능 정의] 고객 클레임({@link Claim}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Claim} (`claims`)
 * [주요 조회 정책] 제조사 격리(`sharedWithManufacturer = true`), 접수일·품목별 조회, Specification 동적 검색, `@SQLRestriction` 우회 휴지통 조회/복구, 시퀀스 채번
 */
public interface ClaimRepository extends JpaRepository<Claim, Long>, JpaSpecificationExecutor<Claim> {
    /**
     * 제조사명 기준으로 클레임 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @return 해당 제조사의 클레임 목록
     */
    List<Claim> findByManufacturer(String manufacturer);

    /**
     * 제조사에 공유된(`sharedWithManufacturer = true`) 클레임만 제조사명 기준으로 격리 조회합니다.
     *
     * @param manufacturer 제조사명
     * @return 제조사 공유 승인된 클레임 목록
     */
    List<Claim> findByManufacturerAndSharedWithManufacturerTrue(String manufacturer);

    /**
     * 지정된 접수일 이후에 접수된 클레임 목록을 조회합니다.
     *
     * @param date 기준 접수일(초과)
     * @return 기준일 이후 접수된 클레임 목록
     */
    List<Claim> findByReceiptDateAfter(LocalDate date);

    /**
     * 접수일 구간(`startDate` ~ `endDate`) 내의 클레임 목록을 조회합니다.
     *
     * @param startDate 조회 시작 접수일
     * @param endDate   조회 종료 접수일
     * @return 해당 기간에 접수된 클레임 목록
     */
    List<Claim> findByReceiptDateBetween(LocalDate startDate, LocalDate endDate);

    /**
     * 접수일 구간과 품목코드 조건으로 클레임 목록을 조회합니다.
     *
     * @param startDate 조회 시작 접수일
     * @param endDate   조회 종료 접수일
     * @param itemCode  품목코드
     * @return 기간 및 품목코드에 일치하는 클레임 목록
     */
    List<Claim> findByReceiptDateBetweenAndItemCode(LocalDate startDate, LocalDate endDate, String itemCode);

    /**
     * 지정된 접수일 이후의 클레임을 접수일 역순(최신순)으로 조회합니다.
     *
     * @param date 기준 접수일(초과)
     * @return 접수일 역순으로 정렬된 클레임 목록
     */
    List<Claim> findByReceiptDateAfterOrderByReceiptDateDesc(LocalDate date);

    /**
     * 지정된 접수일 이후의 클레임 중 최신 50건을 접수일 역순으로 조회합니다.
     *
     * @param date 기준 접수일(초과)
     * @return 접수일 역순 상위 50건 클레임 목록
     */
    List<Claim> findTop50ByReceiptDateAfterOrderByReceiptDateDesc(LocalDate date);

    /**
     * 특정 제조사의 지정 접수일 이후 클레임 중 최신 50건을 접수일 역순으로 조회합니다.
     *
     * @param manufacturer 제조사명
     * @param date         기준 접수일(초과)
     * @return 제조사별 접수일 역순 상위 50건 클레임 목록
     */
    List<Claim> findTop50ByManufacturerAndSharedWithManufacturerTrueAndReceiptDateAfterOrderByReceiptDateDesc(
            String manufacturer, LocalDate date);
    
    /**
     * 클레임 번호로 단건 조회하며 첨부 사진(`claimPhotos`) 연관 엔티티를 `@EntityGraph`로 즉시 페치 조인합니다.
     *
     * @param claimNumber 클레임 번호
     * @return 첨부 사진이 포함된 클레임(없으면 빈 Optional)
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"claimPhotos"})
    java.util.Optional<Claim> findByClaimNumber(String claimNumber);

    /**
     * 특정 접수일에 접수된 클레임 건수를 집계합니다.
     *
     * @param date 접수일
     * @return 해당 접수일의 클레임 건수
     */
    long countByReceiptDate(LocalDate date);

    /**
     * 제조사에 공유된(`sharedWithManufacturer = true`) 전체 클레임 건수를 집계합니다.
     *
     * @return 제조사 공유 클레임 건수
     */
    long countBySharedWithManufacturerTrue();

    /**
     * 제조사 품질 답변 완료 알림용으로 지정된 종결일 이후의 클레임 상위 50건을 종결일 역순으로 조회합니다.
     *
     * @param date 기준 제조사 종결일(초과)
     * @return 제조사 종결일 역순 상위 50건 클레임 목록
     */
    // [신규] 제조사 품질 답변 완료 알림용
    List<Claim> findTop50ByMfrTerminationDateAfterOrderByMfrTerminationDateDesc(LocalDate date);

    /**
     * 휴지통 목록 조회를 위해 엔티티의 `@SQLRestriction`을 우회하여 소프트 삭제된(`is_deleted = true`) 클레임을 수정일시 역순으로 네이티브 조회합니다.
     *
     * @return 소프트 삭제된 클레임 목록
     */
    // [휴지통] 삭제된 항목 조회 (Native Query로 SQLRestriction 우회)
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM claims WHERE is_deleted = true ORDER BY updated_at DESC", nativeQuery = true)
    List<Claim> findDeletedClaims();

    /**
     * 휴지통에서 클레임을 복구하기 위해 `is_deleted` 플래그를 `false`로 네이티브 업데이트합니다.
     *
     * @param id 복구할 클레임 식별자
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE claims SET is_deleted = false WHERE id = :id", nativeQuery = true)
    void restoreClaim(Long id);

    /**
     * PostgreSQL 시퀀스(`claim_number_seq`) 기반 클레임 번호 채번 값을 조회합니다(동시성 보장).
     *
     * @return 다음 클레임 시퀀스 번호
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT nextval('claim_number_seq')", nativeQuery = true)
    Long getNextClaimSequence();

    /**
     * 동적 {@link org.springframework.data.jpa.domain.Specification} 조건으로 클레임 전체 목록을 조회합니다.
     *
     * @param spec 동적 검색 조건
     * @return 조건에 일치하는 클레임 목록
     */
    @Override
    List<Claim> findAll(org.springframework.data.jpa.domain.Specification<Claim> spec);

    /**
     * 동적 {@link org.springframework.data.jpa.domain.Specification} 조건으로 클레임을 페이징 조회합니다.
     *
     * @param spec     동적 검색 조건
     * @param pageable 페이징 정보
     * @return 조건에 일치하는 클레임 페이지
     */
    @Override
    org.springframework.data.domain.Page<Claim> findAll(org.springframework.data.jpa.domain.Specification<Claim> spec, org.springframework.data.domain.Pageable pageable);

    /**
     * ID로 클레임을 단건 조회하며 첨부 사진(`claimPhotos`) 연관 엔티티를 `@EntityGraph`로 즉시 페치 조인합니다.
     *
     * @param id 클레임 식별자
     * @return 첨부 사진이 포함된 클레임(없으면 빈 Optional)
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"claimPhotos"})
    @Override
    java.util.Optional<Claim> findById(Long id);
}
