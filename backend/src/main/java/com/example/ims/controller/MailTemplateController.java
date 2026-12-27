package com.example.ims.controller;

import com.example.ims.entity.MailTemplate;
import com.example.ims.service.MailTemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제조사 전달용 표준 HTML 메일 양식을 등록·수정·미리보기 테스트할 수 있습니다.
 * [주요 역할] 카테고리별 템플릿 조회, 변수 포함 HTML 저장 및 삭제
 * [접근 권한/격리 정책] @perm.can('mailTemplates', ...) 기반 관리 권한 통제
 * [연관 서비스/화면] MailTemplateService / MailTemplatePage.jsx
 */
@Tag(name = "05-메일 템플릿 관리", description = "동적 치환 변수({claimNumber}, {auditLink} 등) 기반 HTML 메일 템플릿 CRUD API")
@RestController
@RequestMapping("/api/mail-templates")
@RequiredArgsConstructor
public class MailTemplateController {

    private final MailTemplateService mailTemplateService;

    /**
     * 메일 템플릿 관리 목록/상세 조회 (getAllTemplates)
     * - 주요 처리 흐름: 메일 템플릿 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 템플릿 관리 목록/상세 조회 (getAllTemplates)", description = "메일 템플릿 관리 GET 엔드포인트(/) - 권한: @perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<MailTemplate>> getAllTemplates() {
        return ResponseEntity.ok(mailTemplateService.getAllTemplates());
    }

    /**
     * 메일 템플릿 관리 목록/상세 조회 (getActiveTemplates)
     * - 주요 처리 흐름: 메일 템플릿 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 템플릿 관리 목록/상세 조회 (getActiveTemplates)", description = "메일 템플릿 관리 GET 엔드포인트(/active) - 권한: (@perm.can('mailTemplates', 'VIEW') or @perm.canAny('SEND_MAIL', 'claims', 'qualityPhotoAudit')) and !@perm.isManufacturer()")
    @GetMapping("/active")
    @PreAuthorize("(@perm.can('mailTemplates', 'VIEW') or @perm.canAny('SEND_MAIL', 'claims', 'qualityPhotoAudit')) and !@perm.isManufacturer()")
    public ResponseEntity<List<MailTemplate>> getActiveTemplates(@RequestParam(required = false) String category) {
        if (category != null) {
            return ResponseEntity.ok(mailTemplateService.getActiveTemplatesByCategory(category));
        }
        return ResponseEntity.ok(mailTemplateService.getAllTemplates().stream().filter(MailTemplate::getActive).toList());
    }

    /**
     * 메일 템플릿 관리 신규 등록/제출 (createTemplate)
     * - 주요 처리 흐름: 메일 템플릿 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 템플릿 관리 신규 등록/제출 (createTemplate)", description = "메일 템플릿 관리 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @PostMapping
    @PreAuthorize("@perm.can('mailTemplates', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<MailTemplate> createTemplate(@jakarta.validation.Valid @RequestBody MailTemplate template) {
        template.setId(null);
        template.setDeleted(false);
        return ResponseEntity.ok(mailTemplateService.saveTemplate(template));
    }

    /**
     * 메일 템플릿 관리 수정/상태 전이 (updateTemplate)
     * - 주요 처리 흐름: 메일 템플릿 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 템플릿 관리 수정/상태 전이 (updateTemplate)", description = "메일 템플릿 관리 PUT 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('mailTemplates', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<MailTemplate> updateTemplate(@PathVariable Long id, @jakarta.validation.Valid @RequestBody MailTemplate template) {
        template.setId(id);
        return ResponseEntity.ok(mailTemplateService.saveTemplate(template));
    }

    /**
     * 메일 템플릿 관리 삭제/복구 (deleteTemplate)
     * - 주요 처리 흐름: 메일 템플릿 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 템플릿 관리 삭제/복구 (deleteTemplate)", description = "메일 템플릿 관리 DELETE 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('mailTemplates', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteTemplate(@PathVariable Long id) {
        mailTemplateService.deleteTemplate(id);
        return ResponseEntity.noContent().build();
    }
}
