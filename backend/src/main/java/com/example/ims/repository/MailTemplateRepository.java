package com.example.ims.repository;

import com.example.ims.entity.MailTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 동적 이메일 템플릿({@link MailTemplate}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MailTemplate} (`mail_templates`)
 * [주요 조회 정책] 논리 삭제(`deleted = false`) 제외 수정일시 역순 조회, 카테고리별 활성 템플릿 및 템플릿 코드 단건 조회
 */
public interface MailTemplateRepository extends JpaRepository<MailTemplate, Long> {
    /**
     * 논리 삭제되지 않은(`deleted = false`) 모든 메일 템플릿을 수정일시 역순으로 조회합니다.
     *
     * @return 수정일시 내림차순 정렬된 활성/비활성 템플릿 목록
     */
    List<MailTemplate> findByDeletedFalseOrderByUpdatedAtDesc();

    /**
     * 특정 카테고리에 속하며 논리 삭제되지 않고(`deleted = false`) 활성화된(`active = true`) 메일 템플릿을 조회합니다.
     *
     * @param category 템플릿 카테고리
     * @return 조건에 일치하는 활성 메일 템플릿 목록
     */
    List<MailTemplate> findByCategoryAndDeletedFalseAndActiveTrue(String category);

    /**
     * 템플릿 코드로 논리 삭제되지 않은(`deleted = false`) 메일 템플릿을 단건 조회합니다.
     *
     * @param templateCode 템플릿 고유 코드
     * @return 메일 템플릿 Optional
     */
    Optional<MailTemplate> findByTemplateCodeAndDeletedFalse(String templateCode);
}
