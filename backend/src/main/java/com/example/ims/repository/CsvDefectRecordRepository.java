package com.example.ims.repository;

import com.example.ims.entity.CsvDefectRecord;
import com.example.ims.entity.DefectSeverity;
import com.example.ims.entity.DefectStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] GAMP 5 컴퓨터 시스템 밸리데이션(CSV) 결함 기록({@link CsvDefectRecord}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CsvDefectRecord} (`csv_defect_records`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 프로젝트별 보고일시 역순 조회 및 심각도/상태별 결함 건수 집계
 */
@Repository
public interface CsvDefectRecordRepository extends JpaRepository<CsvDefectRecord, Long> {
    Optional<CsvDefectRecord> findByDefectNumberAndIsDeletedFalse(String defectNumber);
    List<CsvDefectRecord> findByProjectIdAndIsDeletedFalseOrderByReportedAtDesc(Long projectId);
    List<CsvDefectRecord> findByIsDeletedFalseOrderByReportedAtDesc();
    long countByProjectIdAndStatusAndIsDeletedFalse(Long projectId, DefectStatus status);
    long countByProjectIdAndSeverityAndStatusAndIsDeletedFalse(Long projectId, DefectSeverity severity, DefectStatus status);
    long countByStatusAndIsDeletedFalse(DefectStatus status);
    long countByIsDeletedFalse();
}
