package com.example.ims.repository;

import com.example.ims.entity.ProductFamily;
import com.example.ims.entity.TrainingCategory;
import com.example.ims.entity.TrainingCourse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 품질 교육훈련 과정({@link TrainingCourse}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link TrainingCourse} (`training_courses`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 기본 필터링, 과정 코드 조회, 카테고리·제품군·상태·키워드(`CAST(:keyword AS string)`으로 PostgreSQL 17 `lower(bytea)` 회피) 검색 및 생성일 내림차순 정렬
 */
@Repository
public interface TrainingCourseRepository extends JpaRepository<TrainingCourse, Long> {

    /**
     * 삭제되지 않은(`isDeleted = false`) 교육훈련 과정을 ID로 단건 조회합니다.
     *
     * @param id 교육과정 ID
     * @return 교육훈련 과정 엔티티(Optional)
     */
    Optional<TrainingCourse> findByIdAndIsDeletedFalse(Long id);

    /**
     * 삭제되지 않은 교육훈련 과정을 과정 코드(`courseCode`)로 단건 조회합니다.
     *
     * @param courseCode 교육과정 코드
     * @return 교육훈련 과정 엔티티(Optional)
     */
    Optional<TrainingCourse> findByCourseCodeAndIsDeletedFalse(String courseCode);

    /**
     * 삭제되지 않은 교육훈련 과정 중 동일한 과정 코드가 존재하는지 확인합니다.
     *
     * @param courseCode 교육과정 코드
     * @return 존재하면 true, 아니면 false
     */
    boolean existsByCourseCodeAndIsDeletedFalse(String courseCode);

    /**
     * 삭제되지 않은 모든 교육훈련 과정 목록을 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 최신순으로 정렬된 교육훈련 과정 목록
     */
    List<TrainingCourse> findByIsDeletedFalseOrderByCreatedAtDesc();

    /**
     * 삭제되지 않은 교육훈련 과정을 카테고리, 대상 제품군, 상태, 키워드 조건으로 검색합니다.
     * PostgreSQL 17 `lower(bytea)` 오류 회피를 위해 `CAST(:keyword AS string)`을 적용하며 생성일시 내림차순으로 정렬합니다.
     *
     * @param category     교육 카테고리 (선택)
     * @param targetFamily 대상 제품군 (선택)
     * @param status       과정 상태 (선택)
     * @param keyword      과정명/과정코드/교육대상 검색 키워드 (선택)
     * @return 생성일시 내림차순으로 정렬된 교육훈련 과정 목록
     */
    @Query("SELECT tc FROM TrainingCourse tc WHERE tc.isDeleted = false " +
           "AND (:category IS NULL OR tc.category = :category) " +
           "AND (:targetFamily IS NULL OR tc.targetFamily = :targetFamily) " +
           "AND (:status IS NULL OR tc.status = :status) " +
           "AND (CAST(:keyword AS string) IS NULL OR LOWER(tc.courseName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(tc.courseCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(tc.targetAudience) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "ORDER BY tc.createdAt DESC")
    List<TrainingCourse> searchCourses(
            @Param("category") TrainingCategory category,
            @Param("targetFamily") ProductFamily targetFamily,
            @Param("status") String status,
            @Param("keyword") String keyword
    );

    /**
     * 삭제되지 않은 전체 교육훈련 과정 수를 집계합니다.
     *
     * @return 활성 교육훈련 과정 총 건수
     */
    long countByIsDeletedFalse();

    /**
     * 삭제되지 않은 필수(`isRequired = true`) 교육훈련 과정 수를 집계합니다.
     *
     * @return 필수 교육훈련 과정 건수
     */
    long countByIsDeletedFalseAndIsRequiredTrue();

    /**
     * 삭제되지 않은 교육훈련 과정 중 특정 상태에 해당하는 건수를 집계합니다.
     *
     * @param status 과정 상태
     * @return 해당 상태의 교육훈련 과정 건수
     */
    long countByIsDeletedFalseAndStatus(String status);
}
