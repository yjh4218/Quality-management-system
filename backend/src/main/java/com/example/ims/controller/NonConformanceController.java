package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.service.NonConformanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * ⚠️ 부적합품 관리 및 출하승인 REST Controller
 * ISO 13485:2016 §8.3 / ISO 22716:2007 §8.4 / 21 CFR 820.90
 */
/**
 * [기능 정의] 입고·공정·출하 부적합(NCR) 건을 등록하고 격리(HOLD), 특채/재작업/폐기 및 CAPA 연계를 관리합니다.
 * [주요 역할] NCR 등록, 5-Why 분석, 시정조치 추적 및 시장출하 승인 차단 게이트 연계
 * [접근 권한/격리 정책] @perm.can('ncrManagement', ...) 기반 품질·관리자 권한 통제
 * [연관 서비스/화면] NonConformanceService / NonConformanceManagementPage.jsx
 */
@Tag(name = "04-부적합품 관리(NCR)", description = "ISO 13485 §8.3 / 21 CFR 820.90 기반 부적합 격리(HOLD), 5-Why 원인분석 및 처분 API")
@RestController
@RequestMapping("/api/ncr")
@RequiredArgsConstructor
public class NonConformanceController {

    private final NonConformanceService service;

    // =========================================================================
    // 0. KPI 요약 지표
    // =========================================================================

    /**
     * 부적합품 관리(NCR) 통계/KPI 조회 (getKpis)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 통계/KPI 조회 (getKpis)", description = "부적합품 관리(NCR) GET 엔드포인트(/kpis) - 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping("/kpis")
    @PreAuthorize("@perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NcrKpiResponse> getKpis() {
        return ResponseEntity.ok(service.getKpis());
    }

    // =========================================================================
    // 1. NCR 보고서 목록 조회 및 검색
    // =========================================================================

    /**
     * 부적합품 관리(NCR) 목록/상세 조회 (searchNcrs)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 목록/상세 조회 (searchNcrs)", description = "부적합품 관리(NCR) GET 엔드포인트(/) - 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping
    @PreAuthorize("@perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<Page<NonConformanceReportResponse>> searchNcrs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) NcrOccurrenceStage stage,
            @RequestParam(required = false) NcrSeverity severity,
            @RequestParam(required = false) NcrStatus status,
            @RequestParam(required = false) QuarantineStatus quarantineStatus,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        Pageable pageable = PageRequest.of(page, size);
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(service.searchNcrs(keyword, stage, severity, status, quarantineStatus, pageable));
        }
        return ResponseEntity.ok(service.searchNcrs(keyword, stage, severity, status, quarantineStatus, startDate, endDate, pageable));
    }

    /**
     * 부적합품 관리(NCR) 목록/상세 조회 (getNcrById)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 목록/상세 조회 (getNcrById)", description = "부적합품 관리(NCR) GET 엔드포인트(/{id}) - 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping("/{id}")
    @PreAuthorize("@perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> getNcrById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getNcrById(id));
    }

    /**
     * 부적합품 관리(NCR) 목록/상세 조회 (getNcrByNumber)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 목록/상세 조회 (getNcrByNumber)", description = "부적합품 관리(NCR) GET 엔드포인트(/by-number/{ncrNumber}) - 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping("/by-number/{ncrNumber}")
    @PreAuthorize("@perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> getNcrByNumber(@PathVariable String ncrNumber) {
        return ResponseEntity.ok(service.getNcrByNumber(ncrNumber));
    }

    // =========================================================================
    // 2. NCR 등록, 수정 및 입고 연동
    // =========================================================================

    /**
     * 부적합품 관리(NCR) 신규 등록/제출 (createNcr)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 신규 등록/제출 (createNcr)", description = "부적합품 관리(NCR) POST 엔드포인트(/) - 권한: @perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping
    @PreAuthorize("@perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> createNcr(
            @Valid @RequestBody NcrCreateRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createNcr(req, username));
    }

    /**
     * 부적합품 관리(NCR) 신규 등록/제출 (createFromInbound)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 신규 등록/제출 (createFromInbound)", description = "부적합품 관리(NCR) POST 엔드포인트(/from-inbound/{inboundId}) - 권한: @perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/from-inbound/{inboundId}")
    @PreAuthorize("@perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> createFromInbound(
            @PathVariable Long inboundId,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createFromInbound(inboundId, username));
    }

    /**
     * 부적합품 관리(NCR) 수정/상태 전이 (updateNcr)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 수정/상태 전이 (updateNcr)", description = "부적합품 관리(NCR) PUT 엔드포인트(/{id}) - 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> updateNcr(
            @PathVariable Long id,
            @Valid @RequestBody NcrUpdateRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.updateNcr(id, req, username));
    }

    // =========================================================================
    // 3. 원인조사, 처리방안(Disposition) 및 격리상태 변경
    // =========================================================================

    /**
     * 부적합품 관리(NCR) 신규 등록/제출 (submitInvestigation)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 신규 등록/제출 (submitInvestigation)", description = "부적합품 관리(NCR) PATCH 엔드포인트(/{id}/investigation) - 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PatchMapping("/{id}/investigation")
    @PreAuthorize("@perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> submitInvestigation(
            @PathVariable Long id,
            @Valid @RequestBody NcrInvestigationRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.submitInvestigation(id, req, username));
    }

    /**
     * 부적합품 관리(NCR) 등록/처리 (decideDisposition)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 등록/처리 (decideDisposition)", description = "부적합품 관리(NCR) POST 엔드포인트(/{id}/disposition) - 권한: @perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/{id}/disposition")
    @PreAuthorize("@perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> decideDisposition(
            @PathVariable Long id,
            @Valid @RequestBody NcrDispositionRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.decideDisposition(id, req, username));
    }

    /**
     * 부적합품 관리(NCR) 수정/상태 전이 (updateQuarantine)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 수정/상태 전이 (updateQuarantine)", description = "부적합품 관리(NCR) PATCH 엔드포인트(/{id}/quarantine) - 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PatchMapping("/{id}/quarantine")
    @PreAuthorize("@perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> updateQuarantine(
            @PathVariable Long id,
            @Valid @RequestBody NcrQuarantineUpdateRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.updateQuarantine(id, req, username));
    }

    /**
     * 부적합품 관리(NCR) 등록/처리 (closeNcr)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 등록/처리 (closeNcr)", description = "부적합품 관리(NCR) POST 엔드포인트(/{id}/close) - 권한: @perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/{id}/close")
    @PreAuthorize("@perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NonConformanceReportResponse> closeNcr(
            @PathVariable Long id,
            @Valid @RequestBody NcrCloseRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.closeNcr(id, req, username));
    }

    // =========================================================================
    // 4. 출하 승인 게이트 적격성 검증 (Market Release Gate)
    // =========================================================================

    /**
     * 부적합품 관리(NCR) 조회 (checkReleaseEligibility)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 조회 (checkReleaseEligibility)", description = "부적합품 관리(NCR) GET 엔드포인트(/check-release-eligibility) - 권한: @perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping("/check-release-eligibility")
    @PreAuthorize("@perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<ReleaseEligibilityResponse> checkReleaseEligibility(
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) Long inboundId
    ) {
        return ResponseEntity.ok(service.checkReleaseEligibility(lotNumber, itemCode, inboundId));
    }

    // =========================================================================
    // 5. 조치 과제(Action Items) 서브 엔티티 관리
    // =========================================================================

    /**
     * 부적합품 관리(NCR) 신규 등록/제출 (addActionItem)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 신규 등록/제출 (addActionItem)", description = "부적합품 관리(NCR) POST 엔드포인트(/{id}/actions) - 권한: @perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/{id}/actions")
    @PreAuthorize("@perm.can('ncrManagement', 'CREATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NcrActionItemResponse> addActionItem(
            @PathVariable Long id,
            @Valid @RequestBody NcrActionItemRequest req,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addActionItem(id, req, username));
    }

    /**
     * 부적합품 관리(NCR) 부분 수정 (completeActionItem)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 부분 수정 (completeActionItem)", description = "부적합품 관리(NCR) PATCH 엔드포인트(/actions/{actionId}/complete) - 권한: @perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PatchMapping("/actions/{actionId}/complete")
    @PreAuthorize("@perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NcrActionItemResponse> completeActionItem(
            @PathVariable Long actionId,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.completeActionItem(actionId, username));
    }

    /**
     * 부적합품 관리(NCR) 부분 수정 (verifyActionItem)
     * - 주요 처리 흐름: 부적합품 관리(NCR) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "부적합품 관리(NCR) 부분 수정 (verifyActionItem)", description = "부적합품 관리(NCR) PATCH 엔드포인트(/actions/{actionId}/verify) - 권한: @perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PatchMapping("/actions/{actionId}/verify")
    @PreAuthorize("@perm.can('ncrManagement', 'APPROVE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<NcrActionItemResponse> verifyActionItem(
            @PathVariable Long actionId,
            @RequestParam VerificationResult result,
            @RequestParam(required = false) String notes,
            Authentication auth
    ) {
        String username = auth != null ? auth.getName() : "system";
        return ResponseEntity.ok(service.verifyActionItem(actionId, result, notes, username));
    }

    // ─── 취소 요청 · 승인 (4-5) ───

    @Operation(summary = "취소 요청 이력 조회")
    @GetMapping("/{id}/cancellation-requests")
    @PreAuthorize("@perm.can('ncrManagement', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<java.util.List<com.example.ims.entity.RecordCancellationRequest>> getCancellationHistory(
            @PathVariable Long id) {
        return ResponseEntity.ok(service.getCancellationHistory(id));
    }

    @Operation(summary = "취소 요청 (사유 필수)")
    @PostMapping("/{id}/cancellation-requests")
    @PreAuthorize("@perm.can('ncrManagement', 'UPDATE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<com.example.ims.entity.RecordCancellationRequest> requestCancellation(
            @PathVariable Long id, @RequestBody java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(service.requestCancellation(id, body.get("reason"), auth.getName()));
    }

    @Operation(summary = "취소 승인 (요청자·작성자 본인 불가)")
    @PostMapping("/{id}/cancellation-requests/{requestId}/approve")
    @PreAuthorize("hasAnyRole('QUALITY', 'RESPONSIBLE_SALES')")
    public ResponseEntity<NonConformanceReportResponse> approveCancellation(
            @PathVariable Long id, @PathVariable Long requestId,
            @RequestBody(required = false) java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.ok(service.approveCancellation(
                id, requestId, body == null ? null : body.get("comment"), auth.getName()));
    }

    @Operation(summary = "취소 반려 (의견 필수)")
    @PostMapping("/{id}/cancellation-requests/{requestId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES')")
    public ResponseEntity<com.example.ims.entity.RecordCancellationRequest> rejectCancellation(
            @PathVariable Long id, @PathVariable Long requestId,
            @RequestBody java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.ok(service.rejectCancellation(id, requestId, body.get("comment"), auth.getName()));
    }

    @Operation(summary = "조치과제 취소 요청 (사유 필수, 다른 직책자의 승인 필요)")
    @PostMapping("/actions/{actionId}/cancel")
    @PreAuthorize("@perm.can('ncrManagement', 'DELETE') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<com.example.ims.entity.RecordCancellationRequest> cancelActionItem(
            @PathVariable Long actionId, @RequestBody java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(service.requestActionItemCancel(actionId, body.get("reason"), auth.getName()));
    }
}
