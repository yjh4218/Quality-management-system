package com.example.ims.repository;

import com.example.ims.entity.AuditTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 생산/제조사 감리 체크리스트 템플릿({@link AuditTemplate}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditTemplate} (`audit_templates`)
 * [주요 조회 정책] `@EntityGraph(attributePaths = {"groups"})` 기반 활성·미삭제 템플릿 조회 및 분류명 단건 조회
 */
public interface AuditTemplateRepository extends JpaRepository<AuditTemplate, Long> {

    /**
     * 활성 상태(`active = true`)이며 삭제되지 않은(`deleted = false OR deleted IS NULL`) 감리 템플릿 목록을 분류명(`classificationName`) 오름차순으로 조회합니다.
     * `@EntityGraph`로 대분류 그룹(`groups`)을 함께 로딩합니다.
     *
     * @return 활성 {@link AuditTemplate} 목록 (`classificationName` 오름차순)
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"groups"})
    @Query("SELECT DISTINCT t FROM AuditTemplate t WHERE (t.active = true) AND (t.deleted = false OR t.deleted IS NULL) ORDER BY t.classificationName ASC")
    List<AuditTemplate> findAllActiveTemplates();
    
    /**
     * 감리 템플릿 ID로 단건을 조회합니다.
     * `@EntityGraph`로 대분류 그룹(`groups`)을 함께 로딩합니다.
     *
     * @param id 감리 템플릿 ID
     * @return 조회된 {@link AuditTemplate} Optional
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"groups"})
    Optional<AuditTemplate> findById(Long id);
    
    /**
     * 분류명(`classificationName`)으로 감리 템플릿 단건을 조회합니다.
     *
     * @param name 감리 템플릿 분류명
     * @return 조회된 {@link AuditTemplate} Optional
     */
    Optional<AuditTemplate> findByClassificationName(String name);
}
