package com.example.ims.repository;

import com.example.ims.entity.AuditStatus;
import com.example.ims.entity.AuditType;
import com.example.ims.entity.InternalAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 내부심사(Internal Audit, {@link InternalAudit}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link InternalAudit} (`internal_audits`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 심사번호·상태·유형·피심사부서별 조회 및 기간별 계획/완료 건수 집계
 */
@Repository
public interface InternalAuditRepository extends JpaRepository<InternalAudit, Long> {

    /**
     * 심사 번호로 삭제되지 않은 내부심사 정보를 단건 조회합니다.
     *
     * @param auditNumber 내부심사 번호
     * @return 내부심사 정보 (Optional)
     */
    Optional<InternalAudit> findByAuditNumberAndIsDeletedFalse(String auditNumber);

    /**
     * 삭제되지 않은 전체 내부심사 목록을 계획 시작일 최신순으로 조회합니다.
     *
     * @return 계획 시작일 내림차순 내부심사 목록
     */
    List<InternalAudit> findByIsDeletedFalseOrderByPlannedStartDateDesc();

    /**
     * 삭제되지 않은 내부심사 중 지정된 심사 상태에 해당하는 목록을 조회합니다.
     *
     * @param status 내부심사 상태
     * @return 해당 상태의 내부심사 목록
     */
    List<InternalAudit> findByStatusAndIsDeletedFalse(AuditStatus status);

    /**
     * 삭제되지 않은 내부심사 중 지정된 심사 유형에 해당하는 목록을 조회합니다.
     *
     * @param auditType 내부심사 유형
     * @return 해당 유형의 내부심사 목록
     */
    List<InternalAudit> findByAuditTypeAndIsDeletedFalse(AuditType auditType);

    /**
     * 삭제되지 않은 내부심사 중 특정 피심사 부서에 해당하는 목록을 조회합니다.
     *
     * @param auditeeDepartment 피심사 부서명
     * @return 해당 부서의 내부심사 목록
     */
    List<InternalAudit> findByAuditeeDepartmentAndIsDeletedFalse(String auditeeDepartment);

    /**
     * 삭제되지 않은 전체 활성 내부심사 건수를 집계합니다.
     *
     * @return 활성 내부심사 건수
     */
    @Query("SELECT COUNT(a) FROM InternalAudit a WHERE a.isDeleted = false")
    long countActiveAudits();

    /**
     * 삭제되지 않은 내부심사 중 특정 상태에 해당하는 건수를 집계합니다.
     *
     * @param status 내부심사 상태
     * @return 해당 상태의 내부심사 건수
     */
    @Query("SELECT COUNT(a) FROM InternalAudit a WHERE a.isDeleted = false AND a.status = :status")
    long countByStatus(AuditStatus status);

    /**
     * 지정된 기간 내에 계획 시작일이 포함된 활성 내부심사 건수를 집계합니다.
     *
     * @param start 조회 시작일
     * @param end 조회 종료일
     * @return 기간 내 계획된 내부심사 건수
     */
    @Query("SELECT COUNT(a) FROM InternalAudit a WHERE a.isDeleted = false AND a.plannedStartDate BETWEEN :start AND :end")
    long countPlannedAuditsBetween(LocalDate start, LocalDate end);

    /**
     * 지정된 기간 내에 실제 종료일이 포함되고 종결(`CLOSED`)된 활성 내부심사 건수를 집계합니다.
     *
     * @param start 조회 시작일
     * @param end 조회 종료일
     * @return 기간 내 완료된 내부심사 건수
     */
    @Query("SELECT COUNT(a) FROM InternalAudit a WHERE a.isDeleted = false AND a.status = 'CLOSED' AND a.actualEndDate BETWEEN :start AND :end")
    long countCompletedAuditsBetween(LocalDate start, LocalDate end);
}
