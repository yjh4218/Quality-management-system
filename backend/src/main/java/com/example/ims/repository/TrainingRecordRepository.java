package com.example.ims.repository;

import com.example.ims.entity.EffectivenessEvaluation;
import com.example.ims.entity.TrainingCategory;
import com.example.ims.entity.TrainingCompletionStatus;
import com.example.ims.entity.TrainingRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 임직원 교육훈련 이수 기록({@link TrainingRecord}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link TrainingRecord} (`training_records`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 과정/사용자별 이수 이력, 다중 조건 검색(`CAST(:keyword AS string)` 적용) 및 만료/만료임박 집계
 */
@Repository
public interface TrainingRecordRepository extends JpaRepository<TrainingRecord, Long> {

    Optional<TrainingRecord> findByIdAndIsDeletedFalse(Long id);

    Optional<TrainingRecord> findByRecordNoAndIsDeletedFalse(String recordNo);

    boolean existsByRecordNoAndIsDeletedFalse(String recordNo);

    List<TrainingRecord> findByIsDeletedFalseOrderByTrainingDateDesc();

    List<TrainingRecord> findByCourseIdAndIsDeletedFalseOrderByTrainingDateDesc(Long courseId);

    List<TrainingRecord> findByUsernameAndIsDeletedFalseOrderByTrainingDateDesc(String username);

    @Query("SELECT tr FROM TrainingRecord tr WHERE tr.isDeleted = false " +
           "AND (:courseId IS NULL OR tr.courseId = :courseId) " +
           "AND (:category IS NULL OR tr.category = :category) " +
           "AND (:completionStatus IS NULL OR tr.completionStatus = :completionStatus) " +
           "AND (:effectiveness IS NULL OR tr.effectivenessEvaluation = :effectiveness) " +
           "AND (CAST(:department AS string) IS NULL OR tr.department = :department) " +
           "AND (CAST(:keyword AS string) IS NULL OR LOWER(tr.recordNo) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(tr.courseName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(tr.traineeName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(tr.username) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "ORDER BY tr.trainingDate DESC")
    List<TrainingRecord> searchRecords(
            @Param("courseId") Long courseId,
            @Param("category") TrainingCategory category,
            @Param("completionStatus") TrainingCompletionStatus completionStatus,
            @Param("effectiveness") EffectivenessEvaluation effectiveness,
            @Param("department") String department,
            @Param("keyword") String keyword
    );

    long countByIsDeletedFalse();

    long countByIsDeletedFalseAndCompletionStatus(TrainingCompletionStatus status);

    /** 만료 임박(30일 이내) 레코드 조회 */
    @Query("SELECT COUNT(tr) FROM TrainingRecord tr WHERE tr.isDeleted = false " +
           "AND tr.completionStatus = 'COMPLETED' " +
           "AND tr.expiryDate IS NOT NULL " +
           "AND tr.expiryDate >= :today AND tr.expiryDate <= :targetDate")
    long countExpiringSoon(@Param("today") LocalDate today, @Param("targetDate") LocalDate targetDate);

    /** 이미 기한 만료된 레코드 조회 */
    @Query("SELECT COUNT(tr) FROM TrainingRecord tr WHERE tr.isDeleted = false " +
           "AND tr.expiryDate IS NOT NULL AND tr.expiryDate < :today")
    long countExpired(@Param("today") LocalDate today);

    /** 특정 사용자 및 과정의 최신 이수 기록 */
    Optional<TrainingRecord> findFirstByUsernameAndCourseCodeAndIsDeletedFalseOrderByTrainingDateDesc(String username, String courseCode);
}
