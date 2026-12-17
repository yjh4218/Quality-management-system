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
 * [주요 조회 정책] 품목·제조사별 서류 조회, `@EntityGraph` 및 경량 프로젝션(`ScheduledDocumentTargetProjection`) 기반 스케줄러 N+1 최적화, 기한 초과 일괄 상태 전이
 */
public interface DocumentRequirementRepository extends JpaRepository<DocumentRequirement, Long>, JpaSpecificationExecutor<DocumentRequirement> {
    
    /**
     * 특정 품목 ID에 연결된 필수서류 요구조건 목록을 조회합니다.
     *
     * @param productId 품목 ID
     * @return 품목별 서류 요구조건 목록
     */
    List<DocumentRequirement> findByProductId(Long productId);
    
    /**
     * 특정 제조사 ID에 연결된 필수서류 요구조건 목록을 조회합니다.
     *
     * @param manufacturerId 제조사 ID
     * @return 제조사별 서류 요구조건 목록
     */
    List<DocumentRequirement> findByManufacturerId(Long manufacturerId);
    
    /**
     * 품목 ID와 기본 서류 Enum 유형으로 서류 요구조건을 단건 조회합니다.
     *
     * @param productId 품목 ID
     * @param type 기본 서류 유형
     * @return 서류 요구조건 (Optional)
     */
    Optional<DocumentRequirement> findByProductIdAndDocumentEnumType(Long productId, DocumentEnumType type);
    
    /**
     * 품목 ID와 사용자 정의 서류 유형 ID로 서류 요구조건을 단건 조회합니다.
     *
     * @param productId 품목 ID
     * @param customTypeId 사용자 정의 서류 유형 ID
     * @return 서류 요구조건 (Optional)
     */
    Optional<DocumentRequirement> findByProductIdAndCustomDocumentTypeId(Long productId, Long customTypeId);
    
    /**
     * 제조사 ID와 사용자 정의 서류 유형 ID로 서류 요구조건을 단건 조회합니다.
     *
     * @param manufacturerId 제조사 ID
     * @param customTypeId 사용자 정의 서류 유형 ID
     * @return 서류 요구조건 (Optional)
     */
    Optional<DocumentRequirement> findByManufacturerIdAndCustomDocumentTypeId(Long manufacturerId, Long customTypeId);

    /**
     * 비회원 업로드 보안 토큰으로 서류 요구조건을 단건 조회합니다.
     *
     * @param securityToken 보안 토큰
     * @return 서류 요구조건 (Optional)
     */
    Optional<DocumentRequirement> findBySecurityToken(String securityToken);

    /**
     * [스케줄러 N+1 최적화] 지정된 상태이거나 기한이 도래한(`nextDueDate <= date`) 요구조건을 EntityGraph 기반 1회 JOIN으로 조회합니다.
     *
     * @param statuses 조회 대상 서류 상태 목록
     * @param date 기준 만료 예정일
     * @return 스케줄러 처리 대상 서류 요구조건 목록
     */
    @EntityGraph(attributePaths = {"product", "product.manufacturerInfo", "manufacturer", "customDocumentType"})
    @Query("SELECT d FROM DocumentRequirement d WHERE d.status IN :statuses OR (d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date)")
    List<DocumentRequirement> findScheduledTargets(@Param("statuses") List<DocumentStatus> statuses, @Param("date") LocalDate date);

    /**
     * [스케줄러 N+1 최적화] 지정 상태이면서 기한이 초과된(`nextDueDate <= date`) OVERDUE 전환 대상 목록을 조회합니다.
     *
     * @param status 현재 서류 상태 (예: REQUESTED)
     * @param date 기준 만료일
     * @return 기한 초과 상태 전환 대상 목록
     */
    @EntityGraph(attributePaths = {"product", "manufacturer"})
    @Query("SELECT d FROM DocumentRequirement d WHERE d.status = :status AND d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date")
    List<DocumentRequirement> findOverdueCandidates(@Param("status") DocumentStatus status, @Param("date") LocalDate date);

    /**
     * [스케줄러 경량 Projection] Product 전체 컬럼 조인 없이 발송 판별 및 메일 본문 생성에 필요한 최소 필드만 조회합니다.
     */
    interface ScheduledDocumentTargetProjection {
        /** @return 서류 요구조건 ID */
        Long getId();
        /** @return 기본 서류 Enum 유형 */
        DocumentEnumType getDocumentEnumType();
        /** @return 사용자 정의 서류 유형 ID */
        Long getCustomDocumentTypeId();
        /** @return 사용자 정의 서류 유형명 */
        String getCustomDocumentName();
        /** @return 현재 서류 상태 */
        DocumentStatus getStatus();
        /** @return 다음 제출 기한일 */
        LocalDate getNextDueDate();
        /** @return 품목 ID */
        Long getProductId();
        /** @return 품목명 */
        String getProductName();
        /** @return 마스터 품목 여부 */
        Boolean getProductIsMaster();
        /** @return 제조사 ID */
        Long getManufacturerId();
        /** @return 제조사명 */
        String getManufacturerName();
        /** @return 제조사 이메일 */
        String getManufacturerEmail();
    }

    /**
     * 스케줄러 알림 발송 대상을 경량 프로젝션으로 조회합니다.
     *
     * @param statuses 조회 대상 서류 상태 목록
     * @param date 기준 만료 예정일
     * @return 경량 프로젝션 목록
     */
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

    /**
     * 서류 요구조건의 상태, 보안 토큰 및 토큰 만료 일시를 일괄 갱신합니다.
     *
     * @param id 서류 요구조건 ID
     * @param status 변경할 서류 상태
     * @param token 발급된 보안 토큰
     * @param expiresAt 토큰 만료 일시
     * @return 수정된 레코드 건수
     */
    @Modifying
    @Query("UPDATE DocumentRequirement d SET d.status = :status, d.securityToken = :token, d.tokenExpiresAt = :expiresAt WHERE d.id = :id")
    int updateRequestTokenAndStatus(
            @Param("id") Long id,
            @Param("status") DocumentStatus status,
            @Param("token") String token,
            @Param("expiresAt") LocalDateTime expiresAt);

    /**
     * 요청 상태이면서 기한이 도래/경과한 서류 요구조건들을 일괄 기한 초과 상태로 전환합니다.
     *
     * @param requestedStatus 기존 요청 상태
     * @param overdueStatus 전환할 기한 초과 상태
     * @param date 기준 일자
     * @return 상태가 전환된 레코드 건수
     */
    @Modifying
    @Query("UPDATE DocumentRequirement d SET d.status = :overdueStatus WHERE d.status = :requestedStatus AND d.nextDueDate IS NOT NULL AND d.nextDueDate <= :date")
    int markOverdueRequirements(
            @Param("requestedStatus") DocumentStatus requestedStatus,
            @Param("overdueStatus") DocumentStatus overdueStatus,
            @Param("date") LocalDate date);
}
