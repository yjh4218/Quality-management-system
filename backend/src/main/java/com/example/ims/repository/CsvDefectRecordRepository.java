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
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 프로젝트별 보고일시 역순 조회 및 심각도/상태별 결함 건수 집계
 */
@Repository
public interface CsvDefectRecordRepository extends JpaRepository<CsvDefectRecord, Long> {
    /**
     * 결함 번호로 활성(`isDeleted = false`) CSV 결함 기록을 단건 조회합니다.
     *
     * @param defectNumber 결함 번호
     * @return 활성 결함 기록(없으면 빈 Optional)
     */
    Optional<CsvDefectRecord> findByDefectNumberAndIsDeletedFalse(String defectNumber);

    /**
     * 특정 CSV 프로젝트의 활성(`isDeleted = false`) 결함 기록을 보고일시(`reportedAt`) 역순(최신순)으로 조회합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @return 보고일시 역순으로 정렬된 프로젝트별 결함 기록 목록
     */
    List<CsvDefectRecord> findByProjectIdAndIsDeletedFalseOrderByReportedAtDesc(Long projectId);

    /**
     * 전체 활성(`isDeleted = false`) CSV 결함 기록을 보고일시(`reportedAt`) 역순(최신순)으로 조회합니다.
     *
     * @return 보고일시 역순으로 정렬된 전체 결함 기록 목록
     */
    List<CsvDefectRecord> findByIsDeletedFalseOrderByReportedAtDesc();

    /**
     * 특정 프로젝트와 결함 상태 기준으로 활성(`isDeleted = false`) 결함 건수를 집계합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @param status    결함 상태
     * @return 해당 조건의 활성 결함 건수
     */
    long countByProjectIdAndStatusAndIsDeletedFalse(Long projectId, DefectStatus status);

    /**
     * 특정 프로젝트, 심각도, 결함 상태 기준으로 활성(`isDeleted = false`) 결함 건수를 집계합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @param severity  결함 심각도
     * @param status    결함 상태
     * @return 해당 조건의 활성 결함 건수
     */
    long countByProjectIdAndSeverityAndStatusAndIsDeletedFalse(Long projectId, DefectSeverity severity, DefectStatus status);

    /**
     * 전체 프로젝트에서 특정 결함 상태의 활성(`isDeleted = false`) 결함 건수를 집계합니다.
     *
     * @param status 결함 상태
     * @return 해당 상태의 활성 결함 건수
     */
    long countByStatusAndIsDeletedFalse(DefectStatus status);

    /**
     * 활성(`isDeleted = false`) CSV 결함 기록 전체 건수를 집계합니다.
     *
     * @return 활성 결함 기록 건수
     */
    long countByIsDeletedFalse();
}
