package com.example.ims.repository;

import com.example.ims.entity.CsvValidationProject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] CSV 밸리데이션 프로젝트({@link CsvValidationProject}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CsvValidationProject} (`csv_validation_projects`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외 프로젝트 코드 조회 및 계획 시작일 역순 조회
 */
@Repository
public interface CsvValidationProjectRepository extends JpaRepository<CsvValidationProject, Long> {
    Optional<CsvValidationProject> findByProjectCodeAndIsDeletedFalse(String projectCode);
    List<CsvValidationProject> findByIsDeletedFalseOrderByPlannedStartDateDesc();
    long countByIsDeletedFalse();
}
