package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.ApprovalDocTypeDto;
import com.example.ims.dto.ApprovalTemplateDto;
import com.example.ims.dto.NotificationRuleDto;
import com.example.ims.service.ApprovalAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 전자결재 문서유형, 다단계 결재선 템플릿 및 결재 알림 규칙을 관리하는 컨트롤러입니다.
 * [주요 역할] 문서유형 CRUD, 결재선 템플릿 버전/이력 관리, 알림 수신 규칙 활성화 제어
 * [접근 권한/격리 정책] 인증된 사내 사용자 조회 허용, 설정 변경은 관리자/결재 설정 권한 필요(제조사 차단)
 * [연관 서비스/화면] ApprovalAdminService / ApprovalDocTypeManagementPage.jsx, ApprovalTemplateBuilderPage.jsx, ApprovalNotificationRulesPage.jsx
 */
@Tag(name = "05-전자결재 기준정보 관리", description = "결재 문서유형, 결재선 템플릿, 결재 알림 규칙 설정 API")
@RestController
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("!@perm.isManufacturer()")
public class ApprovalAdminController {

    private final ApprovalAdminService adminService;

    // ═══════════════════════════════════════════
    // 1. Doc Types
    // ═══════════════════════════════════════════

    /**
     * 일반 사용자용 활성 결재 문서유형 목록 (상신 시 선택용)
     */
    @Operation(summary = "전자결재 기준정보 관리 목록/상세 조회 (getActiveDocTypes)", description = "전자결재 기준정보 관리 GET 엔드포인트(/api/approval-doc-types) - 권한: isAuthenticated(), 제조사 제외")
    @GetMapping("/api/approval-doc-types")
    @PreAuthorize("isAuthenticated() and !@perm.isManufacturer()")
    public ResponseEntity<List<ApprovalDocTypeDto>> getActiveDocTypes() {
        return ResponseEntity.ok(adminService.getDocTypes(true));
    }

    /**
     * 관리자용 결재 문서유형 전체 목록
     */
    @Operation(summary = "전자결재 기준정보 관리 목록/상세 조회 (getAllDocTypes)", description = "전자결재 기준정보 관리 GET 엔드포인트(/api/admin/approval-doc-types) - 권한: (hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME) or hasRole(T(com.example.ims.config.RoleConstants).RESPONSIBLE_SALES_NAME)) and !@perm.isManufacturer()")
    @GetMapping("/api/admin/approval-doc-types")
    @PreAuthorize("(hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME) or hasRole(T(com.example.ims.config.RoleConstants).RESPONSIBLE_SALES_NAME)) and !@perm.isManufacturer()")
    public ResponseEntity<List<ApprovalDocTypeDto>> getAllDocTypes() {
        return ResponseEntity.ok(adminService.getDocTypes(false));
    }

    /**
     * 전자결재 기준정보 관리 신규 등록/제출 (createDocType)
     * - 주요 처리 흐름: 전자결재 기준정보 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전자결재 기준정보 관리 신규 등록/제출 (createDocType)", description = "전자결재 기준정보 관리 POST 엔드포인트(/api/admin/approval-doc-types) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/api/admin/approval-doc-types")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ApprovalDocTypeDto> createDocType(
            @RequestBody ApprovalDocTypeDto dto, Principal principal) {
        return ResponseEntity.ok(adminService.saveDocType(dto, principal.getName()));
    }

    /**
     * 전자결재 기준정보 관리 수정/상태 전이 (updateDocType)
     * - 주요 처리 흐름: 전자결재 기준정보 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전자결재 기준정보 관리 수정/상태 전이 (updateDocType)", description = "전자결재 기준정보 관리 PUT 엔드포인트(/api/admin/approval-doc-types/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/api/admin/approval-doc-types/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ApprovalDocTypeDto> updateDocType(
            @PathVariable Long id, @RequestBody ApprovalDocTypeDto dto, Principal principal) {
        dto.setId(id);
        return ResponseEntity.ok(adminService.saveDocType(dto, principal.getName()));
    }

    // ═══════════════════════════════════════════
    // 2. Templates
    // ═══════════════════════════════════════════

    /**
     * 특정 문서유형의 현재 활성 결재선 템플릿 조회 (숫자 ID 또는 문자열 Code 다형성 지원)
     */
    @Operation(summary = "전자결재 기준정보 관리 목록/상세 조회 (getCurrentTemplate)", description = "전자결재 기준정보 관리 GET 엔드포인트(/api/approval-templates/{identifier}) - 권한: isAuthenticated(), 제조사 제외")
    @GetMapping({"/api/approval-templates/{identifier}", "/api/admin/approval-templates/{identifier}", "/api/admin/approval-templates/code/{identifier}"})
    @PreAuthorize("isAuthenticated() and !@perm.isManufacturer()")
    public ResponseEntity<ApprovalTemplateDto> getCurrentTemplate(@PathVariable String identifier) {
        ApprovalTemplateDto tpl;
        if (identifier.matches("^\\d+$")) {
            tpl = adminService.getCurrentTemplateByDocTypeId(Long.parseLong(identifier));
        } else {
            tpl = adminService.getCurrentTemplate(identifier);
        }
        return tpl != null ? ResponseEntity.ok(tpl) : ResponseEntity.noContent().build();
    }

    /**
     * 전자결재 기준정보 관리 목록/상세 조회 (getTemplateHistory)
     * - 주요 처리 흐름: 전자결재 기준정보 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전자결재 기준정보 관리 목록/상세 조회 (getTemplateHistory)", description = "전자결재 기준정보 관리 GET 엔드포인트(/api/admin/approval-templates/{docTypeId:\\d+}/history) - 권한: (hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)) and !@perm.isManufacturer()")
    @GetMapping("/api/admin/approval-templates/{docTypeId:\\d+}/history")
    @PreAuthorize("(hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)) and !@perm.isManufacturer()")
    public ResponseEntity<List<ApprovalTemplateDto>> getTemplateHistory(@PathVariable Long docTypeId) {
        return ResponseEntity.ok(adminService.getTemplateHistory(docTypeId));
    }

    /**
     * 전자결재 기준정보 관리 신규 등록/제출 (saveTemplate)
     * - 주요 처리 흐름: 전자결재 기준정보 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전자결재 기준정보 관리 신규 등록/제출 (saveTemplate)", description = "전자결재 기준정보 관리 POST 엔드포인트(/api/admin/approval-templates) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/api/admin/approval-templates")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ApprovalTemplateDto> saveTemplate(
            @RequestBody ApprovalTemplateDto dto, Principal principal) {
        return ResponseEntity.ok(adminService.saveTemplate(dto, principal.getName()));
    }

    // ═══════════════════════════════════════════
    // 3. Notification Rules
    // ═══════════════════════════════════════════

    /**
     * 전자결재 기준정보 관리 목록/상세 조회 (getNotificationRules)
     * - 주요 처리 흐름: 전자결재 기준정보 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전자결재 기준정보 관리 목록/상세 조회 (getNotificationRules)", description = "전자결재 기준정보 관리 GET 엔드포인트(/api/admin/notification-rules) - 권한: (hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)) and !@perm.isManufacturer()")
    @GetMapping("/api/admin/notification-rules")
    @PreAuthorize("(hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_NAME)) and !@perm.isManufacturer()")
    public ResponseEntity<List<NotificationRuleDto>> getNotificationRules() {
        return ResponseEntity.ok(adminService.getNotificationRules());
    }

    /**
     * 전자결재 기준정보 관리 수정/상태 전이 (updateNotificationRule)
     * - 주요 처리 흐름: 전자결재 기준정보 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전자결재 기준정보 관리 수정/상태 전이 (updateNotificationRule)", description = "전자결재 기준정보 관리 PUT 엔드포인트(/api/admin/notification-rules/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/api/admin/notification-rules/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<NotificationRuleDto> updateNotificationRule(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body,
            Principal principal) {
        Boolean isActive = body.getOrDefault("isActive", true);
        return ResponseEntity.ok(adminService.updateNotificationRule(id, isActive, principal.getName()));
    }
}
