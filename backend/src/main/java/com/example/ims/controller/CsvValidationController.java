package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.service.CsvValidationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 컴퓨터화 시스템 밸리데이션(CSV) 프로젝트, IQ/OQ/PQ 실행 판정 및 운영 가동(Go-Live)을 통제합니다.
 * [주요 역할] 프로토콜 실행 기록, 결함/잔여위험 관리, 미해결 Major/Critical 시 Go-Live 차단 및 3자 전자서명
 * [접근 권한/격리 정책] @perm.can('csvValidation', ...) 및 3자(SystemOwner/QA/CEO) 2차 인증 전자서명 필수
 * [연관 서비스/화면] CsvValidationService / CsvValidationPage.jsx
 */
@Tag(name = "04-컴퓨터화 시스템 밸리데이션(CSV)", description = "GAMP 5 / 21 CFR Part 11 기반 IQ/OQ/PQ 프로토콜 및 Go-Live 승인 게이트 API")
@RestController
@RequestMapping("/api/csv-validation")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("@perm.can('csvValidation', 'VIEW') and !@perm.isManufacturer()")
public class CsvValidationController {

    private final CsvValidationService csvService;

    // -------------------------------------------------------------------------
    // 0. KPI 지표
    // -------------------------------------------------------------------------

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 통계/KPI 조회 (getKpi)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 통계/KPI 조회 (getKpi)", description = "컴퓨터화 시스템 밸리데이션(CSV) GET 엔드포인트(/kpi) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/kpi")
    public ResponseEntity<CsvKpiResponse> getKpi() {
        return ResponseEntity.ok(csvService.getKpi());
    }

    // -------------------------------------------------------------------------
    // 1. Projects
    // -------------------------------------------------------------------------

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getAllProjects)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getAllProjects)", description = "컴퓨터화 시스템 밸리데이션(CSV) GET 엔드포인트(/projects) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/projects")
    public ResponseEntity<List<CsvProjectResponse>> getAllProjects() {
        return ResponseEntity.ok(csvService.getAllProjects());
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getProjectById)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getProjectById)", description = "컴퓨터화 시스템 밸리데이션(CSV) GET 엔드포인트(/projects/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/projects/{id}")
    public ResponseEntity<CsvProjectResponse> getProjectById(@PathVariable Long id) {
        return ResponseEntity.ok(csvService.getProjectById(id));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createProject)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createProject)", description = "컴퓨터화 시스템 밸리데이션(CSV) POST 엔드포인트(/projects) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/projects")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvProjectResponse> createProject(
            @Valid @RequestBody CsvProjectRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(csvService.createProject(req, username));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 수정/상태 전이 (updateProject)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 수정/상태 전이 (updateProject)", description = "컴퓨터화 시스템 밸리데이션(CSV) PUT 엔드포인트(/projects/{id}) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/projects/{id}")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvProjectResponse> updateProject(
            @PathVariable Long id,
            @Valid @RequestBody CsvProjectRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.ok(csvService.updateProject(id, req, username));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 삭제/복구 (deleteProject)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 삭제/복구 (deleteProject)", description = "컴퓨터화 시스템 밸리데이션(CSV) DELETE 엔드포인트(/projects/{id}) - 권한: @perm.can('csvValidation', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/projects/{id}")
    @PreAuthorize("@perm.can('csvValidation', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteProject(@PathVariable Long id) {
        csvService.deleteProject(id);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------
    // 2. Protocols
    // -------------------------------------------------------------------------

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getProtocolsByProjectId)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getProtocolsByProjectId)", description = "컴퓨터화 시스템 밸리데이션(CSV) GET 엔드포인트(/projects/{projectId}/protocols) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/projects/{projectId}/protocols")
    public ResponseEntity<List<CsvProtocolResponse>> getProtocolsByProjectId(@PathVariable Long projectId) {
        return ResponseEntity.ok(csvService.getProtocolsByProjectId(projectId));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createProtocol)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createProtocol)", description = "컴퓨터화 시스템 밸리데이션(CSV) POST 엔드포인트(/protocols) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/protocols")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvProtocolResponse> createProtocol(
            @Valid @RequestBody CsvProtocolRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(csvService.createProtocol(req, username));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 수정/상태 전이 (updateProtocol)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 수정/상태 전이 (updateProtocol)", description = "컴퓨터화 시스템 밸리데이션(CSV) PUT 엔드포인트(/protocols/{id}) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/protocols/{id}")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvProtocolResponse> updateProtocol(
            @PathVariable Long id,
            @Valid @RequestBody CsvProtocolRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.ok(csvService.updateProtocol(id, req, username));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 삭제/복구 (deleteProtocol)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 삭제/복구 (deleteProtocol)", description = "컴퓨터화 시스템 밸리데이션(CSV) DELETE 엔드포인트(/protocols/{id}) - 권한: @perm.can('csvValidation', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/protocols/{id}")
    @PreAuthorize("@perm.can('csvValidation', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteProtocol(@PathVariable Long id) {
        csvService.deleteProtocol(id);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------
    // 3. Defects
    // -------------------------------------------------------------------------

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getDefectsByProjectId)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getDefectsByProjectId)", description = "컴퓨터화 시스템 밸리데이션(CSV) GET 엔드포인트(/projects/{projectId}/defects) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/projects/{projectId}/defects")
    public ResponseEntity<List<CsvDefectResponse>> getDefectsByProjectId(@PathVariable Long projectId) {
        return ResponseEntity.ok(csvService.getDefectsByProjectId(projectId));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createDefect)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createDefect)", description = "컴퓨터화 시스템 밸리데이션(CSV) POST 엔드포인트(/defects) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/defects")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvDefectResponse> createDefect(
            @Valid @RequestBody CsvDefectRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(csvService.createDefect(req, username));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 수정/상태 전이 (updateDefect)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 수정/상태 전이 (updateDefect)", description = "컴퓨터화 시스템 밸리데이션(CSV) PUT 엔드포인트(/defects/{id}) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/defects/{id}")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvDefectResponse> updateDefect(
            @PathVariable Long id,
            @Valid @RequestBody CsvDefectRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.ok(csvService.updateDefect(id, req, username));
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 삭제/복구 (deleteDefect)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 삭제/복구 (deleteDefect)", description = "컴퓨터화 시스템 밸리데이션(CSV) DELETE 엔드포인트(/defects/{id}) - 권한: @perm.can('csvValidation', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/defects/{id}")
    @PreAuthorize("@perm.can('csvValidation', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteDefect(@PathVariable Long id) {
        csvService.deleteDefect(id);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------
    // 4. Go-Live Approval
    // -------------------------------------------------------------------------

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getGoLiveApproval)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 목록/상세 조회 (getGoLiveApproval)", description = "컴퓨터화 시스템 밸리데이션(CSV) GET 엔드포인트(/projects/{projectId}/go-live) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/projects/{projectId}/go-live")
    public ResponseEntity<CsvGoLiveResponse> getGoLiveApproval(@PathVariable Long projectId) {
        CsvGoLiveResponse response = csvService.getGoLiveApprovalByProjectId(projectId);
        return response != null ? ResponseEntity.ok(response) : ResponseEntity.noContent().build();
    }

    /**
     * 컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createOrUpdateGoLiveApproval)
     * - 주요 처리 흐름: 컴퓨터화 시스템 밸리데이션(CSV) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('csvValidation', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "컴퓨터화 시스템 밸리데이션(CSV) 신규 등록/제출 (createOrUpdateGoLiveApproval)", description = "컴퓨터화 시스템 밸리데이션(CSV) POST 엔드포인트(/go-live) - 권한: @perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/go-live")
    @PreAuthorize("@perm.can('csvValidation', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<CsvGoLiveResponse> createOrUpdateGoLiveApproval(
            @Valid @RequestBody CsvGoLiveRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "admin";
        return ResponseEntity.ok(csvService.createOrUpdateGoLiveApproval(req, username));
    }
}
