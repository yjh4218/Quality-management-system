package com.example.ims.controller;

import com.example.ims.dto.RiskAssessmentRequest;
import com.example.ims.dto.RiskAssessmentResponse;
import com.example.ims.dto.RiskHazardItemRequest;
import com.example.ims.dto.RiskKpiResponse;
import com.example.ims.entity.RiskHazardItem;
import com.example.ims.service.RiskAssessmentService;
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
 * ⚠️ ISO 14971:2019 위험관리 (Risk Management) REST API 컨트롤러
 * 의료기기 위해요인 식별, FMEA 통제 조치 및 잔여위험 평가를 제공합니다.
 */
/**
 * [기능 정의] ISO 14971 기반 의료기기/제품 위해요인 분석, FMEA 위험점수 산출 및 잔여위험 수용성 평가를 제공합니다.
 * [주요 역할] 위험평가 프로젝트·위해요인 항목 CRUD, 5×5 매트릭스 산출, 수용성 판정 보고
 * [접근 권한/격리 정책] @perm.can('riskManagement', ...) 기반 품질·의료기기·관리자 통제
 * [연관 서비스/화면] RiskAssessmentService / RiskManagementPage.jsx
 */
@Tag(name = "04-위험관리 (ISO 14971 FMEA)", description = "위해요인 3계층 모델 및 5×5 FMEA 대책 전/후 잔여위험 평가 API")
@RestController
@RequestMapping("/api/quality/risks")
@RequiredArgsConstructor
public class RiskAssessmentController {

    private final RiskAssessmentService service;

    // =========================================================================
    // 1. 위험성 평가 문서 (Risk Assessments)
    // =========================================================================

    /**
     * 위험관리 (ISO 14971 FMEA) 목록/상세 조회 (getAssessments)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 목록/상세 조회 (getAssessments)", description = "위험관리 (ISO 14971 FMEA) GET 엔드포인트(/) - 권한: @perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<Page<RiskAssessmentResponse>> getAssessments(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String targetFamily,
            @RequestParam(required = false) String riskPhase,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(service.getAssessments(keyword, targetFamily, riskPhase, status, page, size));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 목록/상세 조회 (getAssessmentById)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 목록/상세 조회 (getAssessmentById)", description = "위험관리 (ISO 14971 FMEA) GET 엔드포인트(/{id}) - 권한: @perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/{id}")
    @PreAuthorize("@perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<RiskAssessmentResponse> getAssessmentById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getAssessmentById(id));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 신규 등록/제출 (createAssessment)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 신규 등록/제출 (createAssessment)", description = "위험관리 (ISO 14971 FMEA) POST 엔드포인트(/) - 권한: @perm.can('riskManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('riskManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<RiskAssessmentResponse> createAssessment(
            @Valid @RequestBody RiskAssessmentRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAssessment(request, username));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 수정/상태 전이 (updateAssessment)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 수정/상태 전이 (updateAssessment)", description = "위험관리 (ISO 14971 FMEA) PUT 엔드포인트(/{id}) - 권한: @perm.can('riskManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('riskManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<RiskAssessmentResponse> updateAssessment(
            @PathVariable Long id,
            @Valid @RequestBody RiskAssessmentRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateAssessment(id, request, username));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 삭제/복구 (deleteAssessment)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 삭제/복구 (deleteAssessment)", description = "위험관리 (ISO 14971 FMEA) DELETE 엔드포인트(/{id}) - 권한: @perm.can('riskManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('riskManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteAssessment(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteAssessment(id, username);
        return ResponseEntity.noContent().build();
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 수정/상태 전이 (approveAssessment)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 수정/상태 전이 (approveAssessment)", description = "위험관리 (ISO 14971 FMEA) POST 엔드포인트(/{id}/approve) - 권한: @perm.can('riskManagement', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/{id}/approve")
    @PreAuthorize("@perm.can('riskManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<RiskAssessmentResponse> approveAssessment(
            @PathVariable Long id,
            @RequestParam(required = false) String approver,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.approveAssessment(id, approver, username));
    }

    // =========================================================================
    // 2. 위해요인 및 FMEA 위험 통제 조치 (Hazard Items)
    // =========================================================================

    /**
     * 위험관리 (ISO 14971 FMEA) 목록/상세 조회 (getHazardItems)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 목록/상세 조회 (getHazardItems)", description = "위험관리 (ISO 14971 FMEA) GET 엔드포인트(/{id}/hazards) - 권한: @perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/{id}/hazards")
    @PreAuthorize("@perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<RiskHazardItem>> getHazardItems(@PathVariable Long id) {
        return ResponseEntity.ok(service.getHazardItems(id));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 신규 등록/제출 (addHazardItem)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 신규 등록/제출 (addHazardItem)", description = "위험관리 (ISO 14971 FMEA) POST 엔드포인트(/{id}/hazards) - 권한: @perm.can('riskManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/{id}/hazards")
    @PreAuthorize("@perm.can('riskManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<RiskHazardItem> addHazardItem(
            @PathVariable Long id,
            @Valid @RequestBody RiskHazardItemRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addHazardItem(id, request, username));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 수정/상태 전이 (updateHazardItem)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 수정/상태 전이 (updateHazardItem)", description = "위험관리 (ISO 14971 FMEA) PUT 엔드포인트(/{id}/hazards/{hazardId}) - 권한: @perm.can('riskManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}/hazards/{hazardId}")
    @PreAuthorize("@perm.can('riskManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<RiskHazardItem> updateHazardItem(
            @PathVariable Long id,
            @PathVariable Long hazardId,
            @Valid @RequestBody RiskHazardItemRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateHazardItem(id, hazardId, request, username));
    }

    /**
     * 위험관리 (ISO 14971 FMEA) 삭제/복구 (deleteHazardItem)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 삭제/복구 (deleteHazardItem)", description = "위험관리 (ISO 14971 FMEA) DELETE 엔드포인트(/{id}/hazards/{hazardId}) - 권한: @perm.can('riskManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}/hazards/{hazardId}")
    @PreAuthorize("@perm.can('riskManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteHazardItem(
            @PathVariable Long id,
            @PathVariable Long hazardId,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteHazardItem(id, hazardId, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 3. 종합 KPI 및 FMEA 5x5 매트릭스 지표
    // =========================================================================

    /**
     * 위험관리 (ISO 14971 FMEA) 통계/KPI 조회 (getKpiMetrics)
     * - 주요 처리 흐름: 위험관리 (ISO 14971 FMEA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('riskManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "위험관리 (ISO 14971 FMEA) 통계/KPI 조회 (getKpiMetrics)", description = "위험관리 (ISO 14971 FMEA) GET 엔드포인트(/kpi) - 권한: @perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/kpi")
    @PreAuthorize("@perm.can('riskManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<RiskKpiResponse> getKpiMetrics() {
        return ResponseEntity.ok(service.getKpiMetrics());
    }
}
