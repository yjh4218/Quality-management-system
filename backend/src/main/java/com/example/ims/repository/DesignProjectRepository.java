package com.example.ims.repository;

import com.example.ims.entity.DesignPhase;
import com.example.ims.entity.DesignProject;
import com.example.ims.entity.DesignProjectStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 의료기기 설계개발 프로젝트(DHF, {@link DesignProject}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DesignProject} (`design_projects`)
 * [주요 조회 정책] 프로젝트·DHF 번호 조회, 다중 조건 페이징 검색(`CAST(:keyword AS string)` 적용), 단계·상태별 통계 집계
 */
@Repository
public interface DesignProjectRepository extends JpaRepository<DesignProject, Long> {

    /**
     * 프로젝트 코드로 설계개발 프로젝트를 단건 조회합니다.
     *
     * @param projectCode 프로젝트 코드
     * @return 설계개발 프로젝트 (Optional)
     */
    Optional<DesignProject> findByProjectCode(String projectCode);

    /**
     * 동일한 프로젝트 코드가 이미 등록되어 있는지 확인합니다.
     *
     * @param projectCode 프로젝트 코드
     * @return 존재 시 true, 없으면 false
     */
    boolean existsByProjectCode(String projectCode);

    /**
     * DHF(설계이력파일) 번호로 설계개발 프로젝트를 단건 조회합니다.
     *
     * @param dhfNumber DHF 번호
     * @return 설계개발 프로젝트 (Optional)
     */
    Optional<DesignProject> findByDhfNumber(String dhfNumber);

    /**
     * 동일한 DHF 번호가 이미 등록되어 있는지 확인합니다.
     *
     * @param dhfNumber DHF 번호
     * @return 존재 시 true, 없으면 false
     */
    boolean existsByDhfNumber(String dhfNumber);

    /**
     * 키워드(코드, 프로젝트명, 대상기기, DHF 번호, 리더), 설계 단계, 프로젝트 상태, DHF 상태로 프로젝트를 페이징 검색합니다.
     *
     * @param keyword 검색 키워드
     * @param phase 설계 단계 필터
     * @param status 프로젝트 상태 필터
     * @param dhfStatus DHF 상태 필터
     * @param pageable 페이징 정보
     * @return 검색 조건에 일치하는 설계개발 프로젝트 페이지
     */
    @Query("SELECT p FROM DesignProject p WHERE " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           "LOWER(p.projectCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(p.projectName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(p.targetDeviceName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(p.dhfNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(p.projectLeader) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:phase IS NULL OR p.currentPhase = :phase) AND " +
           "(:status IS NULL OR p.status = :status) AND " +
           "(:dhfStatus IS NULL OR :dhfStatus = '' OR p.dhfStatus = :dhfStatus) " +
           "ORDER BY p.startDate DESC, p.id DESC")
    Page<DesignProject> searchProjects(@Param("keyword") String keyword,
                                       @Param("phase") DesignPhase phase,
                                       @Param("status") DesignProjectStatus status,
                                       @Param("dhfStatus") String dhfStatus,
                                       Pageable pageable);

    /**
     * 지정된 프로젝트 상태에 해당하는 설계개발 프로젝트 건수를 집계합니다.
     *
     * @param status 프로젝트 상태
     * @return 해당 상태의 프로젝트 건수
     */
    long countByStatus(DesignProjectStatus status);

    /**
     * 지정된 DHF 상태에 해당하는 설계개발 프로젝트 건수를 집계합니다.
     *
     * @param dhfStatus DHF 상태
     * @return 해당 DHF 상태의 프로젝트 건수
     */
    long countByDhfStatus(String dhfStatus);

    /**
     * 전체 프로젝트의 현재 설계 단계별 건수를 그룹화하여 집계합니다.
     *
     * @return [설계 단계, 건수] 배열 목록
     */
    @Query("SELECT p.currentPhase, COUNT(p) FROM DesignProject p GROUP BY p.currentPhase")
    List<Object[]> countByPhaseGroup();

    /**
     * 전체 프로젝트의 상태별 건수를 그룹화하여 집계합니다.
     *
     * @return [프로젝트 상태, 건수] 배열 목록
     */
    @Query("SELECT p.status, COUNT(p) FROM DesignProject p GROUP BY p.status")
    List<Object[]> countByStatusGroup();

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT project_code FROM design_projects WHERE project_code LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedProjectCodes(@org.springframework.data.repository.query.Param("prefix") String prefix);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT dhf_number FROM design_projects WHERE dhf_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedDhfNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
