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
 * [주요 조회 패턴] 프로젝트별 항목/유형 조회, 코드 중복 검증, 검증 결과·유형별 통계 집계
 */
@Repository
public interface DesignControlItemRepository extends JpaRepository<DesignControlItem, Long> {

    List<DesignControlItem> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<DesignControlItem> findByProjectIdAndItemCode(Long projectId, String itemCode);

    boolean existsByProjectIdAndItemCode(Long projectId, String itemCode);

    List<DesignControlItem> findByProjectIdAndItemTypeOrderByIdAsc(Long projectId, DesignItemType itemType);

    long countByProjectId(Long projectId);

    long countByProjectIdAndVerificationResult(Long projectId, VerificationResultStatus status);

    @Query("SELECT d.verificationResult, COUNT(d) FROM DesignControlItem d WHERE d.project.id = :projectId GROUP BY d.verificationResult")
    List<Object[]> countByVerificationResultGroup(@Param("projectId") Long projectId);

    @Query("SELECT d.itemType, COUNT(d) FROM DesignControlItem d WHERE d.project.id = :projectId GROUP BY d.itemType")
    List<Object[]> countByItemTypeGroup(@Param("projectId") Long projectId);

    @Query("SELECT d.verificationResult, COUNT(d) FROM DesignControlItem d GROUP BY d.verificationResult")
    List<Object[]> countGlobalVerificationResultGroup();
}
