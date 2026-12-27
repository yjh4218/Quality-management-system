package com.example.ims.repository;

import com.example.ims.entity.DesignControlItem;
import com.example.ims.entity.DesignItemType;
import com.example.ims.entity.VerificationResultStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 설계개발 관리 추적 항목(RTM/DHF, {@link DesignControlItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DesignControlItem} (`design_control_items`)
 * [주요 조회 정책] 프로젝트별 항목/유형 조회, 코드 중복 검증, 검증 결과·유형별 통계 집계
 */
@Repository
public interface DesignControlItemRepository extends JpaRepository<DesignControlItem, Long> {

    /**
     * 특정 설계 프로젝트의 모든 설계관리 추적 항목을 ID 오름차순으로 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 설계관리 추적 항목 목록
     */
    List<DesignControlItem> findByProjectIdOrderByIdAsc(Long projectId);

    /**
     * 프로젝트 ID와 항목 코드로 설계관리 추적 항목을 단건 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param itemCode 항목 코드
     * @return 설계관리 추적 항목 (Optional)
     */
    Optional<DesignControlItem> findByProjectIdAndItemCode(Long projectId, String itemCode);

    /**
     * 특정 프로젝트 내 동일한 항목 코드의 존재 여부를 확인합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param itemCode 항목 코드
     * @return 중복 존재 시 true, 없으면 false
     */
    boolean existsByProjectIdAndItemCode(Long projectId, String itemCode);

    /**
     * 프로젝트 ID와 설계 항목 유형으로 추적 항목 목록을 ID 오름차순으로 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param itemType 설계 항목 유형
     * @return 해당 유형의 설계관리 추적 항목 목록
     */
    List<DesignControlItem> findByProjectIdAndItemTypeOrderByIdAsc(Long projectId, DesignItemType itemType);

    /**
     * 특정 설계 프로젝트에 등록된 전체 추적 항목 건수를 집계합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 전체 항목 건수
     */
    long countByProjectId(Long projectId);

    /**
     * 특정 프로젝트에서 지정된 검증 결과 상태에 해당하는 항목 건수를 집계합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param status 검증 결과 상태
     * @return 해당 검증 상태의 항목 건수
     */
    long countByProjectIdAndVerificationResult(Long projectId, VerificationResultStatus status);

    /**
     * 특정 프로젝트의 검증 결과 상태별 항목 건수를 그룹화하여 집계합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return [검증 결과 상태, 건수] 배열 목록
     */
    @Query("SELECT d.verificationResult, COUNT(d) FROM DesignControlItem d WHERE d.project.id = :projectId GROUP BY d.verificationResult")
    List<Object[]> countByVerificationResultGroup(@Param("projectId") Long projectId);

    /**
     * 특정 프로젝트의 설계 항목 유형별 항목 건수를 그룹화하여 집계합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return [설계 항목 유형, 건수] 배열 목록
     */
    @Query("SELECT d.itemType, COUNT(d) FROM DesignControlItem d WHERE d.project.id = :projectId GROUP BY d.itemType")
    List<Object[]> countByItemTypeGroup(@Param("projectId") Long projectId);

    /**
     * 전체 설계 프로젝트의 검증 결과 상태별 항목 건수를 통합 집계합니다.
     *
     * @return [검증 결과 상태, 건수] 배열 목록
     */
    @Query("SELECT d.verificationResult, COUNT(d) FROM DesignControlItem d GROUP BY d.verificationResult")
    List<Object[]> countGlobalVerificationResultGroup();

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT item_code FROM design_control_items WHERE project_id = :scopeId", nativeQuery = true)
    java.util.List<String> findUsedNumbers(@org.springframework.data.repository.query.Param("scopeId") Long scopeId);
}
