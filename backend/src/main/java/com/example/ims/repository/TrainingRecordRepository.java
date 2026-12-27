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
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 기본 필터링, 과정/사용자별 이수 이력 교육일(`trainingDate`) 내림차순 조회, 다중 조건 검색(`CAST(:department AS string)` 및 `CAST(:keyword AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피) 및 만료/만료임박 건수 집계
 */
@Repository
public interface TrainingRecordRepository extends JpaRepository<TrainingRecord, Long> {

    /**
     * 삭제되지 않은(`isDeleted = false`) 교육훈련 이수 기록을 ID로 단건 조회합니다.
     *
     * @param id 이수 기록 ID
     * @return 교육훈련 이수 기록 엔티티(Optional)
     */
    Optional<TrainingRecord> findByIdAndIsDeletedFalse(Long id);

    /**
     * 삭제되지 않은 교육훈련 이수 기록을 기록 번호(`recordNo`)로 단건 조회합니다.
     *
     * @param recordNo 교육 이수 기록 번호
     * @return 교육훈련 이수 기록 엔티티(Optional)
     */
    Optional<TrainingRecord> findByRecordNoAndIsDeletedFalse(String recordNo);

    /**
     * 삭제되지 않은 교육훈련 이수 기록 중 동일한 기록 번호가 존재하는지 확인합니다.
     *
     * @param recordNo 교육 이수 기록 번호
     * @return 존재하면 true, 아니면 false
     */
    boolean existsByRecordNoAndIsDeletedFalse(String recordNo);

    /**
     * 삭제되지 않은 전체 교육훈련 이수 기록을 교육일(`trainingDate`) 내림차순으로 조회합니다.
     *
     * @return 최신순으로 정렬된 교육훈련 이수 기록 목록
     */
    List<TrainingRecord> findByIsDeletedFalseOrderByTrainingDateDesc();

    /**
     * 특정 교육과정(`courseId`)에 속한 삭제되지 않은 이수 기록을 교육일 내림차순으로 조회합니다.
     *
     * @param courseId 교육과정 ID
     * @return 해당 과정의 이수 기록 목록
     */
    List<TrainingRecord> findByCourseIdAndIsDeletedFalseOrderByTrainingDateDesc(Long courseId);

    /**
     * 특정 사용자(`username`)의 삭제되지 않은 교육훈련 이수 기록을 교육일 내림차순으로 조회합니다.
     *
     * @param username 사용자 계정명
     * @return 해당 사용자의 이수 기록 목록
     */
    List<TrainingRecord> findByUsernameAndIsDeletedFalseOrderByTrainingDateDesc(String username);

    /**
     * 삭제되지 않은 교육훈련 이수 기록을 과정, 카테고리, 이수상태, 효과성평가, 부서, 키워드 조건으로 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:department AS string)`, `CAST(:keyword AS string)`을 적용하며 교육일 내림차순으로 정렬합니다.
     *
     * @param courseId         교육과정 ID (선택)
     * @param category         교육 카테고리 (선택)
     * @param completionStatus 이수 상태 (선택)
     * @param effectiveness    효과성 평가 결과 (선택)
     * @param department       부서명 (선택)
     * @param keyword          기록번호/과정명/교육생명/계정명 검색 키워드 (선택)
     * @return 교육일 내림차순으로 정렬된 이수 기록 목록
     */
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

    /**
     * 삭제되지 않은 전체 교육훈련 이수 기록 건수를 집계합니다.
     *
     * @return 활성 이수 기록 총 건수
     */
    long countByIsDeletedFalse();

    /**
     * 삭제되지 않은 교육훈련 이수 기록 중 특정 이수 상태에 해당하는 건수를 집계합니다.
     *
     * @param status 이수 상태
     * @return 해당 상태의 이수 기록 건수
     */
    long countByIsDeletedFalseAndCompletionStatus(TrainingCompletionStatus status);

    /**
     * 삭제되지 않은 이수 완료(`COMPLETED`) 기록 중 유효기간 만료가 임박한(`today <= expiryDate <= targetDate`) 건수를 집계합니다.
     *
     * @param today      기준일(오늘)
     * @param targetDate 만료 임박 기준 종료일(예: 오늘+30일)
     * @return 만료 임박 이수 기록 건수
     */
    @Query("SELECT COUNT(tr) FROM TrainingRecord tr WHERE tr.isDeleted = false " +
           "AND tr.completionStatus = 'COMPLETED' " +
           "AND tr.expiryDate IS NOT NULL " +
           "AND tr.expiryDate >= :today AND tr.expiryDate <= :targetDate")
    long countExpiringSoon(@Param("today") LocalDate today, @Param("targetDate") LocalDate targetDate);

    /**
     * 삭제되지 않은 교육훈련 이수 기록 중 이미 유효기간이 만료된(`expiryDate < today`) 건수를 집계합니다.
     *
     * @param today 기준일(오늘)
     * @return 기한 만료 이수 기록 건수
     */
    @Query("SELECT COUNT(tr) FROM TrainingRecord tr WHERE tr.isDeleted = false " +
           "AND tr.expiryDate IS NOT NULL AND tr.expiryDate < :today")
    long countExpired(@Param("today") LocalDate today);

    /**
     * 특정 사용자와 교육과정 코드에 대한 가장 최근(`trainingDate` 내림차순 1건) 삭제되지 않은 이수 기록을 조회합니다.
     *
     * @param username   사용자 계정명
     * @param courseCode 교육과정 코드
     * @return 최신 교육훈련 이수 기록(Optional)
     */
    Optional<TrainingRecord> findFirstByUsernameAndCourseCodeAndIsDeletedFalseOrderByTrainingDateDesc(String username, String courseCode);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT record_no FROM training_records WHERE record_no LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedRecordNos(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
