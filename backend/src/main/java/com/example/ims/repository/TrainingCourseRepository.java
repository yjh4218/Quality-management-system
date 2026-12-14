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
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 과정 코드 조회, 카테고리·제품군·상태·키워드(`CAST(:keyword AS string)` 적용) 검색
 */
@Repository
public interface TrainingCourseRepository extends JpaRepository<TrainingCourse, Long> {

    Optional<TrainingCourse> findByIdAndIsDeletedFalse(Long id);

    Optional<TrainingCourse> findByCourseCodeAndIsDeletedFalse(String courseCode);

    boolean existsByCourseCodeAndIsDeletedFalse(String courseCode);

    List<TrainingCourse> findByIsDeletedFalseOrderByCreatedAtDesc();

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

    long countByIsDeletedFalse();

    long countByIsDeletedFalseAndIsRequiredTrue();

    long countByIsDeletedFalseAndStatus(String status);
}
