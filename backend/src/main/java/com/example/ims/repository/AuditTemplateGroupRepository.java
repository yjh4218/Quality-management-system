package com.example.ims.repository;

import com.example.ims.entity.AuditTemplateGroup;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * [기능 정의] 감리 템플릿 대분류 그룹({@link AuditTemplateGroup}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link AuditTemplateGroup} (`audit_template_groups`)
 * [주요 조회 정책] 기본 JPA CRUD 연산
 */
public interface AuditTemplateGroupRepository extends JpaRepository<AuditTemplateGroup, Long> {
}
