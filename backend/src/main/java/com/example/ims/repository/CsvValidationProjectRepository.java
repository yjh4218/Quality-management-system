package com.example.ims.repository;

import com.example.ims.entity.CsvValidationProject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] CSV 밸리데이션 프로젝트({@link CsvValidationProject}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CsvValidationProject} (`csv_validation_projects`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외 프로젝트 코드 조회 및 계획 시작일 역순 조회
 */
@Repository
public interface CsvValidationProjectRepository extends JpaRepository<CsvValidationProject, Long> {
    /**
     * 프로젝트 코드로 활성(`isDeleted = false`) CSV 밸리데이션 프로젝트를 단건 조회합니다.
     *
     * @param projectCode CSV 프로젝트 코드
     * @return 활성 밸리데이션 프로젝트(없으면 빈 Optional)
     */
    Optional<CsvValidationProject> findByProjectCodeAndIsDeletedFalse(String projectCode);

    /**
     * 전체 활성(`isDeleted = false`) CSV 밸리데이션 프로젝트를 계획 시작일(`plannedStartDate`) 역순(최신순)으로 조회합니다.
     *
     * @return 계획 시작일 역순으로 정렬된 밸리데이션 프로젝트 목록
     */
    List<CsvValidationProject> findByIsDeletedFalseOrderByPlannedStartDateDesc();

    /**
     * 활성(`isDeleted = false`) CSV 밸리데이션 프로젝트 전체 건수를 집계합니다.
     *
     * @return 활성 밸리데이션 프로젝트 건수
     */
    long countByIsDeletedFalse();
}
