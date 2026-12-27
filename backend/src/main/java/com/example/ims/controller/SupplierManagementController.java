package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.service.SupplierManagementService;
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
 * 🏭 공급업체 및 위탁제조 관리 REST Controller
 * ISO 13485:2016 §4.1.5, §7.4 / ISO 22716:2007 §12 / 21 CFR 820.50
 */
/**
 * [기능 정의] 승인 공급업체 목록(ASL), 4대 영역 종합평가 및 법적 품질협약(QAA) 체결 현황을 관리합니다.
 * [주요 역할] 공급업체 적격성 등록/갱신, 4대 영역 평가 점수 산출, QAA 문서/보존기한 관리
 * [접근 권한/격리 정책] @perm.can('supplierManagement', ...) 기반 품질·관리자 권한 통제
 * [연관 서비스/화면] SupplierManagementService / SupplierManagementPage.jsx
 */
@Tag(name = "03-공급업체·위탁제조 적격성(ASL/QAA)", description = "ISO 13485 §7.4 / ISO 22716 §12 기반 공급업체 적격성 평가 및 품질협약(QAA) API")
@RestController
@RequestMapping("/api/quality/suppliers")
@RequiredArgsConstructor
public class SupplierManagementController {

    private final SupplierManagementService service;

    // =========================================================================
    // 1. 공급업체 품질 적격성 마스터 (ASL)
    // =========================================================================

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (searchQualifications)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (searchQualifications)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/qualifications) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/qualifications")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<Page<SupplierQualificationResponse>> searchQualifications(
            @RequestParam(required = false) SupplierApprovalStatus status,
            @RequestParam(required = false) SupplierGrade grade,
            @RequestParam(required = false) SupplierType type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(service.searchQualifications(status, grade, type, keyword, pageable));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (getQualificationById)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (getQualificationById)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/qualifications/{id}) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/qualifications/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierQualificationResponse> getQualificationById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getQualificationById(id));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 신규 등록/제출 (createQualification)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 신규 등록/제출 (createQualification)", description = "공급업체·위탁제조 적격성(ASL/QAA) POST 엔드포인트(/qualifications) - 권한: @perm.can('supplierManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/qualifications")
    @PreAuthorize("@perm.can('supplierManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierQualificationResponse> createQualification(
            @Valid @RequestBody SupplierQualificationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createQualification(request, username));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 수정/상태 전이 (updateQualification)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 수정/상태 전이 (updateQualification)", description = "공급업체·위탁제조 적격성(ASL/QAA) PUT 엔드포인트(/qualifications/{id}) - 권한: @perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/qualifications/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierQualificationResponse> updateQualification(
            @PathVariable Long id,
            @Valid @RequestBody SupplierQualificationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateQualification(id, request, username));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 삭제/복구 (deleteQualification)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 삭제/복구 (deleteQualification)", description = "공급업체·위탁제조 적격성(ASL/QAA) DELETE 엔드포인트(/qualifications/{id}) - 권한: @perm.can('supplierManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/qualifications/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteQualification(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteQualification(id, username);
        return ResponseEntity.noContent().build();
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 통계/KPI 등록/처리 (transitionStatus)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 통계/KPI 등록/처리 (transitionStatus)", description = "공급업체·위탁제조 적격성(ASL/QAA) POST 엔드포인트(/qualifications/{id}/status) - 권한: @perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/qualifications/{id}/status")
    @PreAuthorize("@perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierQualificationResponse> transitionStatus(
            @PathVariable Long id,
            @RequestParam SupplierApprovalStatus status,
            @RequestParam(required = false) String approvedBy,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.transitionStatus(id, status, approvedBy, username));
    }

    // =========================================================================
    // 2. 공급업체 정기 종합평가 (Supplier Performance Evaluations)
    // =========================================================================

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (searchEvaluations)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (searchEvaluations)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/evaluations) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/evaluations")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<Page<SupplierEvaluationResponse>> searchEvaluations(
            @RequestParam(required = false) Long qualificationId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) EvaluationPeriod period,
            @RequestParam(required = false) SupplierGrade grade,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(service.searchEvaluations(qualificationId, year, period, grade, keyword, pageable));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (getEvaluationsByQualificationId)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (getEvaluationsByQualificationId)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/qualifications/{id}/evaluations) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/qualifications/{id}/evaluations")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<SupplierEvaluationResponse>> getEvaluationsByQualificationId(@PathVariable Long id) {
        return ResponseEntity.ok(service.getEvaluationsByQualificationId(id));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 신규 등록/제출 (createEvaluation)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 신규 등록/제출 (createEvaluation)", description = "공급업체·위탁제조 적격성(ASL/QAA) POST 엔드포인트(/evaluations) - 권한: @perm.can('supplierManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/evaluations")
    @PreAuthorize("@perm.can('supplierManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierEvaluationResponse> createEvaluation(
            @Valid @RequestBody SupplierEvaluationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createEvaluation(request, username));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 수정/상태 전이 (updateEvaluation)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 수정/상태 전이 (updateEvaluation)", description = "공급업체·위탁제조 적격성(ASL/QAA) PUT 엔드포인트(/evaluations/{id}) - 권한: @perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/evaluations/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierEvaluationResponse> updateEvaluation(
            @PathVariable Long id,
            @Valid @RequestBody SupplierEvaluationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateEvaluation(id, request, username));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 삭제/복구 (deleteEvaluation)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 삭제/복구 (deleteEvaluation)", description = "공급업체·위탁제조 적격성(ASL/QAA) DELETE 엔드포인트(/evaluations/{id}) - 권한: @perm.can('supplierManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/evaluations/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteEvaluation(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteEvaluation(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 3. 품질협약서 (Quality Assurance Agreement - QAA)
    // =========================================================================

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (searchAgreements)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (searchAgreements)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/agreements) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/agreements")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<Page<QualityAgreementResponse>> searchAgreements(
            @RequestParam(required = false) AgreementStatus status,
            @RequestParam(required = false) AgreementType type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(service.searchAgreements(status, type, keyword, pageable));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (getAgreementById)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 목록/상세 조회 (getAgreementById)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/agreements/{id}) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/agreements/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<QualityAgreementResponse> getAgreementById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getAgreementById(id));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 신규 등록/제출 (createAgreement)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 신규 등록/제출 (createAgreement)", description = "공급업체·위탁제조 적격성(ASL/QAA) POST 엔드포인트(/agreements) - 권한: @perm.can('supplierManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/agreements")
    @PreAuthorize("@perm.can('supplierManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<QualityAgreementResponse> createAgreement(
            @Valid @RequestBody QualityAgreementRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAgreement(request, username));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 수정/상태 전이 (updateAgreement)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 수정/상태 전이 (updateAgreement)", description = "공급업체·위탁제조 적격성(ASL/QAA) PUT 엔드포인트(/agreements/{id}) - 권한: @perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/agreements/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<QualityAgreementResponse> updateAgreement(
            @PathVariable Long id,
            @Valid @RequestBody QualityAgreementRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateAgreement(id, request, username));
    }

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 삭제/복구 (deleteAgreement)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 삭제/복구 (deleteAgreement)", description = "공급업체·위탁제조 적격성(ASL/QAA) DELETE 엔드포인트(/agreements/{id}) - 권한: @perm.can('supplierManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/agreements/{id}")
    @PreAuthorize("@perm.can('supplierManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteAgreement(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteAgreement(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 4. 공급업체 관리 6대 핵심 KPI 통계 단일 쿼리 집계
    // =========================================================================

    /**
     * 공급업체·위탁제조 적격성(ASL/QAA) 통계/KPI 조회 (getSupplierKpis)
     * - 주요 처리 흐름: 공급업체·위탁제조 적격성(ASL/QAA) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('supplierManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "공급업체·위탁제조 적격성(ASL/QAA) 통계/KPI 조회 (getSupplierKpis)", description = "공급업체·위탁제조 적격성(ASL/QAA) GET 엔드포인트(/kpi) - 권한: @perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/kpi")
    @PreAuthorize("@perm.can('supplierManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<SupplierKpiResponse> getSupplierKpis() {
        return ResponseEntity.ok(service.getSupplierKpis());
    }
}
