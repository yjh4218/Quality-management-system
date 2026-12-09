package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.service.InternalAuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 연간 내부심사·화장품 자체점검 계획, 체크리스트 실사, 지적사항(Finding) 및 경영검토 회의록을 관리합니다.
 * [주요 역할] 피심사부서=심사원 소속 차단, Critical/Major CAPA 의무 연계, 12대 입력요소 경영검토 관리
 * [접근 권한/격리 정책] @perm.can('internalAuditManagement', ...) 기반 통제
 * [연관 서비스/화면] InternalAuditService / InternalAuditManagementPage.jsx
 */
@Tag(name = "04-내부심사·경영검토", description = "ISO 19011 기반 내부심사/자체점검, 심사원 독립성 가드, 지적사항(CAPA 연계) 및 경영검토 API")
@RestController
@RequestMapping("/api/internal-audits")
@RequiredArgsConstructor
public class InternalAuditController {

    private final InternalAuditService auditService;

    // =========================================================================
    // KPI
    // =========================================================================

    /**
     * 내부심사·경영검토 통계/KPI 조회 (getInternalAuditKpi)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 통계/KPI 조회 (getInternalAuditKpi)", description = "내부심사·경영검토 GET 엔드포인트(/kpi) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/kpi")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<InternalAuditKpiResponse> getInternalAuditKpi() {
        return ResponseEntity.ok(auditService.getInternalAuditKpi());
    }

    // =========================================================================
    // 1. 내부심사 계획 및 관리 (Internal Audits)
    // =========================================================================

    /**
     * 내부심사·경영검토 목록/상세 조회 (getAllAudits)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getAllAudits)", description = "내부심사·경영검토 GET 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<List<InternalAuditResponse>> getAllAudits(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(auditService.getAllAudits());
        }
        return ResponseEntity.ok(auditService.getAllAudits(startDate, endDate));
    }

    /**
     * 내부심사·경영검토 목록/상세 조회 (getAuditById)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getAuditById)", description = "내부심사·경영검토 GET 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<InternalAuditResponse> getAuditById(@PathVariable Long id) {
        return ResponseEntity.ok(auditService.getAuditById(id));
    }

    /**
     * 내부심사·경영검토 신규 등록/제출 (createAudit)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 신규 등록/제출 (createAudit)", description = "내부심사·경영검토 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<InternalAuditResponse> createAudit(
            @Valid @RequestBody InternalAuditRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(auditService.createAudit(req, username));
    }

    /**
     * 내부심사·경영검토 수정/상태 전이 (updateAudit)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 수정/상태 전이 (updateAudit)", description = "내부심사·경영검토 PUT 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<InternalAuditResponse> updateAudit(
            @PathVariable Long id,
            @Valid @RequestBody InternalAuditRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(auditService.updateAudit(id, req, username));
    }

    /**
     * 내부심사·경영검토 삭제/복구 (deleteAudit)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 삭제/복구 (deleteAudit)", description = "내부심사·경영검토 DELETE 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteAudit(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        auditService.deleteAudit(id, username);
        return ResponseEntity.ok(Map.of("message", "내부심사 계획이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 2. 심사 체크리스트 (Audit Checklists)
    // =========================================================================

    /**
     * 내부심사·경영검토 목록/상세 조회 (getChecklistsByAudit)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getChecklistsByAudit)", description = "내부심사·경영검토 GET 엔드포인트(/{auditId}/checklists) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/{auditId}/checklists")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<List<AuditChecklistResponse>> getChecklistsByAudit(@PathVariable Long auditId) {
        return ResponseEntity.ok(auditService.getChecklistsByAudit(auditId));
    }

    /**
     * 내부심사·경영검토 목록/상세 조회 (createChecklist)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (createChecklist)", description = "내부심사·경영검토 POST 엔드포인트(/checklists) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PostMapping("/checklists")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<AuditChecklistResponse> createChecklist(
            @Valid @RequestBody AuditChecklistRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(auditService.createChecklist(req, username));
    }

    /**
     * 내부심사·경영검토 목록/상세 조회 (updateChecklist)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (updateChecklist)", description = "내부심사·경영검토 PUT 엔드포인트(/checklists/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PutMapping("/checklists/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<AuditChecklistResponse> updateChecklist(
            @PathVariable Long id,
            @Valid @RequestBody AuditChecklistRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(auditService.updateChecklist(id, req, username));
    }

    /**
     * 내부심사·경영검토 목록/상세 조회 (deleteChecklist)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (deleteChecklist)", description = "내부심사·경영검토 DELETE 엔드포인트(/checklists/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @DeleteMapping("/checklists/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteChecklist(@PathVariable Long id) {
        auditService.deleteChecklist(id);
        return ResponseEntity.ok(Map.of("message", "체크리스트 항목이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 3. 심사 지적사항 (Audit Findings)
    // =========================================================================

    /**
     * 내부심사·경영검토 목록/상세 조회 (getAllFindings)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getAllFindings)", description = "내부심사·경영검토 GET 엔드포인트(/findings) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/findings")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<List<AuditFindingResponse>> getAllFindings() {
        return ResponseEntity.ok(auditService.getAllFindings());
    }

    /**
     * 내부심사·경영검토 목록/상세 조회 (getFindingsByAudit)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getFindingsByAudit)", description = "내부심사·경영검토 GET 엔드포인트(/{auditId}/findings) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/{auditId}/findings")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<List<AuditFindingResponse>> getFindingsByAudit(@PathVariable Long auditId) {
        return ResponseEntity.ok(auditService.getFindingsByAudit(auditId));
    }

    /**
     * 내부심사·경영검토 신규 등록/제출 (createFinding)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 신규 등록/제출 (createFinding)", description = "내부심사·경영검토 POST 엔드포인트(/findings) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PostMapping("/findings")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<AuditFindingResponse> createFinding(
            @Valid @RequestBody AuditFindingRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(auditService.createFinding(req, username));
    }

    /**
     * 내부심사·경영검토 수정/상태 전이 (updateFinding)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 수정/상태 전이 (updateFinding)", description = "내부심사·경영검토 PUT 엔드포인트(/findings/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PutMapping("/findings/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<AuditFindingResponse> updateFinding(
            @PathVariable Long id,
            @Valid @RequestBody AuditFindingRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(auditService.updateFinding(id, req, username));
    }

    /**
     * 내부심사·경영검토 삭제/복구 (deleteFinding)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 삭제/복구 (deleteFinding)", description = "내부심사·경영검토 DELETE 엔드포인트(/findings/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @DeleteMapping("/findings/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteFinding(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        auditService.deleteFinding(id, username);
        return ResponseEntity.ok(Map.of("message", "지적사항이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 4. 경영검토 (Management Reviews)
    // =========================================================================

    /**
     * 내부심사·경영검토 목록/상세 조회 (getAllReviews)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getAllReviews)", description = "내부심사·경영검토 GET 엔드포인트(/management-reviews) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/management-reviews")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<List<ManagementReviewResponse>> getAllReviews(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(auditService.getAllReviews());
        }
        return ResponseEntity.ok(auditService.getAllReviews(startDate, endDate));
    }

    /**
     * 내부심사·경영검토 목록/상세 조회 (getReviewById)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 목록/상세 조회 (getReviewById)", description = "내부심사·경영검토 GET 엔드포인트(/management-reviews/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    @GetMapping("/management-reviews/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_VIEW')")
    public ResponseEntity<ManagementReviewResponse> getReviewById(@PathVariable Long id) {
        return ResponseEntity.ok(auditService.getReviewById(id));
    }

    /**
     * 내부심사·경영검토 신규 등록/제출 (createReview)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 신규 등록/제출 (createReview)", description = "내부심사·경영검토 POST 엔드포인트(/management-reviews) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PostMapping("/management-reviews")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<ManagementReviewResponse> createReview(
            @Valid @RequestBody ManagementReviewRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(auditService.createReview(req, username));
    }

    /**
     * 내부심사·경영검토 수정/상태 전이 (updateReview)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 수정/상태 전이 (updateReview)", description = "내부심사·경영검토 PUT 엔드포인트(/management-reviews/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @PutMapping("/management-reviews/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<ManagementReviewResponse> updateReview(
            @PathVariable Long id,
            @Valid @RequestBody ManagementReviewRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(auditService.updateReview(id, req, username));
    }

    /**
     * 내부심사·경영검토 삭제/복구 (deleteReview)
     * - 주요 처리 흐름: 내부심사·경영검토 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부심사·경영검토 삭제/복구 (deleteReview)", description = "내부심사·경영검토 DELETE 엔드포인트(/management-reviews/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    @DeleteMapping("/management-reviews/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('AUDIT_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteReview(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        auditService.deleteReview(id, username);
        return ResponseEntity.ok(Map.of("message", "경영검토 기록이 삭제되었습니다.", "id", id.toString()));
    }
}
