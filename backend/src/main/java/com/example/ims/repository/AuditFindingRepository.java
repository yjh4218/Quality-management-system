package com.example.ims.repository;

import com.example.ims.entity.AuditFinding;
import com.example.ims.entity.FindingClassification;
import com.example.ims.entity.FindingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 내부심사 지적사항({@link AuditFinding}) 데이터 접근 및 KPI 집계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditFinding} (`audit_findings`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외 조회, 등급(`CRITICAL`/`MAJOR`)·상태별 조회 및 CAPA 연계 건수 통계
 */
@Repository
public interface AuditFindingRepository extends JpaRepository<AuditFinding, Long> {

    /**
     * 지적사항 번호로 소프트 삭제되지 않은(`isDeleted = false`) 단건을 조회합니다.
     *
     * @param findingNumber 지적사항 번호
     * @return 조회된 {@link AuditFinding} Optional
     */
    Optional<AuditFinding> findByFindingNumberAndIsDeletedFalse(String findingNumber);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 지적사항을 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 미삭제 지적사항 목록 (최신순)
     */
    List<AuditFinding> findByIsDeletedFalseOrderByCreatedAtDesc();

    /**
     * 특정 내부심사에 속하며 소프트 삭제되지 않은(`isDeleted = false`) 지적사항을 ID 오름차순으로 조회합니다.
     *
     * @param internalAuditId 내부심사 ID
     * @return 해당 심사의 미삭제 지적사항 목록 (`id` 오름차순)
     */
    List<AuditFinding> findByInternalAuditIdAndIsDeletedFalseOrderByIdAsc(Long internalAuditId);

    /**
     * 지정된 분류 등급(`FindingClassification`)의 미삭제(`isDeleted = false`) 지적사항 목록을 조회합니다.
     *
     * @param classification 지적사항 분류 등급
     * @return 해당 등급의 미삭제 지적사항 목록
     */
    List<AuditFinding> findByClassificationAndIsDeletedFalse(FindingClassification classification);

    /**
     * 지정된 상태(`FindingStatus`)의 미삭제(`isDeleted = false`) 지적사항 목록을 조회합니다.
     *
     * @param status 지적사항 상태
     * @return 해당 상태의 미삭제 지적사항 목록
     */
    List<AuditFinding> findByStatusAndIsDeletedFalse(FindingStatus status);

    /**
     * 지정된 상태가 아닌 미삭제(`isDeleted = false`) 지적사항 목록을 조회합니다.
     *
     * @param status 제외할 지적사항 상태
     * @return 해당 상태를 제외한 미삭제 지적사항 목록
     */
    List<AuditFinding> findByStatusNotAndIsDeletedFalse(FindingStatus status);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 지적사항 건수를 집계합니다.
     *
     * @return 전체 미삭제 지적사항 건수
     */
    @Query("SELECT COUNT(f) FROM AuditFinding f WHERE f.isDeleted = false")
    long countTotalFindings();

    /**
     * 종료(`CLOSED`)되지 않은 미삭제(`isDeleted = false`) 미결 지적사항 건수를 집계합니다.
     *
     * @return 미결 지적사항 건수
     */
    @Query("SELECT COUNT(f) FROM AuditFinding f WHERE f.isDeleted = false AND f.status != 'CLOSED'")
    long countOpenFindings();

    /**
     * 치명(`CRITICAL`) 또는 중대(`MAJOR`) 등급의 미삭제(`isDeleted = false`) 지적사항 건수를 집계합니다.
     *
     * @return 치명/중대 지적사항 건수
     */
    @Query("SELECT COUNT(f) FROM AuditFinding f WHERE f.isDeleted = false AND f.classification IN ('CRITICAL', 'MAJOR')")
    long countCriticalAndMajorFindings();

    /**
     * 종료(`CLOSED`)되지 않은 치명(`CRITICAL`)·중대(`MAJOR`) 등급의 미삭제(`isDeleted = false`) 지적사항 건수를 집계합니다.
     *
     * @return 미결 치명/중대 지적사항 건수
     */
    @Query("SELECT COUNT(f) FROM AuditFinding f WHERE f.isDeleted = false AND f.classification IN ('CRITICAL', 'MAJOR') AND f.status != 'CLOSED'")
    long countOpenCriticalMajorFindings();

    /**
     * CAPA 번호가 연계된 미삭제(`isDeleted = false`) 지적사항 건수를 집계합니다.
     *
     * @return CAPA 연계 지적사항 건수
     */
    @Query("SELECT COUNT(f) FROM AuditFinding f WHERE f.isDeleted = false AND f.capaNumber IS NOT NULL AND TRIM(f.capaNumber) != ''")
    long countCapaLinkedFindings();
}
