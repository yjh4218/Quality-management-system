package com.example.ims.repository;

import com.example.ims.entity.ChangeCategory;
import com.example.ims.entity.ChangeRequest;
import com.example.ims.entity.ChangeStatus;
import com.example.ims.entity.ChangeUrgency;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 변경관리 요청서({@link ChangeRequest}) 데이터 접근 및 통계 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChangeRequest} (`change_requests`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 키워드(`CAST(:keyword AS string)`으로 PostgreSQL `lower(bytea)` 회피)·카테고리·긴급도·상태·기간별 페이징 검색 및 분류/상태별 통계
 */
@Repository
public interface ChangeRequestRepository extends JpaRepository<ChangeRequest, Long>, JpaSpecificationExecutor<ChangeRequest> {

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 변경요청을 ID로 단건 조회합니다.
     *
     * @param id 변경요청 식별자
     * @return 활성 변경요청(없으면 빈 Optional)
     */
    Optional<ChangeRequest> findByIdAndIsDeletedFalse(Long id);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 변경요청을 변경번호로 단건 조회합니다.
     *
     * @param changeNumber 변경관리 번호
     * @return 활성 변경요청(없으면 빈 Optional)
     */
    Optional<ChangeRequest> findByChangeNumberAndIsDeletedFalse(String changeNumber);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 동일 변경번호의 존재 여부를 확인합니다.
     *
     * @param changeNumber 변경관리 번호
     * @return 존재 여부
     */
    boolean existsByChangeNumberAndIsDeletedFalse(String changeNumber);

    /**
     * 키워드, 카테고리, 긴급도, 상태 조건으로 활성(`isDeleted = false`) 변경요청을 ID 역순(최신순) 페이징 검색합니다.
     * PostgreSQL 17의 {@code lower(bytea)} 오류를 회피하기 위해 {@code CAST(:keyword AS string)}을 사용합니다.
     *
     * @param keyword  변경번호·제목·발의자·부서·대상 품목명 부분일치 키워드 (null 허용)
     * @param category 변경 카테고리 (null 허용)
     * @param urgency  긴급도 (null 허용)
     * @param status   진행 상태 (null 허용)
     * @param pageable 페이징 정보
     * @return 조건에 일치하는 활성 변경요청 페이지
     */
    @Query("SELECT cr FROM ChangeRequest cr WHERE cr.isDeleted = false " +
           "AND (CAST(:keyword AS string) IS NULL OR LOWER(cr.changeNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.initiatorName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.department) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.targetItemName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "AND (:category IS NULL OR cr.category = :category) " +
           "AND (:urgency IS NULL OR cr.urgency = :urgency) " +
           "AND (:status IS NULL OR cr.status = :status) " +
           "ORDER BY cr.id DESC")
    Page<ChangeRequest> searchChangeRequests(
            @Param("keyword") String keyword,
            @Param("category") ChangeCategory category,
            @Param("urgency") ChangeUrgency urgency,
            @Param("status") ChangeStatus status,
            Pageable pageable);

    /**
     * 키워드, 카테고리, 긴급도, 상태 및 요청일/생성일 기간 조건으로 활성(`isDeleted = false`) 변경요청을 ID 역순(최신순) 페이징 검색합니다.
     * PostgreSQL 17의 {@code lower(bytea)} 오류를 회피하기 위해 {@code CAST(:keyword AS string)}을 사용하며,
     * {@code requestDate}가 없는 경우 {@code createdAt} 범위로 대체 필터링합니다.
     *
     * @param keyword   변경번호·제목·발의자·부서·대상 품목명 부분일치 키워드 (null 허용)
     * @param category  변경 카테고리 (null 허용)
     * @param urgency   긴급도 (null 허용)
     * @param status    진행 상태 (null 허용)
     * @param startDate 요청일 조회 시작일
     * @param endDate   요청일 조회 종료일
     * @param startDt   생성일시 대체 조회 시작일시
     * @param endDt     생성일시 대체 조회 종료일시
     * @param pageable  페이징 정보
     * @return 기간 및 필터 조건에 일치하는 활성 변경요청 페이지
     */
    @Query("SELECT cr FROM ChangeRequest cr WHERE cr.isDeleted = false " +
           "AND (CAST(:keyword AS string) IS NULL OR LOWER(cr.changeNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.initiatorName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.department) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) " +
           "     OR LOWER(cr.targetItemName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
           "AND (:category IS NULL OR cr.category = :category) " +
           "AND (:urgency IS NULL OR cr.urgency = :urgency) " +
           "AND (:status IS NULL OR cr.status = :status) " +
           "AND ((cr.requestDate IS NOT NULL AND cr.requestDate BETWEEN :startDate AND :endDate) OR " +
           "     (cr.requestDate IS NULL AND cr.createdAt BETWEEN :startDt AND :endDt)) " +
           "ORDER BY cr.id DESC")
    Page<ChangeRequest> searchChangeRequestsInRange(
            @Param("keyword") String keyword,
            @Param("category") ChangeCategory category,
            @Param("urgency") ChangeUrgency urgency,
            @Param("status") ChangeStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("startDt") LocalDateTime startDt,
            @Param("endDt") LocalDateTime endDt,
            Pageable pageable);

    /**
     * 활성(`isDeleted = false`) 변경요청 전체 건수를 집계합니다.
     *
     * @return 활성 변경요청 건수
     */
    long countByIsDeletedFalse();

    /**
     * 특정 상태의 활성(`isDeleted = false`) 변경요청 건수를 집계합니다.
     *
     * @param status 변경 상태
     * @return 해당 상태의 활성 변경요청 건수
     */
    long countByStatusAndIsDeletedFalse(ChangeStatus status);

    /**
     * 지정된 상태 목록에 포함되는 활성(`isDeleted = false`) 변경요청 건수를 집계합니다.
     *
     * @param statuses 변경 상태 목록
     * @return 해당 상태들에 속한 활성 변경요청 건수
     */
    long countByStatusInAndIsDeletedFalse(List<ChangeStatus> statuses);

    /**
     * 활성(`isDeleted = false`) 변경요청을 카테고리별로 그룹화하여 건수를 집계합니다.
     *
     * @return {@code [ChangeCategory, Long]} 형태의 카테고리별 건수 목록
     */
    @Query("SELECT cr.category, COUNT(cr) FROM ChangeRequest cr WHERE cr.isDeleted = false GROUP BY cr.category")
    List<Object[]> countByCategory();

    /**
     * 활성(`isDeleted = false`) 변경요청을 상태별로 그룹화하여 건수를 집계합니다.
     *
     * @return {@code [ChangeStatus, Long]} 형태의 상태별 건수 목록
     */
    @Query("SELECT cr.status, COUNT(cr) FROM ChangeRequest cr WHERE cr.isDeleted = false GROUP BY cr.status")
    List<Object[]> countByStatus();

    /**
     * 활성(`isDeleted = false`) 변경요청을 긴급도별로 그룹화하여 건수를 집계합니다.
     *
     * @return {@code [ChangeUrgency, Long]} 형태의 긴급도별 건수 목록
     */
    @Query("SELECT cr.urgency, COUNT(cr) FROM ChangeRequest cr WHERE cr.isDeleted = false GROUP BY cr.urgency")
    List<Object[]> countByUrgency();

    /**
     * 종결(`CLOSED`) 상태이면서 효과성 평가가 유효(`EFFECTIVE`)한 활성(`isDeleted = false`) 변경요청 건수를 집계합니다.
     *
     * @return 효과적으로 종결된 변경요청 건수
     */
    @Query("SELECT COUNT(cr) FROM ChangeRequest cr WHERE cr.isDeleted = false AND cr.status = 'CLOSED' AND cr.effectivenessStatus = 'EFFECTIVE'")
    long countEffectiveClosedChanges();

    /**
     * 종결(`CLOSED`) 상태인 활성(`isDeleted = false`) 변경요청 전체 건수를 집계합니다.
     *
     * @return 종결된 변경요청 건수
     */
    @Query("SELECT COUNT(cr) FROM ChangeRequest cr WHERE cr.isDeleted = false AND cr.status = 'CLOSED'")
    long countTotalClosedChanges();

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT change_number FROM change_requests WHERE change_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedChangeNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
