package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.EnvironmentalArea;
import com.example.ims.service.FacilityService;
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
 * [기능 정의] 제조 설비·계측기 등록, 교정 주기/결과(PASS/FAIL 격리), PM 이력 및 청정환경 데이터를 관리합니다.
 * [주요 역할] 교정 불합격 시 OUT_OF_SERVICE 자동 격리, Grade C/D 온습도/차압/미생물 기준 초과 경보
 * [접근 권한/격리 정책] @perm.can('facilityManagement', ...) 기반 품질·관리자 권한 통제
 * [연관 서비스/화면] FacilityService / FacilityManagementPage.jsx
 */
@Tag(name = "04-시설·설비 교정 및 청정환경", description = "ISO 13485 §7.6 / §6.4 기반 장비 마스터, KOLAS 교정, 예방보전(PM) 및 청정실 모니터링 API")
@RestController
@RequestMapping("/api/facilities")
@RequiredArgsConstructor
public class FacilityController {

    private final FacilityService facilityService;

    // =========================================================================
    // KPI
    // =========================================================================

    /**
     * 시설·설비 교정 및 청정환경 통계/KPI 조회 (getFacilityKpi)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 통계/KPI 조회 (getFacilityKpi)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/kpi) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/kpi")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<FacilityKpiResponse> getFacilityKpi() {
        return ResponseEntity.ok(facilityService.getFacilityKpi());
    }

    // =========================================================================
    // 1. 장비/설비 (Equipment)
    // =========================================================================

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getAllEquipments)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getAllEquipments)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/equipments) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/equipments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<List<EquipmentResponse>> getAllEquipments() {
        return ResponseEntity.ok(facilityService.getAllEquipments());
    }

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getEquipmentById)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getEquipmentById)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/equipments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/equipments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<EquipmentResponse> getEquipmentById(@PathVariable Long id) {
        return ResponseEntity.ok(facilityService.getEquipmentById(id));
    }

    /**
     * 시설·설비 교정 및 청정환경 신규 등록/제출 (createEquipment)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 신규 등록/제출 (createEquipment)", description = "시설·설비 교정 및 청정환경 POST 엔드포인트(/equipments) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PostMapping("/equipments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<EquipmentResponse> createEquipment(
            @Valid @RequestBody EquipmentRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(facilityService.createEquipment(req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 수정/상태 전이 (updateEquipment)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 수정/상태 전이 (updateEquipment)", description = "시설·설비 교정 및 청정환경 PUT 엔드포인트(/equipments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PutMapping("/equipments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<EquipmentResponse> updateEquipment(
            @PathVariable Long id,
            @Valid @RequestBody EquipmentRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(facilityService.updateEquipment(id, req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 삭제/복구 (deleteEquipment)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 삭제/복구 (deleteEquipment)", description = "시설·설비 교정 및 청정환경 DELETE 엔드포인트(/equipments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @DeleteMapping("/equipments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteEquipment(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        facilityService.deleteEquipment(id, username);
        return ResponseEntity.ok(Map.of("message", "장비가 정상적으로 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 2. 교정 이력 (Calibration Records)
    // =========================================================================

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getAllCalibrationRecords)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getAllCalibrationRecords)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/calibrations) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/calibrations")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<List<CalibrationRecordResponse>> getAllCalibrationRecords() {
        return ResponseEntity.ok(facilityService.getAllCalibrationRecords());
    }

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getCalibrationRecordById)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getCalibrationRecordById)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/calibrations/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/calibrations/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<CalibrationRecordResponse> getCalibrationRecordById(@PathVariable Long id) {
        return ResponseEntity.ok(facilityService.getCalibrationRecordById(id));
    }

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getCalibrationRecordsByEquipment)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getCalibrationRecordsByEquipment)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/equipments/{equipmentId}/calibrations) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/equipments/{equipmentId}/calibrations")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<List<CalibrationRecordResponse>> getCalibrationRecordsByEquipment(@PathVariable Long equipmentId) {
        return ResponseEntity.ok(facilityService.getCalibrationRecordsByEquipment(equipmentId));
    }

    /**
     * 시설·설비 교정 및 청정환경 신규 등록/제출 (createCalibrationRecord)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 신규 등록/제출 (createCalibrationRecord)", description = "시설·설비 교정 및 청정환경 POST 엔드포인트(/calibrations) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PostMapping("/calibrations")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<CalibrationRecordResponse> createCalibrationRecord(
            @Valid @RequestBody CalibrationRecordRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(facilityService.createCalibrationRecord(req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 수정/상태 전이 (updateCalibrationRecord)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 수정/상태 전이 (updateCalibrationRecord)", description = "시설·설비 교정 및 청정환경 PUT 엔드포인트(/calibrations/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PutMapping("/calibrations/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<CalibrationRecordResponse> updateCalibrationRecord(
            @PathVariable Long id,
            @Valid @RequestBody CalibrationRecordRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(facilityService.updateCalibrationRecord(id, req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 삭제/복구 (deleteCalibrationRecord)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 삭제/복구 (deleteCalibrationRecord)", description = "시설·설비 교정 및 청정환경 DELETE 엔드포인트(/calibrations/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @DeleteMapping("/calibrations/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteCalibrationRecord(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        facilityService.deleteCalibrationRecord(id, username);
        return ResponseEntity.ok(Map.of("message", "교정 기록이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 3. 유지보수 및 예방보전 (Maintenance & PM)
    // =========================================================================

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getAllMaintenanceRecords)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getAllMaintenanceRecords)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/maintenances) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/maintenances")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<List<MaintenanceRecordResponse>> getAllMaintenanceRecords() {
        return ResponseEntity.ok(facilityService.getAllMaintenanceRecords());
    }

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getMaintenanceRecordById)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getMaintenanceRecordById)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/maintenances/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/maintenances/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<MaintenanceRecordResponse> getMaintenanceRecordById(@PathVariable Long id) {
        return ResponseEntity.ok(facilityService.getMaintenanceRecordById(id));
    }

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getMaintenanceRecordsByEquipment)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getMaintenanceRecordsByEquipment)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/equipments/{equipmentId}/maintenances) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/equipments/{equipmentId}/maintenances")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<List<MaintenanceRecordResponse>> getMaintenanceRecordsByEquipment(@PathVariable Long equipmentId) {
        return ResponseEntity.ok(facilityService.getMaintenanceRecordsByEquipment(equipmentId));
    }

    /**
     * 시설·설비 교정 및 청정환경 신규 등록/제출 (createMaintenanceRecord)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 신규 등록/제출 (createMaintenanceRecord)", description = "시설·설비 교정 및 청정환경 POST 엔드포인트(/maintenances) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PostMapping("/maintenances")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<MaintenanceRecordResponse> createMaintenanceRecord(
            @Valid @RequestBody MaintenanceRecordRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(facilityService.createMaintenanceRecord(req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 수정/상태 전이 (updateMaintenanceRecord)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 수정/상태 전이 (updateMaintenanceRecord)", description = "시설·설비 교정 및 청정환경 PUT 엔드포인트(/maintenances/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PutMapping("/maintenances/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<MaintenanceRecordResponse> updateMaintenanceRecord(
            @PathVariable Long id,
            @Valid @RequestBody MaintenanceRecordRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(facilityService.updateMaintenanceRecord(id, req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 삭제/복구 (deleteMaintenanceRecord)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 삭제/복구 (deleteMaintenanceRecord)", description = "시설·설비 교정 및 청정환경 DELETE 엔드포인트(/maintenances/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @DeleteMapping("/maintenances/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteMaintenanceRecord(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        facilityService.deleteMaintenanceRecord(id, username);
        return ResponseEntity.ok(Map.of("message", "유지보수 기록이 삭제되었습니다.", "id", id.toString()));
    }

    // =========================================================================
    // 4. 환경 모니터링 (Environmental Monitoring)
    // =========================================================================

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getAllEnvironmentalMonitorings)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getAllEnvironmentalMonitorings)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/environments) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/environments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<List<EnvironmentalMonitoringResponse>> getAllEnvironmentalMonitorings(
            @RequestParam(required = false) EnvironmentalArea area) {
        if (area != null) {
            return ResponseEntity.ok(facilityService.getEnvironmentalMonitoringsByArea(area));
        }
        return ResponseEntity.ok(facilityService.getAllEnvironmentalMonitorings());
    }

    /**
     * 시설·설비 교정 및 청정환경 목록/상세 조회 (getEnvironmentalMonitoringById)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 목록/상세 조회 (getEnvironmentalMonitoringById)", description = "시설·설비 교정 및 청정환경 GET 엔드포인트(/environments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    @GetMapping("/environments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_VIEW')")
    public ResponseEntity<EnvironmentalMonitoringResponse> getEnvironmentalMonitoringById(@PathVariable Long id) {
        return ResponseEntity.ok(facilityService.getEnvironmentalMonitoringById(id));
    }

    /**
     * 시설·설비 교정 및 청정환경 신규 등록/제출 (createEnvironmentalMonitoring)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 신규 등록/제출 (createEnvironmentalMonitoring)", description = "시설·설비 교정 및 청정환경 POST 엔드포인트(/environments) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PostMapping("/environments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<EnvironmentalMonitoringResponse> createEnvironmentalMonitoring(
            @Valid @RequestBody EnvironmentalMonitoringRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.status(HttpStatus.CREATED).body(facilityService.createEnvironmentalMonitoring(req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 수정/상태 전이 (updateEnvironmentalMonitoring)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 수정/상태 전이 (updateEnvironmentalMonitoring)", description = "시설·설비 교정 및 청정환경 PUT 엔드포인트(/environments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @PutMapping("/environments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<EnvironmentalMonitoringResponse> updateEnvironmentalMonitoring(
            @PathVariable Long id,
            @Valid @RequestBody EnvironmentalMonitoringRequest req,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        return ResponseEntity.ok(facilityService.updateEnvironmentalMonitoring(id, req, username));
    }

    /**
     * 시설·설비 교정 및 청정환경 삭제/복구 (deleteEnvironmentalMonitoring)
     * - 주요 처리 흐름: 시설·설비 교정 및 청정환경 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시설·설비 교정 및 청정환경 삭제/복구 (deleteEnvironmentalMonitoring)", description = "시설·설비 교정 및 청정환경 DELETE 엔드포인트(/environments/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    @DeleteMapping("/environments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('FACILITY_MANAGE')")
    public ResponseEntity<Map<String, String>> deleteEnvironmentalMonitoring(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "admin";
        facilityService.deleteEnvironmentalMonitoring(id, username);
        return ResponseEntity.ok(Map.of("message", "환경 모니터링 기록이 삭제되었습니다.", "id", id.toString()));
    }
}
