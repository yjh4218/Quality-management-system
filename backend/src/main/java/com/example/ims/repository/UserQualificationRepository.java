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
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 자격유형·상태·부서·키워드(`CAST(:keyword AS string)` 적용) 검색 및 만료 임박 건수 집계
 */
@Repository
public interface UserQualificationRepository extends JpaRepository<UserQualification, Long> {

    Optional<UserQualification> findByIdAndIsDeletedFalse(Long id);

    List<UserQualification> findByIsDeletedFalseOrderByCertifiedDateDesc();

    List<UserQualification> findByUsernameAndIsDeletedFalseOrderByCertifiedDateDesc(String username);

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

    long countByIsDeletedFalse();

    long countByIsDeletedFalseAndQualificationStatus(QualificationStatus status);

    @Query("SELECT COUNT(uq) FROM UserQualification uq WHERE uq.isDeleted = false " +
           "AND uq.qualificationStatus = 'QUALIFIED' " +
           "AND uq.expiryDate IS NOT NULL " +
           "AND uq.expiryDate >= :today AND uq.expiryDate <= :targetDate")
    long countExpiringSoon(@Param("today") LocalDate today, @Param("targetDate") LocalDate targetDate);
}
