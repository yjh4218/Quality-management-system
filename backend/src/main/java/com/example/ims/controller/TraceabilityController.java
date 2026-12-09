package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.service.TraceabilityService;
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

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 🌐 외부연계 및 양방향 추적성 관리 REST Controller
 * ISO 13485:2016 §7.5.8 / ISO 22716:2007 §8.3 / 21 CFR 820.65 / 820.120
 * DEC-02: ERP/WMS 수기 대사 지원
 */
/**
 * [기능 정의] 원자재→반제품→완제품→출하까지 양방향 LOT 추적성 매트릭스, UDI 바코드 및 외부 연계를 관리합니다.
 * [주요 역할] Forward/Backward 추적성 트리 조회, GS1 바코드 관리, ERP/WMS 대사 실행 로그 관리
 * [접근 권한/격리 정책] @perm.can('traceabilityManagement', ...) 기반 품질·관리자 통제
 * [연관 서비스/화면] TraceabilityService / TraceabilityManagementPage.jsx
 */
@Tag(name = "04-전공정 추적성 & GS1 UDI", description = "ISO 13485 §7.5.8 / 21 CFR 820.65 기반 LOT 양방향 추적, 바코드 및 ERP/WMS 대사 API")
@RestController
@RequestMapping("/api/traceability")
@RequiredArgsConstructor
public class TraceabilityController {

    private final TraceabilityService service;

    // =========================================================================
    // 0. KPI 요약 지표
    // =========================================================================

    /**
     * 전공정 추적성 & GS1 UDI 통계/KPI 조회 (getTraceabilityKpis)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 통계/KPI 조회 (getTraceabilityKpis)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/kpis) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/kpis")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<TraceabilityKpiResponse> getTraceabilityKpis() {
        return ResponseEntity.ok(service.getTraceabilityKpis());
    }

    // =========================================================================
    // 1. 배치/LOT 마스터
    // =========================================================================

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (searchBatches)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (searchBatches)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/batches) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/batches")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Page<TraceabilityBatchResponse>> searchBatches(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BatchStage batchStage,
            @RequestParam(required = false) TraceabilityQualityStatus qualityStatus,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Pageable pageable = PageRequest.of(page, size);
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(service.searchBatches(keyword, batchStage, qualityStatus, pageable));
        }
        return ResponseEntity.ok(service.searchBatches(keyword, batchStage, qualityStatus, startDate, endDate, pageable));
    }

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (getBatchById)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (getBatchById)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/batches/{id}) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/batches/{id}")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<TraceabilityBatchResponse> getBatchById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getBatchById(id));
    }

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (getBatchByNumber)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (getBatchByNumber)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/batches/number/{batchNumber}) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/batches/number/{batchNumber}")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<TraceabilityBatchResponse> getBatchByNumber(@PathVariable String batchNumber) {
        return ResponseEntity.ok(service.getBatchByNumber(batchNumber));
    }

    /**
     * 전공정 추적성 & GS1 UDI 신규 등록/제출 (createBatch)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 신규 등록/제출 (createBatch)", description = "전공정 추적성 & GS1 UDI POST 엔드포인트(/batches) - 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/batches")
    @PreAuthorize("@perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<TraceabilityBatchResponse> createBatch(
            @Valid @RequestBody TraceabilityBatchRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBatch(request, username));
    }

    /**
     * 전공정 추적성 & GS1 UDI 수정/상태 전이 (updateBatch)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 수정/상태 전이 (updateBatch)", description = "전공정 추적성 & GS1 UDI PUT 엔드포인트(/batches/{id}) - 권한: @perm.can('traceabilityManagement', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/batches/{id}")
    @PreAuthorize("@perm.can('traceabilityManagement', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<TraceabilityBatchResponse> updateBatch(
            @PathVariable Long id,
            @Valid @RequestBody TraceabilityBatchRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateBatch(id, request, username));
    }

    /**
     * 전공정 추적성 & GS1 UDI 삭제/복구 (deleteBatch)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 삭제/복구 (deleteBatch)", description = "전공정 추적성 & GS1 UDI DELETE 엔드포인트(/batches/{id}) - 권한: @perm.can('traceabilityManagement', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/batches/{id}")
    @PreAuthorize("@perm.can('traceabilityManagement', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteBatch(@PathVariable Long id, Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteBatch(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 2. 투입 연결 관계 (Links)
    // =========================================================================

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (getLinksForBatch)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (getLinksForBatch)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/links) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/links")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<List<TraceabilityLinkResponse>> getLinksForBatch(
            @RequestParam String batchNumber) {
        return ResponseEntity.ok(service.getLinksForBatch(batchNumber));
    }

    /**
     * 전공정 추적성 & GS1 UDI 신규 등록/제출 (createLink)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 신규 등록/제출 (createLink)", description = "전공정 추적성 & GS1 UDI POST 엔드포인트(/links) - 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/links")
    @PreAuthorize("@perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<TraceabilityLinkResponse> createLink(
            @Valid @RequestBody TraceabilityLinkRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createLink(request, username));
    }

    /**
     * 전공정 추적성 & GS1 UDI 삭제/복구 (deleteLink)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 삭제/복구 (deleteLink)", description = "전공정 추적성 & GS1 UDI DELETE 엔드포인트(/links/{id}) - 권한: @perm.can('traceabilityManagement', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/links/{id}")
    @PreAuthorize("@perm.can('traceabilityManagement', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteLink(@PathVariable Long id, Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteLink(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 3. 양방향 추적성 매트릭스 탐색
    // =========================================================================

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (getBidirectionalTraceability)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (getBidirectionalTraceability)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/matrix) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/matrix")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<TraceabilityMatrixResponse> getBidirectionalTraceability(
            @RequestParam String batchNumber,
            @RequestParam(required = false, defaultValue = "BOTH") String direction) {
        return ResponseEntity.ok(service.getBidirectionalTraceability(batchNumber, direction));
    }

    // =========================================================================
    // 4. 외부 시스템 연동 및 수기 대사 (DEC-02)
    // =========================================================================

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (searchIntegrationLogs)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (searchIntegrationLogs)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/integrations) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/integrations")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Page<ExternalIntegrationResponse>> searchIntegrationLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) IntegrationSystemType systemType,
            @RequestParam(required = false) IntegrationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(service.searchIntegrationLogs(keyword, systemType, status, pageable));
    }

    /**
     * 전공정 추적성 & GS1 UDI 신규 등록/제출 (createIntegrationLog)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 신규 등록/제출 (createIntegrationLog)", description = "전공정 추적성 & GS1 UDI POST 엔드포인트(/integrations) - 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/integrations")
    @PreAuthorize("@perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ExternalIntegrationResponse> createIntegrationLog(
            @Valid @RequestBody ExternalIntegrationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createIntegrationLog(request, username));
    }

    /**
     * 전공정 추적성 & GS1 UDI 등록/처리 (reconcileLog)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 등록/처리 (reconcileLog)", description = "전공정 추적성 & GS1 UDI POST 엔드포인트(/integrations/{id}/reconcile) - 권한: @perm.can('traceabilityManagement', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/integrations/{id}/reconcile")
    @PreAuthorize("@perm.can('traceabilityManagement', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ExternalIntegrationResponse> reconcileLog(
            @PathVariable Long id,
            @Valid @RequestBody ReconciliationActionRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.reconcileLog(id, request, username));
    }

    // =========================================================================
    // 5. GS1 UDI 바코드 및 QR 코드 식별
    // =========================================================================

    /**
     * 전공정 추적성 & GS1 UDI 목록/상세 조회 (searchBarcodes)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 목록/상세 조회 (searchBarcodes)", description = "전공정 추적성 & GS1 UDI GET 엔드포인트(/barcodes) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/barcodes")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Page<BarcodeRecordResponse>> searchBarcodes(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BarcodeType barcodeType,
            @RequestParam(required = false) BarcodeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(service.searchBarcodes(keyword, barcodeType, status, pageable));
    }

    /**
     * 전공정 추적성 & GS1 UDI 등록/처리 (issueBarcode)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 등록/처리 (issueBarcode)", description = "전공정 추적성 & GS1 UDI POST 엔드포인트(/barcodes) - 권한: @perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/barcodes")
    @PreAuthorize("@perm.can('traceabilityManagement', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<BarcodeRecordResponse> issueBarcode(
            @Valid @RequestBody BarcodeIssueRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.issueBarcode(request, username));
    }

    /**
     * 전공정 추적성 & GS1 UDI 등록/처리 (incrementBarcodePrint)
     * - 주요 처리 흐름: 전공정 추적성 & GS1 UDI 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전공정 추적성 & GS1 UDI 등록/처리 (incrementBarcodePrint)", description = "전공정 추적성 & GS1 UDI POST 엔드포인트(/barcodes/{id}/print) - 권한: @perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @PostMapping("/barcodes/{id}/print")
    @PreAuthorize("@perm.can('traceabilityManagement', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<BarcodeRecordResponse> incrementBarcodePrint(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.incrementBarcodePrint(id, username));
    }
}
