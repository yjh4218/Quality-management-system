package com.example.ims.repository;

import com.example.ims.entity.DocumentRequirement;
import com.example.ims.entity.DocumentEnumType;
import com.example.ims.entity.DocumentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 협력사 필수서류 요구조건({@link DocumentRequirement}) 데이터 접근 및 스케줄러 배치 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DocumentRequirement} (`document_requirements`)
 * [주요 조회 패턴] 품목·제조사별 서류 조회, `@EntityGraph` 및 경량 프로젝션(`ScheduledDocumentTargetProjection`) 기반 스케줄러 N+1 최적화, 기한 초과 일괄 상태 전이
 */
public interface DocumentRequirementRepository extends JpaRepository<DocumentRequirement, Long>, JpaSpecificationExecutor<DocumentRequirement> {
    
    List<DocumentRequirement> findByProductId(Long productId);
    
    List<DocumentRequirement> findByManufacturerId(Long manufacturerId);
    
    Optional<DocumentRequirement> findByProductIdAndDocumentEnumType(Long productId, DocumentEnumType type);
    
    Optional<DocumentRequirement> findByProductIdAndCustomDocumentTypeId(Long productId, Long customTypeId);
    
    Optional<DocumentRequirement> findByManufacturerIdAndCustomDocumentTypeId(Long manufacturerId, Long customTypeId);

    Optional<DocumentRequirement> findBySecurityToken(String securityToken);

    /**
     * [스케줄러 N+1 최적화] PENDING, OVERDUE이거나 기한 초과(nextDueDate <= date)인 요구조건을 EntityGraph 연동 1회 JOIN으로 조회
     */
    @EntityGraph(attributePaths = {"product", "product.manufacturerInfo", "manufacturer", "customDocumentType"})
    @Query("SELECT d FROM DocumentRequirement d WHERE d.status IN :statuses OR (d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date)")
    List<DocumentRequirement> findScheduledTargets(@Param("statuses") List<DocumentStatus> statuses, @Param("date") LocalDate date);

    /**
     * [스케줄러 N+1 최적화] REQUESTED 상태이면서 nextDueDate <= date 인 OVERDUE 전환 대상 조회
     */
    @EntityGraph(attributePaths = {"product", "manufacturer"})
    @Query("SELECT d FROM DocumentRequirement d WHERE d.status = :status AND d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date")
    List<DocumentRequirement> findOverdueCandidates(@Param("status") DocumentStatus status, @Param("date") LocalDate date);

    /**
     * [스케줄러 경량 Projection] Product 전체 컬럼 조인 없이 발송 판별 및 메일 본문 생성에 필요한 최소 필드만 조회
     */
    interface ScheduledDocumentTargetProjection {
        Long getId();
        DocumentEnumType getDocumentEnumType();
        Long getCustomDocumentTypeId();
        String getCustomDocumentName();
        DocumentStatus getStatus();
        LocalDate getNextDueDate();
        Long getProductId();
        String getProductName();
        Boolean getProductIsMaster();
        Long getManufacturerId();
        String getManufacturerName();
        String getManufacturerEmail();
    }

    @Query("""
            SELECT d.id AS id,
                   d.documentEnumType AS documentEnumType,
                   d.customDocumentTypeId AS customDocumentTypeId,
                   ct.name AS customDocumentName,
                   d.status AS status,
                   d.nextDueDate AS nextDueDate,
                   d.productId AS productId,
                   p.productName AS productName,
                   p.isMaster AS productIsMaster,
                   COALESCE(pm.id, m.id) AS manufacturerId,
                   COALESCE(pm.name, m.name) AS manufacturerName,
                   COALESCE(pm.email, m.email) AS manufacturerEmail
            FROM DocumentRequirement d
            LEFT JOIN d.product p
            LEFT JOIN p.manufacturerInfo pm
            LEFT JOIN d.manufacturer m
            LEFT JOIN d.customDocumentType ct
            WHERE d.status IN :statuses OR (d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date)
            """)
    List<ScheduledDocumentTargetProjection> findScheduledTargetProjections(
            @Param("statuses") List<DocumentStatus> statuses,
            @Param("date") LocalDate date);

    @Modifying
    @Query("UPDATE DocumentRequirement d SET d.status = :status, d.securityToken = :token, d.tokenExpiresAt = :expiresAt WHERE d.id = :id")
    int updateRequestTokenAndStatus(
            @Param("id") Long id,
            @Param("status") DocumentStatus status,
            @Param("token") String token,
            @Param("expiresAt") LocalDateTime expiresAt);

    @Modifying
    @Query("UPDATE DocumentRequirement d SET d.status = :overdueStatus WHERE d.status = :requestedStatus AND d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date")
    int markOverdueRequirements(
            @Param("requestedStatus") DocumentStatus requestedStatus,
            @Param("overdueStatus") DocumentStatus overdueStatus,
            @Param("date") LocalDate date);
}
