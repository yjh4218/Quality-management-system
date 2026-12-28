package com.example.ims.controller;

import com.example.ims.entity.AuditTemplate;
import com.example.ims.service.ManufacturerAuditService;
import com.example.ims.service.SystemSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제조사 구분별 품질감사(Audit) 체크리스트 템플릿을 관리하는 컨트롤러입니다.
 * [주요 역할] 점검 그룹·세부 점검항목·배점 기준 CRUD 및 활성화 관리
 * [접근 권한/격리 정책] 인증 사용자 조회 및 @perm.can('manufacturerAuditItems', 'EDIT') 기반 수정 통제
 * [연관 서비스/화면] ManufacturerAuditService / ManufacturerAuditItemPage.jsx
 */
@Tag(name = "03-제조사 점검항목 템플릿", description = "제조사 정기 품질감사 점검표 템플릿 조회 및 관리 API")
@RestController
@RequestMapping("/api/audit-templates")
@RequiredArgsConstructor
public class AuditTemplateController {

    private final ManufacturerAuditService auditService;
    private final SystemSettingService settingService;

    @Operation(summary = "Audit 등급 산정 기준 조회", description = "등급 산정 기준 하나만 반환 - 권한: @perm.can('manufacturerAuditItems', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/grade-thresholds")
    @PreAuthorize("@perm.can('manufacturerAuditItems', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, String>> getGradeThresholds() {
        String value = settingService.getSettingValue("AUDIT_GRADE_THRESHOLDS");
        return ResponseEntity.ok(java.util.Map.of("settingValue", value != null ? value : ""));
    }

    /**
     * 제조사 점검항목 템플릿 목록/상세 조회 (getAllTemplates)
     * - 주요 처리 흐름: 제조사 점검항목 템플릿 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('manufacturerAuditItems', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 점검항목 템플릿 목록/상세 조회 (getAllTemplates)", description = "제조사 점검항목 템플릿 GET 엔드포인트(/) - 권한: @perm.can('manufacturerAuditItems', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('manufacturerAuditItems', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<AuditTemplate>> getAllTemplates() {
        return ResponseEntity.ok(auditService.getAllTemplates());
    }

    /**
     * 제조사 점검항목 템플릿 목록/상세 조회 (getTemplateById)
     * - 주요 처리 흐름: 제조사 점검항목 템플릿 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('manufacturerAuditItems', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 점검항목 템플릿 목록/상세 조회 (getTemplateById)", description = "제조사 점검항목 템플릿 GET 엔드포인트(/{id}) - 권한: @perm.can('manufacturerAuditItems', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/{id}")
    @PreAuthorize("@perm.can('manufacturerAuditItems', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<AuditTemplate> getTemplateById(@PathVariable Long id) {
        return ResponseEntity.ok(auditService.getTemplateById(id));
    }

    /**
     * 제조사 점검항목 템플릿 신규 등록/제출 (saveTemplate)
     * - 주요 처리 흐름: 제조사 점검항목 템플릿 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('manufacturerAuditItems', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 점검항목 템플릿 신규 등록/제출 (saveTemplate)", description = "제조사 점검항목 템플릿 POST 엔드포인트(/) - 권한: @perm.can('manufacturerAuditItems', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('manufacturerAuditItems', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<AuditTemplate> saveTemplate(@jakarta.validation.Valid @RequestBody AuditTemplate template) {
        return ResponseEntity.ok(auditService.saveTemplate(template));
    }

    /**
     * 제조사 점검항목 템플릿 삭제/복구 (deleteTemplate)
     * - 주요 처리 흐름: 제조사 점검항목 템플릿 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('manufacturerAuditItems', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 점검항목 템플릿 삭제/복구 (deleteTemplate)", description = "제조사 점검항목 템플릿 DELETE 엔드포인트(/{id}) - 권한: @perm.can('manufacturerAuditItems', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('manufacturerAuditItems', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteTemplate(@PathVariable Long id) {
        auditService.deleteTemplate(id);
        return ResponseEntity.noContent().build();
    }
}
