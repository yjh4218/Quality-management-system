package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.*;
import com.example.ims.service.OfficialRecordPolicyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
 * [기능 정의] 공식 품질 원본 10년 보존 규정, Part 11 자가평가 매트릭스 및 법적 효력 전자서명을 관리합니다.
 * [주요 역할] 비밀번호 2차 재인증 전자서명 생성, SHA-256 무결성 매니페스트, 서명 철회 및 조항별 평가 CRUD
 * [접근 권한/격리 정책] 인증 사용자 + 2차 비밀번호 재인증 가드(§11.200) 필수
 * [연관 서비스/화면] OfficialRecordPolicyService / OfficialRecordPolicyPage.jsx
 */
@Tag(name = "04-공식 원본 & 전자서명(Part 11)", description = "FDA 21 CFR Part 11 전자서명(2차 비밀번호 재인증 + SHA-256) 및 DEC-01 보존정책 API")
@RestController
@RequestMapping("/api/official-records")
@RequiredArgsConstructor
@Slf4j
public class OfficialRecordPolicyController {

    private final OfficialRecordPolicyService policyService;

    private String resolveUsername(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new org.springframework.security.access.AccessDeniedException("인증된 사용자 정보를 확인할 수 없습니다.");
        }
        return authentication.getName();
    }

    // =========================================================================
    // 0. KPI 지표 요약
    // =========================================================================

    /**
     * 공식 원본 & 전자서명(Part 11) 통계/KPI 조회 (getKpi)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 통계/KPI 조회 (getKpi)", description = "공식 원본 & 전자서명(Part 11) GET 엔드포인트(/kpi) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    @GetMapping("/kpi")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<OfficialRecordsKpiResponse> getKpi() {
        return ResponseEntity.ok(policyService.getKpi());
    }

    // =========================================================================
    // 1. 21 CFR Part 11 전자서명 & 감사대장
    // =========================================================================

    /**
     * 공식 원본 & 전자서명(Part 11) 신규 등록/제출 (createSignature)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 신규 등록/제출 (createSignature)", description = "공식 원본 & 전자서명(Part 11) POST 엔드포인트(/signatures) - 권한: isAuthenticated()")
    @PostMapping("/signatures")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ElectronicSignatureResponse> createSignature(
            @Valid @RequestBody ElectronicSignatureRequest req,
            Authentication authentication,
            HttpServletRequest request) {

        String username = resolveUsername(authentication);
        String clientIp = extractClientIp(request);
        String userAgent = request.getHeader("User-Agent");

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(policyService.createSignature(req, username, clientIp, userAgent));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getAllSignatures)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getAllSignatures)", description = "공식 원본 & 전자서명(Part 11) GET 엔드포인트(/signatures) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    @GetMapping("/signatures")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<List<ElectronicSignatureResponse>> getAllSignatures() {
        return ResponseEntity.ok(policyService.getAllSignatures());
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getSignatureById)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getSignatureById)", description = "공식 원본 & 전자서명(Part 11) GET 엔드포인트(/signatures/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    @GetMapping("/signatures/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<ElectronicSignatureResponse> getSignatureById(@PathVariable Long id) {
        return ResponseEntity.ok(policyService.getSignatureById(id));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getSignaturesByTarget)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getSignaturesByTarget)", description = "공식 원본 & 전자서명(Part 11) GET 엔드포인트(/signatures/by-target) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    @GetMapping("/signatures/by-target")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<List<ElectronicSignatureResponse>> getSignaturesByTarget(
            @RequestParam String documentType,
            @RequestParam Long targetId) {
        return ResponseEntity.ok(policyService.getSignaturesByTarget(documentType, targetId));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 등록/처리 (revokeSignature)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 등록/처리 (revokeSignature)", description = "공식 원본 & 전자서명(Part 11) POST 엔드포인트(/signatures/{id}/revoke) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @PostMapping("/signatures/{id}/revoke")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<ElectronicSignatureResponse> revokeSignature(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        String username = resolveUsername(authentication);
        String reason = body.getOrDefault("reason", "관리자 서명 철회");
        return ResponseEntity.ok(policyService.revokeSignature(id, reason, username));
    }

    /**
     * 전자서명 무결성 및 문서 내용 해시 재검증 (P2-6)
     */
    @Operation(summary = "전자서명 무결성 및 문서 내용 해시 검증 (verifySignature)", description = "저장된 해시 및 선택적 현재 문서 페이로드를 재계산하여 위변조 여부를 검증합니다.")
    @PostMapping("/signatures/{id}/verify")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<ElectronicSignatureResponse> verifySignature(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        String currentContent = body != null ? body.get("documentContent") : null;
        return ResponseEntity.ok(policyService.verifySignature(id, currentContent));
    }

    // =========================================================================
    // 2. 21 CFR Part 11 적합성 자가평가 항목
    // =========================================================================

    /**
     * 공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getAllPart11Assessments)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getAllPart11Assessments)", description = "공식 원본 & 전자서명(Part 11) GET 엔드포인트(/part11-assessments) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    @GetMapping("/part11-assessments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<List<Part11AssessmentItemResponse>> getAllPart11Assessments() {
        return ResponseEntity.ok(policyService.getAllPart11Assessments());
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 신규 등록/제출 (createPart11Assessment)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 신규 등록/제출 (createPart11Assessment)", description = "공식 원본 & 전자서명(Part 11) POST 엔드포인트(/part11-assessments) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @PostMapping("/part11-assessments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<Part11AssessmentItemResponse> createPart11Assessment(
            @Valid @RequestBody Part11AssessmentItemRequest req,
            Authentication authentication) {
        String username = resolveUsername(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(policyService.createPart11Assessment(req, username));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 수정/상태 전이 (updatePart11Assessment)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 수정/상태 전이 (updatePart11Assessment)", description = "공식 원본 & 전자서명(Part 11) PUT 엔드포인트(/part11-assessments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @PutMapping("/part11-assessments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<Part11AssessmentItemResponse> updatePart11Assessment(
            @PathVariable Long id,
            @Valid @RequestBody Part11AssessmentItemRequest req,
            Authentication authentication) {
        String username = resolveUsername(authentication);
        return ResponseEntity.ok(policyService.updatePart11Assessment(id, req, username));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 삭제/복구 (deletePart11Assessment)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 삭제/복구 (deletePart11Assessment)", description = "공식 원본 & 전자서명(Part 11) DELETE 엔드포인트(/part11-assessments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @DeleteMapping("/part11-assessments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<Map<String, String>> deletePart11Assessment(@PathVariable Long id) {
        policyService.deletePart11Assessment(id);
        return ResponseEntity.ok(Map.of("message", "평가 항목이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 3. 공식 원본 및 보존 정책 (DEC-01)
    // =========================================================================

    /**
     * 공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getAllPolicies)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 목록/상세 조회 (getAllPolicies)", description = "공식 원본 & 전자서명(Part 11) GET 엔드포인트(/policies) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    @GetMapping("/policies")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('POLICY_VIEW')")
    public ResponseEntity<List<OfficialRecordPolicyResponse>> getAllPolicies() {
        return ResponseEntity.ok(policyService.getAllPolicies());
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 신규 등록/제출 (createPolicy)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 신규 등록/제출 (createPolicy)", description = "공식 원본 & 전자서명(Part 11) POST 엔드포인트(/policies) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @PostMapping("/policies")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<OfficialRecordPolicyResponse> createPolicy(
            @Valid @RequestBody OfficialRecordPolicyRequest req,
            Authentication authentication) {
        String username = resolveUsername(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(policyService.createPolicy(req, username));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 수정/상태 전이 (updatePolicy)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 수정/상태 전이 (updatePolicy)", description = "공식 원본 & 전자서명(Part 11) PUT 엔드포인트(/policies/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @PutMapping("/policies/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<OfficialRecordPolicyResponse> updatePolicy(
            @PathVariable Long id,
            @Valid @RequestBody OfficialRecordPolicyRequest req,
            Authentication authentication) {
        String username = resolveUsername(authentication);
        return ResponseEntity.ok(policyService.updatePolicy(id, req, username));
    }

    /**
     * 공식 원본 & 전자서명(Part 11) 삭제/복구 (deletePolicy)
     * - 주요 처리 흐름: 공식 원본 & 전자서명(Part 11) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공식 원본 & 전자서명(Part 11) 삭제/복구 (deletePolicy)", description = "공식 원본 & 전자서명(Part 11) DELETE 엔드포인트(/policies/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    @DeleteMapping("/policies/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('POLICY_MANAGE')")
    public ResponseEntity<Map<String, String>> deletePolicy(@PathVariable Long id) {
        policyService.deletePolicy(id);
        return ResponseEntity.ok(Map.of("message", "공식 원본 정책이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // Helper
    // =========================================================================

    private String extractClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
