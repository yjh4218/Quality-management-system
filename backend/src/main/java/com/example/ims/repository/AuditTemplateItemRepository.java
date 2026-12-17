package com.example.ims.repository;

import com.example.ims.entity.AuditTemplateItem;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * [기능 정의] 감리 템플릿 세부 점검 항목({@link AuditTemplateItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditTemplateItem} (`audit_template_items`)
 * [주요 조회 정책] 기본 JPA CRUD 연산
 */
public interface AuditTemplateItemRepository extends JpaRepository<AuditTemplateItem, Long> {
}
