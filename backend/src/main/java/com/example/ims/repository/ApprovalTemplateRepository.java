package com.example.ims.repository;

import com.example.ims.entity.ApprovalTemplate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 전자결재 결재선 템플릿({@link ApprovalTemplate}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalTemplate} (`approval_templates`)
 * [주요 조회 정책] 문서 유형 ID/코드 기반 현재 활성 템플릿(`isCurrent = true`) 조회, 버전 역순 이력 및 최대 버전 번호 조회
 */
@Repository
public interface ApprovalTemplateRepository extends JpaRepository<ApprovalTemplate, Long> {

    /**
     * 문서 유형 ID로 현재 활성화된(`isCurrent = true`) 결재선 템플릿을 조회합니다.
     * `@EntityGraph`로 `docType`, `createdBy`, `steps`를 함께 로딩합니다.
     *
     * @param docTypeId 결재 문서 유형 ID
     * @return 현재 활성 {@link ApprovalTemplate} Optional
     */
    @EntityGraph(attributePaths = {"docType", "createdBy", "steps"})
    Optional<ApprovalTemplate> findByDocTypeIdAndIsCurrentTrue(Long docTypeId);

    /**
     * 문서 유형 코드로 현재 활성화된 결재선 템플릿(문서유형·작성자·단계 포함)을 조회합니다.
     *
     * @param docTypeCode 결재 문서 유형 코드
     * @return 현재 활성 {@link ApprovalTemplate} Optional
     */
    @EntityGraph(attributePaths = {"docType", "createdBy", "steps"})
    @Query("SELECT t FROM ApprovalTemplate t WHERE t.docType.code = :docTypeCode AND t.isCurrent = true")
    Optional<ApprovalTemplate> findByDocTypeCodeAndIsCurrentTrue(@Param("docTypeCode") String docTypeCode);

    /**
     * 특정 문서 유형의 결재선 템플릿 이력을 버전(`version`) 내림차순으로 조회합니다.
     * `@EntityGraph`로 `docType`, `createdBy`를 함께 로딩합니다.
     *
     * @param docTypeId 결재 문서 유형 ID
     * @return 템플릿 이력 목록 (`version` 내림차순)
     */
    @EntityGraph(attributePaths = {"docType", "createdBy"})
    List<ApprovalTemplate> findByDocTypeIdOrderByVersionDesc(Long docTypeId);

    /**
     * 특정 문서 유형의 등록된 템플릿 최대 버전 번호를 조회합니다(없으면 0).
     *
     * @param docTypeId 결재 문서 유형 ID
     * @return 최대 버전 번호 (기본값 0)
     */
    @Query("SELECT COALESCE(MAX(t.version), 0) FROM ApprovalTemplate t WHERE t.docType.id = :docTypeId")
    Integer findMaxVersionByDocTypeId(@Param("docTypeId") Long docTypeId);
}
