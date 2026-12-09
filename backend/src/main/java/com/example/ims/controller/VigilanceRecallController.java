package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.RecallStatus;
import com.example.ims.entity.VigilanceSubmissionStatus;
import com.example.ims.service.VigilanceRecallService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 중대 이상사례의 규제기관 보고(Vigilance)와 제품 회수(Recall) 계획·실적·종결을 관리합니다.
 * [주요 역할] 국가별 법정 기한 자동 산출, 출고=회수+격리+폐기+미회수 100% 대사 불일치 종결 차단
 * [접근 권한/격리 정책] @perm.can('vigilanceRecallManagement', ...) 기반 품질·의료기기·관리자 통제
 * [연관 서비스/화면] VigilanceRecallService / VigilanceRecallManagementPage.jsx
 */
@Tag(name = "04-규제보고(Vigilance) & 제품 회수", description = "MFDS/FDA/EU MDR 법정보고 기한 산출 및 회수(Recall) 100% 수량 대사 API")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class VigilanceRecallController {

    private final VigilanceRecallService service;

    // =========================================================================
    // 1. KPI 지표
    // =========================================================================

    /**
     * 규제보고(Vigilance) & 제품 회수 통계/KPI 조회 (getKpiSummary)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 통계/KPI 조회 (getKpiSummary)", description = "규제보고(Vigilance) & 제품 회수 GET 엔드포인트(/vigilance-recall/kpi) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    @GetMapping("/vigilance-recall/kpi")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    public ResponseEntity<VigilanceRecallKpiResponse> getKpiSummary() {
        return ResponseEntity.ok(service.getKpiMetrics());
    }

    // =========================================================================
    // 2. 규제보고 (Vigilance) Endpoints
    // =========================================================================

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getAllVigilanceReports)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getAllVigilanceReports)", description = "규제보고(Vigilance) & 제품 회수 GET 엔드포인트(/vigilance) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    @GetMapping("/vigilance")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    public ResponseEntity<List<VigilanceReportResponse>> getAllVigilanceReports(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(service.getAllVigilanceReports());
        }
        return ResponseEntity.ok(service.getAllVigilanceReports(startDate, endDate));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getVigilanceReport)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getVigilanceReport)", description = "규제보고(Vigilance) & 제품 회수 GET 엔드포인트(/vigilance/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    @GetMapping("/vigilance/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    public ResponseEntity<VigilanceReportResponse> getVigilanceReport(@PathVariable Long id) {
        return ResponseEntity.ok(service.getVigilanceReport(id));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 신규 등록/제출 (createVigilanceReport)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 신규 등록/제출 (createVigilanceReport)", description = "규제보고(Vigilance) & 제품 회수 POST 엔드포인트(/vigilance) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PostMapping("/vigilance")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<VigilanceReportResponse> createVigilanceReport(
            @Valid @RequestBody VigilanceReportRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createVigilanceReport(req, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 수정/상태 전이 (updateVigilanceReport)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 수정/상태 전이 (updateVigilanceReport)", description = "규제보고(Vigilance) & 제품 회수 PUT 엔드포인트(/vigilance/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PutMapping("/vigilance/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<VigilanceReportResponse> updateVigilanceReport(
            @PathVariable Long id,
            @Valid @RequestBody VigilanceReportRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateVigilanceReport(id, req, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 신규 등록/제출 (submitVigilanceReport)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 신규 등록/제출 (submitVigilanceReport)", description = "규제보고(Vigilance) & 제품 회수 POST 엔드포인트(/vigilance/{id}/submit) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PostMapping("/vigilance/{id}/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<VigilanceReportResponse> submitVigilanceReport(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        String submissionNumber = (String) body.get("authoritySubmissionNumber");
        String dateStr = (String) body.get("submissionDate");
        LocalDate submissionDate = dateStr != null && !dateStr.isBlank() ? LocalDate.parse(dateStr) : LocalDate.now();

        return ResponseEntity.ok(service.submitVigilanceReport(id, submissionNumber, submissionDate, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 통계/KPI 등록/처리 (transitionVigilanceStatus)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 통계/KPI 등록/처리 (transitionVigilanceStatus)", description = "규제보고(Vigilance) & 제품 회수 POST 엔드포인트(/vigilance/{id}/status) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PostMapping("/vigilance/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<VigilanceReportResponse> transitionVigilanceStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        VigilanceSubmissionStatus targetStatus = VigilanceSubmissionStatus.valueOf(body.get("status"));
        return ResponseEntity.ok(service.transitionVigilanceStatus(id, targetStatus, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 삭제/복구 (deleteVigilanceReport)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'DEVICE') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 삭제/복구 (deleteVigilanceReport)", description = "규제보고(Vigilance) & 제품 회수 DELETE 엔드포인트(/vigilance/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'DEVICE') or hasAuthority('MANAGE_VIGILANCE')")
    @DeleteMapping("/vigilance/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'DEVICE') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<Void> deleteVigilanceReport(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteVigilanceReport(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 3. 제품 회수 (Product Recall) Endpoints
    // =========================================================================

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getAllRecalls)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getAllRecalls)", description = "규제보고(Vigilance) & 제품 회수 GET 엔드포인트(/recalls) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    @GetMapping("/recalls")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    public ResponseEntity<List<ProductRecallResponse>> getAllRecalls(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(service.getAllRecalls());
        }
        return ResponseEntity.ok(service.getAllRecalls(startDate, endDate));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getRecall)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (getRecall)", description = "규제보고(Vigilance) & 제품 회수 GET 엔드포인트(/recalls/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    @GetMapping("/recalls/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('VIEW_VIGILANCE')")
    public ResponseEntity<ProductRecallResponse> getRecall(@PathVariable Long id) {
        return ResponseEntity.ok(service.getRecall(id));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (createRecall)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (createRecall)", description = "규제보고(Vigilance) & 제품 회수 POST 엔드포인트(/recalls) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PostMapping("/recalls")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<ProductRecallResponse> createRecall(
            @Valid @RequestBody ProductRecallRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRecall(req, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (updateRecall)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (updateRecall)", description = "규제보고(Vigilance) & 제품 회수 PUT 엔드포인트(/recalls/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PutMapping("/recalls/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<ProductRecallResponse> updateRecall(
            @PathVariable Long id,
            @Valid @RequestBody ProductRecallRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateRecall(id, req, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 수정/상태 전이 (updateReconciliation)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 수정/상태 전이 (updateReconciliation)", description = "규제보고(Vigilance) & 제품 회수 PUT 엔드포인트(/recalls/{id}/reconciliation) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PutMapping("/recalls/{id}/reconciliation")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<ProductRecallResponse> updateReconciliation(
            @PathVariable Long id,
            @Valid @RequestBody RecallReconciliationRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateReconciliation(id, req, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 통계/KPI 등록/처리 (transitionRecallStatus)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 통계/KPI 등록/처리 (transitionRecallStatus)", description = "규제보고(Vigilance) & 제품 회수 POST 엔드포인트(/recalls/{id}/status) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    @PostMapping("/recalls/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'DEVICE', 'USER') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<ProductRecallResponse> transitionRecallStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        RecallStatus targetStatus = RecallStatus.valueOf(body.get("status"));
        String notes = body.get("closureSummary");
        return ResponseEntity.ok(service.transitionRecallStatus(id, targetStatus, notes, username));
    }

    /**
     * 규제보고(Vigilance) & 제품 회수 목록/상세 조회 (deleteRecall)
     * - 주요 처리 흐름: 규제보고(Vigilance) & 제품 회수 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'DEVICE') or hasAuthority('MANAGE_VIGILANCE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "규제보고(Vigilance) & 제품 회수 목록/상세 조회 (deleteRecall)", description = "규제보고(Vigilance) & 제품 회수 DELETE 엔드포인트(/recalls/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'DEVICE') or hasAuthority('MANAGE_VIGILANCE')")
    @DeleteMapping("/recalls/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'DEVICE') or hasAuthority('MANAGE_VIGILANCE')")
    public ResponseEntity<Void> deleteRecall(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteRecall(id, username);
        return ResponseEntity.noContent().build();
    }
}
