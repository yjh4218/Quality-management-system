package com.example.ims.repository;

import com.example.ims.entity.ManufacturerAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;

/**
 * [기능 정의] 제조사 정기/수시 감리 평가({@link ManufacturerAudit}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ManufacturerAudit} (`manufacturer_audits`)
 * [주요 조회 정책] `LEFT JOIN FETCH` 기반 기간(`CAST(:startDate AS localdate)`)·제조사·등급 검색, `@SQLRestriction` 우회 휴지통 조회/복구, 등급별 통계 집계
 */
public interface ManufacturerAuditRepository extends JpaRepository<ManufacturerAudit, Long> {
    
    // 제조사·템플릿 LEFT JOIN FETCH 및 PostgreSQL 날짜 파라미터 타입 명시(CAST AS localdate)
    /**
     * 감리 기간, 제조사명, 제조사/식별 코드, 등급 조건으로 제조사 감리 평가를 검색합니다.
     * <p>`manufacturer` 및 `template` 연관 엔티티를 `LEFT JOIN FETCH`로 함께 조회하며,
     * 감리일 내림차순, 제조사 코드 오름차순, 제조사명 오름차순으로 정렬합니다.</p>
     *
     * @param startDate 검색 시작 감리일(null 허용)
     * @param endDate 검색 종료 감리일(null 허용)
     * @param manufacturerName 제조사명 부분 일치 검색어(null/빈 문자열 허용)
     * @param manufacturerCode 제조사 코드 또는 식별 코드 부분 일치 검색어(null/빈 문자열 허용)
     * @param grade 감리 등급(null/빈 문자열 허용)
     * @return 정렬된 제조사 감리 평가 목록
     */
    @Query("SELECT DISTINCT ma FROM ManufacturerAudit ma " +
           "LEFT JOIN FETCH ma.manufacturer m " +
           "LEFT JOIN FETCH ma.template t " +
           "WHERE (CAST(:startDate AS localdate) IS NULL OR ma.auditDate >= :startDate) " +
           "AND (CAST(:endDate AS localdate) IS NULL OR ma.auditDate <= :endDate) " +
           "AND (:manufacturerName IS NULL OR :manufacturerName = '' OR m.name LIKE %:manufacturerName%) " +
           "AND (:manufacturerCode IS NULL OR :manufacturerCode = '' OR m.manufacturerCode LIKE %:manufacturerCode% OR m.identificationCode LIKE %:manufacturerCode%) " +
           "AND (:grade IS NULL OR :grade = '' OR ma.grade = :grade) " +
           "ORDER BY ma.auditDate DESC, m.manufacturerCode ASC, m.name ASC")
    List<ManufacturerAudit> searchAudits(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("manufacturerName") String manufacturerName,
            @Param("manufacturerCode") String manufacturerCode,
            @Param("grade") String grade);

    // [휴지통] 삭제된 항목 조회 (Native Query로 @SQLRestriction 우회)
    /**
     * 소프트 삭제(`is_deleted = true`)된 감리 평가 항목을 수정일시 역순으로 조회합니다.
     * <p>엔티티의 `@SQLRestriction`을 우회하기 위해 Native Query를 사용합니다.</p>
     *
     * @return 삭제된 감리 평가 목록
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM manufacturer_audits WHERE is_deleted = true ORDER BY updated_at DESC", nativeQuery = true)
    List<ManufacturerAudit> findDeletedAudits();

    /**
     * 소프트 삭제된 감리 평가 항목을 복구(`is_deleted = false`)합니다.
     *
     * @param id 복구할 감리 평가 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE manufacturer_audits SET is_deleted = false WHERE id = :id", nativeQuery = true)
    void restoreAudit(Long id);

    /**
     * 특정 제조사 ID에 해당하는 감리 평가 목록을 조회합니다.
     *
     * @param manufacturerId 제조사 ID
     * @return 해당 제조사의 감리 평가 목록
     */
    List<ManufacturerAudit> findByManufacturerId(Long manufacturerId);

    /**
     * 제조사명 필터 조건(선택)을 적용하여 감리 등급별 건수 통계를 집계합니다.
     * <p>`ma.manufacturer`를 `LEFT JOIN`하여 제조사명 조건을 평가하며, 등급이 비어있지 않은 데이터만 `GROUP BY`합니다.</p>
     *
     * @param manufacturerName 제조사명 부분 일치 검색어(null/빈 문자열 허용)
     * @return `[등급, 건수]` 배열 목록
     */
    @Query("SELECT ma.grade, COUNT(ma) FROM ManufacturerAudit ma " +
           "LEFT JOIN ma.manufacturer m " +
           "WHERE (:manufacturerName IS NULL OR :manufacturerName = '' OR m.name LIKE %:manufacturerName%) " +
           "AND ma.grade IS NOT NULL AND ma.grade != '' " +
           "GROUP BY ma.grade")
    List<Object[]> countByGradeGrouped(@Param("manufacturerName") String manufacturerName);
}
