package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.DataTransferDto;
import com.example.ims.entity.SystemPageGuide;
import com.example.ims.service.DataTransferService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 시스템 관리 및 마이그레이션을 위한 관리자 전용 컨트롤러.
 * [보안] 헬스체크를 제외한 모든 기능은 ADMIN 권한이 필수입니다.
 */
/**
 * [기능 정의] 시스템 상태 점검, 마스터 데이터 동기화 및 운영 유틸리티를 제공하는 컨트롤러입니다.
 * [주요 역할] 백엔드 헬스 체크 및 대용량 데이터 전송/이관(DataTransferService) 제어
 * [접근 권한/격리 정책] /api/admin/system/health는 공개 허용, 그 외 /api/admin/system/**은 ROLE_ADMIN 전용
 * [연관 서비스/화면] DataTransferService / SystemBenchmarkPage.jsx
 */
@Tag(name = "01-시스템 운영·이관 관리", description = "시스템 헬스 체크·데이터 이관·초기화·성능 진단 API")
@RestController
@RequestMapping("/api/admin/system")
@RequiredArgsConstructor
@Slf4j
public class AdminSystemController {

    private final DataTransferService migrationService;

    /**
     * 시스템 상태 확인 및 배포 버전 확인 (인증 불필요 - 로드밸런서용)
     */
    @Operation(summary = "시스템 운영·이관 관리 헬스 상태 확인", description = "시스템 운영·이관 관리 GET 엔드포인트(/health) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("OK-v26-SECURED-" + java.time.LocalDateTime.now());
    }

    /**
     * 마이그레이션 진행 상태 조회 (ADMIN 권한 필요)
     */
    @Operation(summary = "시스템 운영·이관 관리 통계/KPI 조회 (getMigrationStatus)", description = "시스템 운영·이관 관리 GET 엔드포인트(/migration-status) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/migration-status")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, String>> getMigrationStatus() {
        Map<String, String> status = new HashMap<>();
        status.put("status", migrationService.getMigrationStatus());
        status.put("lastError", migrationService.getMigrationError());
        return ResponseEntity.ok(status);
    }

    /**
     * 전체 데이터 임포트 실행 (ADMIN 권한 필요)
     */
    @Operation(summary = "시스템 운영·이관 관리 파일 업로드/서빙 (importFromFile)", description = "시스템 운영·이관 관리 POST 엔드포인트(/import-from-file) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/import-from-file")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, String>> importFromFile() {
        Map<String, String> response = new HashMap<>();
        String filePath = "h2_migration_data.json";

        try {
            log.info(">>>> [ADMIN] TRIGGERING BULK IMPORT FROM FILE: {}...", filePath);

            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            mapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
            mapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

            java.io.File file = new java.io.File(filePath);
            if (!file.exists()) {
                response.put("status", "Failed");
                response.put("message", "Migration file not found.");
                return ResponseEntity.status(404).body(response);
            }

            DataTransferDto data = mapper.readValue(file, DataTransferDto.class);

            // 데이터 임포트 실행
            migrationService.importData(data);

            response.put("status", "Success");
            response.put("message", "Bulk data import completed.");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Bulk import failed: {}", e.getMessage(), e);
            response.put("status", "Failed");
            response.put("message", "데이터 임포트 중 오류가 발생했습니다.");
            return ResponseEntity.status(500).body(response);
        }
    }

    /**
     * 시스템 운영·이관 관리 목록/상세 조회 (getPageGuides)
     * - 주요 처리 흐름: 시스템 운영·이관 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 운영·이관 관리 목록/상세 조회 (getPageGuides)", description = "시스템 운영·이관 관리 GET 엔드포인트(/page-guides) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/page-guides")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<List<SystemPageGuide>> getPageGuides() {
        return ResponseEntity.ok(migrationService.getPageGuides());
    }

    /**
     * 페이지 가이드 마이그레이션 (ADMIN 권한 필요)
     */
    @Operation(summary = "시스템 운영·이관 관리 등록/처리 (migratePageGuides)", description = "시스템 운영·이관 관리 POST 엔드포인트(/page-guides/migrate) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/page-guides/migrate")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, Object>> migratePageGuides(@RequestBody List<SystemPageGuide> guides) {
        Map<String, Object> response = new HashMap<>();
        try {
            migrationService.upsertPageGuidesWithReset(guides);
            response.put("status", "success");
            response.put("message", "Page guides replaced and migrated.");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Page guide migration failed: {}", e.getMessage(), e);
            response.put("status", "failed");
            response.put("message", "페이지 가이드 마이그레이션 중 오류가 발생했습니다.");
            return ResponseEntity.status(500).body(response);
        }
    }

    /**
     * 시스템 운영·이관 관리 등록/처리 (upsertPageGuides)
     * - 주요 처리 흐름: 시스템 운영·이관 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 운영·이관 관리 등록/처리 (upsertPageGuides)", description = "시스템 운영·이관 관리 POST 엔드포인트(/page-guides/upsert) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/page-guides/upsert")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, Object>> upsertPageGuides(@RequestBody List<SystemPageGuide> guides) {
        try {
            Map<String, Object> result = migrationService.upsertPageGuides(guides);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Page guide upsert failed: {}", e.getMessage(), e);
            Map<String, Object> error = new HashMap<>();
            error.put("status", "failed");
            error.put("message", "페이지 가이드 저장 중 오류가 발생했습니다.");
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 시스템 운영·이관 관리 목록/상세 조회 (getDiagnostics)
     * - 주요 처리 흐름: 시스템 운영·이관 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 운영·이관 관리 목록/상세 조회 (getDiagnostics)", description = "시스템 운영·이관 관리 GET 엔드포인트(/diag) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/diag")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, Object>> getDiagnostics() {
        return ResponseEntity.ok(new HashMap<>());
    }
}
