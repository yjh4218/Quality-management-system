package com.example.ims.service;

import com.example.ims.entity.MailTemplate;
import com.example.ims.repository.MailTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * <p>동적 이메일 템플릿(MailTemplate) 관리 및 기본 템플릿 시드/마이그레이션 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 기본 클레임/생산감리 메일 템플릿 초기화 및 제목/링크 플레이스홀더 마이그레이션, 전체/카테고리별/코드별 템플릿 조회, 저장 및 논리 삭제를 제공합니다.</li>
 *   <li>[주요 역할] 메일 본문/제목, 자동 리마인드 설정(활성화 여부, 발송 주기, 최대 횟수), 이력 최대 보관 개수({@code maxHistoryCount}) 등 템플릿 메타데이터를 관리합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 저장 및 논리 삭제({@code deleted = true})는 {@code @Transactional}로 동작하며, 삭제되지 않은 활성 템플릿만 조회 대상으로 노출합니다.</li>
 *   <li>[연관 컴포넌트] {@link MailTemplateRepository}</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MailTemplateService {

    private final MailTemplateRepository mailTemplateRepository;

    /**
     * 삭제되지 않은 모든 메일 템플릿을 수정일시 내림차순으로 조회합니다.
     *
     * @return 메일 템플릿 엔티티 목록
     */
    public List<MailTemplate> getAllTemplates() {
        return mailTemplateRepository.findByDeletedFalseOrderByUpdatedAtDesc();
    }

    /**
     * 특정 카테고리에 속한 활성 메일 템플릿 목록을 조회합니다.
     *
     * @param category 메일 카테고리 코드
     * @return 활성 메일 템플릿 목록
     */
    public List<MailTemplate> getActiveTemplatesByCategory(String category) {
        return mailTemplateRepository.findByCategoryAndDeletedFalseAndActiveTrue(category);
    }

    /**
     * 템플릿 코드로 삭제되지 않은 메일 템플릿을 단건 조회합니다.
     *
     * @param templateCode 템플릿 고유 코드
     * @return 메일 템플릿 엔티티 (없으면 null)
     */
    public MailTemplate getTemplateByCode(String templateCode) {
        return mailTemplateRepository.findByTemplateCodeAndDeletedFalse(templateCode)
                .orElse(null);
    }

    /**
     * 메일 템플릿을 신규 등록하거나 기존 템플릿의 제목/본문/리마인드 설정 등을 수정합니다.
     *
     * @param template 저장할 메일 템플릿 엔티티
     * @return 저장된 메일 템플릿 엔티티
     * @throws IllegalArgumentException 수정 대상 템플릿이 존재하지 않는 경우
     */
    @Transactional
    public MailTemplate saveTemplate(MailTemplate template) {
        if (template.getId() != null) {
            MailTemplate existing = mailTemplateRepository.findById(template.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Template not found"));
            existing.setTemplateName(template.getTemplateName());
            existing.setSubject(template.getSubject());
            existing.setBody(template.getBody());
            existing.setCategory(template.getCategory());
            existing.setActive(template.getActive());
            if (template.getMaxHistoryCount() != null) {
                existing.setMaxHistoryCount(template.getMaxHistoryCount());
            }
            if (template.getAutoReminderEnabled() != null) {
                existing.setAutoReminderEnabled(template.getAutoReminderEnabled());
            }
            if (template.getReminderIntervalDays() != null) {
                existing.setReminderIntervalDays(template.getReminderIntervalDays());
            }
            if (template.getMaxReminderCount() != null) {
                existing.setMaxReminderCount(template.getMaxReminderCount());
            }
            existing.setReminderTemplateCode(template.getReminderTemplateCode());
            // templateCode is usually immutable but we can allow update if needed.
            return mailTemplateRepository.save(existing);
        }
        return mailTemplateRepository.save(template);
    }

    /**
     * 메일 템플릿을 논리 삭제(deleted = true) 처리합니다.
     *
     * @param id 삭제할 메일 템플릿 ID
     */
    @Transactional
    public void deleteTemplate(Long id) {
        MailTemplate template = mailTemplateRepository.findById(id).orElse(null);
        if (template != null) {
            template.setDeleted(true);
            mailTemplateRepository.save(template);
        }
    }
}
