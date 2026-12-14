package com.example.ims.repository;

import com.example.ims.entity.MailTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 동적 이메일 템플릿({@link MailTemplate}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MailTemplate} (`mail_templates`)
 * [주요 조회 패턴] 논리 삭제(`deleted = false`) 제외 수정일시 역순 조회, 카테고리별 활성 템플릿 및 템플릿 코드 단건 조회
 */
public interface MailTemplateRepository extends JpaRepository<MailTemplate, Long> {
    List<MailTemplate> findByDeletedFalseOrderByUpdatedAtDesc();
    List<MailTemplate> findByCategoryAndDeletedFalseAndActiveTrue(String category);
    Optional<MailTemplate> findByTemplateCodeAndDeletedFalse(String templateCode);
}
