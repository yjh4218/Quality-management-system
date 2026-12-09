package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.DesignControlItem;
import com.example.ims.entity.DesignPhase;
import com.example.ims.entity.DesignProjectStatus;
import com.example.ims.entity.DesignReviewRecord;
import com.example.ims.service.DesignControlService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 📐 ISO 13485:2016 §7.3 / 21 CFR 820.30 의료기기 설계개발(Design Controls) 및 DHF REST API 컨트롤러
 */
/**
 * [기능 정의] 의료기기 설계 프로젝트의 단계별 산출물(DHF), 요구사항 추적 매트릭스(RTM) 및 게이트 심의를 관리합니다.
 * [주요 역할] 설계 입력/출력/V&V 항목 관리, 양방향 추적성 링크, 단계 게이트 승인 차단 가드
 * [접근 권한/격리 정책] @perm.can('designControls', ...) 기반 품질·의료기기·관리자 통제
 * [연관 서비스/화면] DesignControlService / DesignControlManagementPage.jsx
 */
@Tag(name = "04-설계개발 & DHF", description = "ISO 13485 §7.3 / 21 CFR 820.30 기반 6단계 설계개발, RTM 매트릭스 및 게이트 심의 API")
@RestController
@RequestMapping("/api/quality/design-controls")
@RequiredArgsConstructor
public class DesignControlController {

    private final DesignControlService service;

    // =========================================================================
    // 1. 설계 프로젝트 (Projects)
    // =========================================================================

    /**
     * 설계개발 & DHF 목록/상세 조회 (getProjects)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 목록/상세 조회 (getProjects)", description = "설계개발 & DHF GET 엔드포인트(/projects) - 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/projects")
    @PreAuthorize("@perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Page<DesignProjectResponse>> getProjects(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DesignPhase phase,
            @RequestParam(required = false) DesignProjectStatus status,
            @RequestParam(required = false) String dhfStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(service.getProjects(keyword, phase, status, dhfStatus, page, size));
    }

    /**
     * 설계개발 & DHF 목록/상세 조회 (getProjectById)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 목록/상세 조회 (getProjectById)", description = "설계개발 & DHF GET 엔드포인트(/projects/{id}) - 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/projects/{id}")
    @PreAuthorize("@perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<DesignProjectResponse> getProjectById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getProjectById(id));
    }

    /**
     * 설계개발 & DHF 신규 등록/제출 (createProject)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 신규 등록/제출 (createProject)", description = "설계개발 & DHF POST 엔드포인트(/projects) - 권한: @perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/projects")
    @PreAuthorize("@perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignProjectResponse> createProject(
            @Valid @RequestBody DesignProjectRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createProject(request, username));
    }

    /**
     * 설계개발 & DHF 수정/상태 전이 (updateProject)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 수정/상태 전이 (updateProject)", description = "설계개발 & DHF PUT 엔드포인트(/projects/{id}) - 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/projects/{id}")
    @PreAuthorize("@perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignProjectResponse> updateProject(
            @PathVariable Long id,
            @Valid @RequestBody DesignProjectRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateProject(id, request, username));
    }

    /**
     * 설계개발 & DHF 삭제/복구 (deleteProject)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 삭제/복구 (deleteProject)", description = "설계개발 & DHF DELETE 엔드포인트(/projects/{id}) - 권한: @perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/projects/{id}")
    @PreAuthorize("@perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteProject(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteProject(id, username);
        return ResponseEntity.noContent().build();
    }

    /**
     * 설계개발 & DHF 등록/처리 (advancePhase)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 등록/처리 (advancePhase)", description = "설계개발 & DHF POST 엔드포인트(/projects/{id}/phase) - 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/projects/{id}/phase")
    @PreAuthorize("@perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignProjectResponse> advancePhase(
            @PathVariable Long id,
            @RequestParam DesignPhase nextPhase,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.advancePhase(id, nextPhase, username));
    }

    /**
     * 설계개발 & DHF 통계/KPI 등록/처리 (updateDhfStatus)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 통계/KPI 등록/처리 (updateDhfStatus)", description = "설계개발 & DHF POST 엔드포인트(/projects/{id}/dhf-status) - 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/projects/{id}/dhf-status")
    @PreAuthorize("@perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignProjectResponse> updateDhfStatus(
            @PathVariable Long id,
            @RequestParam String dhfStatus,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateDhfStatus(id, dhfStatus, username));
    }

    // =========================================================================
    // 2. 설계통제 항목 및 추적성 (Items)
    // =========================================================================

    /**
     * 설계개발 & DHF 목록/상세 조회 (getControlItems)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 목록/상세 조회 (getControlItems)", description = "설계개발 & DHF GET 엔드포인트(/projects/{projectId}/items) - 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/projects/{projectId}/items")
    @PreAuthorize("@perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<List<DesignControlItem>> getControlItems(@PathVariable Long projectId) {
        return ResponseEntity.ok(service.getControlItems(projectId));
    }

    /**
     * 설계개발 & DHF 신규 등록/제출 (addControlItem)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 신규 등록/제출 (addControlItem)", description = "설계개발 & DHF POST 엔드포인트(/projects/{projectId}/items) - 권한: @perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/projects/{projectId}/items")
    @PreAuthorize("@perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignControlItem> addControlItem(
            @PathVariable Long projectId,
            @Valid @RequestBody DesignControlItemRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addControlItem(projectId, request, username));
    }

    /**
     * 설계개발 & DHF 수정/상태 전이 (updateControlItem)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 수정/상태 전이 (updateControlItem)", description = "설계개발 & DHF PUT 엔드포인트(/projects/{projectId}/items/{itemId}) - 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/projects/{projectId}/items/{itemId}")
    @PreAuthorize("@perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignControlItem> updateControlItem(
            @PathVariable Long projectId,
            @PathVariable Long itemId,
            @Valid @RequestBody DesignControlItemRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateControlItem(projectId, itemId, request, username));
    }

    /**
     * 설계개발 & DHF 삭제/복구 (deleteControlItem)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 삭제/복구 (deleteControlItem)", description = "설계개발 & DHF DELETE 엔드포인트(/projects/{projectId}/items/{itemId}) - 권한: @perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/projects/{projectId}/items/{itemId}")
    @PreAuthorize("@perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteControlItem(
            @PathVariable Long projectId,
            @PathVariable Long itemId,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteControlItem(projectId, itemId, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 3. 설계 심의 및 단계 게이트 (Reviews)
    // =========================================================================

    /**
     * 설계개발 & DHF 목록/상세 조회 (getReviewRecords)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 목록/상세 조회 (getReviewRecords)", description = "설계개발 & DHF GET 엔드포인트(/projects/{projectId}/reviews) - 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/projects/{projectId}/reviews")
    @PreAuthorize("@perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<List<DesignReviewRecord>> getReviewRecords(@PathVariable Long projectId) {
        return ResponseEntity.ok(service.getReviewRecords(projectId));
    }

    /**
     * 설계개발 & DHF 신규 등록/제출 (addReviewRecord)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 신규 등록/제출 (addReviewRecord)", description = "설계개발 & DHF POST 엔드포인트(/projects/{projectId}/reviews) - 권한: @perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/projects/{projectId}/reviews")
    @PreAuthorize("@perm.can('designControls', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignReviewRecord> addReviewRecord(
            @PathVariable Long projectId,
            @Valid @RequestBody DesignReviewRecordRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addReviewRecord(projectId, request, username));
    }

    /**
     * 설계개발 & DHF 수정/상태 전이 (updateReviewRecord)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 수정/상태 전이 (updateReviewRecord)", description = "설계개발 & DHF PUT 엔드포인트(/projects/{projectId}/reviews/{recordId}) - 권한: @perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/projects/{projectId}/reviews/{recordId}")
    @PreAuthorize("@perm.can('designControls', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DesignReviewRecord> updateReviewRecord(
            @PathVariable Long projectId,
            @PathVariable Long recordId,
            @Valid @RequestBody DesignReviewRecordRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateReviewRecord(projectId, recordId, request, username));
    }

    /**
     * 설계개발 & DHF 삭제/복구 (deleteReviewRecord)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 삭제/복구 (deleteReviewRecord)", description = "설계개발 & DHF DELETE 엔드포인트(/projects/{projectId}/reviews/{recordId}) - 권한: @perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/projects/{projectId}/reviews/{recordId}")
    @PreAuthorize("@perm.can('designControls', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteReviewRecord(
            @PathVariable Long projectId,
            @PathVariable Long recordId,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteReviewRecord(projectId, recordId, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 4. 요구사항 추적성 매트릭스 (RTM) & KPI
    // =========================================================================

    /**
     * 설계개발 & DHF 목록/상세 조회 (getTraceabilityMatrix)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 목록/상세 조회 (getTraceabilityMatrix)", description = "설계개발 & DHF GET 엔드포인트(/projects/{projectId}/traceability-matrix) - 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/projects/{projectId}/traceability-matrix")
    @PreAuthorize("@perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<List<DesignTraceabilityMatrixDto>> getTraceabilityMatrix(@PathVariable Long projectId) {
        return ResponseEntity.ok(service.getTraceabilityMatrix(projectId));
    }

    /**
     * 설계개발 & DHF 통계/KPI 조회 (getDesignKpis)
     * - 주요 처리 흐름: 설계개발 & DHF 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "설계개발 & DHF 통계/KPI 조회 (getDesignKpis)", description = "설계개발 & DHF GET 엔드포인트(/kpi) - 권한: @perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/kpi")
    @PreAuthorize("@perm.can('designControls', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<DesignKpiResponse> getDesignKpis() {
        return ResponseEntity.ok(service.getDesignKpis());
    }
}
