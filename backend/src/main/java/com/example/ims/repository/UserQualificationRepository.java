package com.example.ims.repository;

import com.example.ims.entity.QualificationStatus;
import com.example.ims.entity.QualificationType;
import com.example.ims.entity.UserQualification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 사용자 직무자격 및 인증 이력({@link UserQualification}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link UserQualification} (`user_qualifications`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 기본 필터링, 인증일(`certifiedDate`) 내림차순 정렬, 자격유형·상태·부서·키워드(`CAST(:department AS string)` 및 `CAST(:keyword AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피) 검색 및 만료 임박 건수 집계
 */
@Repository
public interface UserQualificationRepository extends JpaRepository<UserQualification, Long> {

    /**
     * 삭제되지 않은(`isDeleted = false`) 사용자 직무자격 정보를 ID로 단건 조회합니다.
     *
     * @param id 직무자격 ID
     * @return 사용자 직무자격 엔티티(Optional)
     */
    Optional<UserQualification> findByIdAndIsDeletedFalse(Long id);

    /**
     * 삭제되지 않은 전체 사용자 직무자격 목록을 인증일(`certifiedDate`) 내림차순으로 조회합니다.
     *
     * @return 인증일 내림차순으로 정렬된 직무자격 목록
     */
    List<UserQualification> findByIsDeletedFalseOrderByCertifiedDateDesc();

    /**
     * 특정 사용자(`username`)의 삭제되지 않은 직무자격 목록을 인증일 내림차순으로 조회합니다.
     *
     * @param username 사용자 계정명
     * @return 해당 사용자의 직무자격 목록
     */
    List<UserQualification> findByUsernameAndIsDeletedFalseOrderByCertifiedDateDesc(String username);

    /**
     * 삭제되지 않은 사용자 직무자격을 자격유형, 자격상태, 부서, 키워드 조건으로 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:department AS string)`, `CAST(:keyword AS string)`을 적용하며 인증일 내림차순으로 정렬합니다.
     *
     * @param type       자격 유형 (선택)
     * @param status     자격 상태 (선택)
     * @param department 부서명 (선택)
     * @param keyword    자격명/직원명/계정명/자격증번호 검색 키워드 (선택)
     * @return 인증일 내림차순으로 정렬된 직무자격 목록
     */
    @Query("SELECT uq FROM UserQualification uq WHERE uq.isDeleted = false " +
           "AND (:type IS NULL OR uq.qualificationType = :type) " +
           "AND (:status IS NULL OR uq.qualificationStatus = :status) " +
           "AND (CAST(:department AS string) IS NULL OR uq.department = :department) " +
           "AND (CAST(:keyword AS string) IS NULL OR LOWER(uq.qualificationName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(uq.employeeName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(uq.username) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(uq.certificateNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "ORDER BY uq.certifiedDate DESC")
    List<UserQualification> searchQualifications(
            @Param("type") QualificationType type,
            @Param("status") QualificationStatus status,
            @Param("department") String department,
            @Param("keyword") String keyword
    );

    /**
     * 삭제되지 않은 전체 사용자 직무자격 건수를 집계합니다.
     *
     * @return 활성 직무자격 총 건수
     */
    long countByIsDeletedFalse();

    /**
     * 삭제되지 않은 사용자 직무자격 중 특정 자격 상태에 해당하는 건수를 집계합니다.
     *
     * @param status 자격 상태
     * @return 해당 상태의 직무자격 건수
     */
    long countByIsDeletedFalseAndQualificationStatus(QualificationStatus status);

    /**
     * 삭제되지 않은 적격(`QUALIFIED`) 직무자격 중 유효기간 만료가 임박한(`today <= expiryDate <= targetDate`) 건수를 집계합니다.
     *
     * @param today      기준일(오늘)
     * @param targetDate 만료 임박 기준 종료일
     * @return 만료 임박 직무자격 건수
     */
    @Query("SELECT COUNT(uq) FROM UserQualification uq WHERE uq.isDeleted = false " +
           "AND uq.qualificationStatus = 'QUALIFIED' " +
           "AND uq.expiryDate IS NOT NULL " +
           "AND uq.expiryDate >= :today AND uq.expiryDate <= :targetDate")
    long countExpiringSoon(@Param("today") LocalDate today, @Param("targetDate") LocalDate targetDate);
}
