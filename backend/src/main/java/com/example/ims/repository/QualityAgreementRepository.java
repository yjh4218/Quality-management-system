package com.example.ims.repository;

import com.example.ims.entity.AgreementStatus;
import com.example.ims.entity.AgreementType;
import com.example.ims.entity.QualityAgreement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 협력사 품질협정서(Quality Agreement, {@link QualityAgreement}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link QualityAgreement} (`quality_agreements`)
 * [주요 조회 정책] `JOIN FETCH` 기반 상태·유형·키워드(PostgreSQL 17 `lower(bytea)` 방지를 위해 `CAST(:keyword AS string)` 적용) 검색, 만료 임박 건수 및 활성 협정 제조사 수 집계
 */
@Repository
public interface QualityAgreementRepository extends JpaRepository<QualityAgreement, Long> {

    /**
     * 품질협정서 관리번호로 단건 조회합니다.
     *
     * @param agreementNumber 협정서 관리번호
     * @return 일치하는 품질협정서 Optional
     */
    Optional<QualityAgreement> findByAgreementNumber(String agreementNumber);

    /**
     * 품질협정서 관리번호의 중복 여부를 확인합니다.
     *
     * @param agreementNumber 협정서 관리번호
     * @return 존재 여부
     */
    boolean existsByAgreementNumber(String agreementNumber);

    /**
     * 가장 큰 협정서 관리번호 1건을 내림차순으로 조회하여 채번 시퀀스 계산에 사용합니다.
     *
     * @return 관리번호 내림차순 최상위 1건 Optional
     */
    Optional<QualityAgreement> findTopByOrderByAgreementNumberDesc();

    /**
     * 특정 제조사 ID에 속한 품질협정서 목록을 조회합니다.
     *
     * @param manufacturerId 제조사 ID
     * @return 해당 제조사의 품질협정서 목록
     */
    List<QualityAgreement> findByManufacturerId(Long manufacturerId);

    /**
     * 상태, 유형, 키워드로 품질협정서를 페이징 검색합니다.
     * `manufacturer`(`JOIN FETCH`)와 `qualification`(`LEFT JOIN FETCH`)을 즉시 로딩하며, PostgreSQL 17 `lower(bytea)` 오류 방지를 위해 `CAST(:keyword AS string)`을 적용하고 만료일(`expiryDate`) 오름차순, ID 내림차순으로 정렬합니다.
     *
     * @param status 협정 상태 필터 (null이면 전체)
     * @param type 협정 유형 필터 (null이면 전체)
     * @param keyword 협정번호/제목/제조사명 검색어 (null이면 전체)
     * @param pageable 페이징 정보
     * @return 검색된 품질협정서 페이지
     */
    @Query("SELECT qa FROM QualityAgreement qa " +
           "JOIN FETCH qa.manufacturer m " +
           "LEFT JOIN FETCH qa.qualification sq " +
           "WHERE (:status IS NULL OR qa.agreementStatus = :status) " +
           "  AND (:type IS NULL OR qa.agreementType = :type) " +
           "  AND (CAST(:keyword AS string) IS NULL OR LOWER(qa.agreementNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "       OR LOWER(qa.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "       OR LOWER(m.name) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "ORDER BY qa.expiryDate ASC, qa.id DESC")
    Page<QualityAgreement> searchAgreements(
            @Param("status") AgreementStatus status,
            @Param("type") AgreementType type,
            @Param("keyword") String keyword,
            Pageable pageable);

    /**
     * 협정 상태(`agreementStatus`)별 품질협정서 건수를 그룹 집계합니다.
     *
     * @return `[AgreementStatus, Long]` 형태의 상태별 건수 목록
     */
    @Query("SELECT qa.agreementStatus, COUNT(qa) FROM QualityAgreement qa GROUP BY qa.agreementStatus")
    List<Object[]> countByAgreementStatus();

    /**
     * 특정 협정 상태(`AgreementStatus`)에 해당하는 품질협정서 건수를 집계합니다.
     *
     * @param status 집계할 협정 상태
     * @return 해당 상태의 협정서 건수
     */
    long countByAgreementStatus(AgreementStatus status);

    /**
     * 종료(`TERMINATED`)되지 않은 협정 중 만료일이 기준일 이하인 만료 임박/만료 협정 건수를 집계합니다.
     *
     * @param targetDate 만료 임박 판단 기준일
     * @return 만료 임박 협정서 건수
     */
    @Query("SELECT COUNT(qa) FROM QualityAgreement qa WHERE qa.agreementStatus != 'TERMINATED' AND qa.expiryDate <= :targetDate")
    long countExpiringSoon(@Param("targetDate") LocalDate targetDate);

    /**
     * 활성(`ACTIVE`) 품질협정을 보유한 고유 제조사 수를 집계합니다.
     *
     * @return 활성 협정 체결 제조사 수
     */
    @Query("SELECT COUNT(DISTINCT qa.manufacturer.id) FROM QualityAgreement qa WHERE qa.agreementStatus = 'ACTIVE'")
    long countDistinctActiveManufacturers();

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT agreement_number FROM quality_agreements WHERE agreement_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedAgreementNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
