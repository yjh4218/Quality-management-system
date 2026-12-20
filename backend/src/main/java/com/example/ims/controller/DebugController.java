package com.example.ims.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.example.ims.config.RoleConstants;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.DashboardService;
import com.example.ims.service.PackagingSpecExportService;
import com.example.ims.service.PackagingSpecService;

import java.util.HashMap;
import java.util.Map;
import java.io.StringWriter;
import java.io.PrintWriter;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * Temporary Debug Controller to check Supabase data integrity.
 * This should be removed after verification.
 */
/**
 * [기능 정의] 관리자가 운영 DB 상태 및 특정 도메인 데이터 정합성을 진단하기 위한 API입니다.
 * [주요 역할] 관리자 진단 쿼리 및 포장사양서 직렬화 진단
 * [접근 권한/격리 정책] ROLE_ADMIN 전용 (/api/debug/**)
 * [연관 서비스/화면] JdbcTemplate, PackagingSpecService / 관리자 진단용
 */
@Tag(name = "01-운영 진단·디버그", description = "운영 데이터베이스 상태·포장사양 스냅샷·진단 조회 API (dev/local 프로파일 전용)")
@RestController
@RequestMapping("/api/debug")
@RequiredArgsConstructor
@org.springframework.context.annotation.Profile({"dev", "local"})
@org.springframework.security.access.prepost.PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
public class DebugController {

    private final JdbcTemplate jdbcTemplate;
    private final PackagingSpecService specService;
    private final PackagingSpecExportService exportService;
    private final DashboardService dashboardService;
    private final UserRepository userRepository;

    /**
     * 운영 진단·디버그 통계/KPI 조회 (testDashboard)
     * - 주요 처리 흐름: 운영 진단·디버그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "운영 진단·디버그 통계/KPI 조회 (testDashboard)", description = "운영 진단·디버그 GET 엔드포인트(/test-dashboard) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/test-dashboard")
    public Object testDashboard() {
        Map<String, Object> result = new HashMap<>();
        try {
            com.example.ims.entity.User user = userRepository.findByUsername("admin")
                    .orElseThrow(() -> new RuntimeException("admin user not found"));
            result.put("action", "getDashboardData");
            result.put("data", dashboardService.getDashboardData(user));
        } catch (Exception e) {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            result.put("error_message", e.getMessage());
            result.put("stack_trace", sw.toString());
        }
        return result;
    }

    /**
     * 운영 진단·디버그 조회 (testSpec)
     * - 주요 처리 흐름: 운영 진단·디버그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "운영 진단·디버그 조회 (testSpec)", description = "운영 진단·디버그 GET 엔드포인트(/test-spec) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/test-spec")
    public Object testSpec() {
        Map<String, Object> result = new HashMap<>();
        try {
            result.put("action", "getFullSpecByProductId");
            result.put("data", specService.getFullSpecByProductId(42L));
        } catch (Exception e) {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            result.put("error_message", e.getMessage());
            result.put("stack_trace", sw.toString());
            return result;
        }

        try {
            result.put("action2", "generateExcel");
            byte[] bytes = exportService.generateExcel(42L);
            result.put("excel_bytes_len", bytes != null ? bytes.length : 0);
        } catch (Exception e) {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            result.put("error_message2", e.getMessage());
            result.put("stack_trace2", sw.toString());
        }
        return result;
    }

    /**
     * 운영 진단·디버그 조회 (checkData)
     * - 주요 처리 흐름: 운영 진단·디버그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "운영 진단·디버그 조회 (checkData)", description = "운영 진단·디버그 GET 엔드포인트(/db-check) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/db-check")
    public Map<String, Object> checkData() {
        Map<String, Object> report = new HashMap<>();
        
        try {
            report.put("products_null_createdAt", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE created_at IS NULL", Integer.class));
                
            report.put("audit_log_null_modifiedAt", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE modified_at IS NULL", Integer.class));
                
            report.put("claims_null_receiptDate", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM claims WHERE receipt_date IS NULL", Integer.class));
                
            report.put("wms_inbound_null_date", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM wms_inbound WHERE inbound_date IS NULL", Integer.class));
                
            report.put("status", "SUCCESS");
        } catch (Exception e) {
            report.put("status", "ERROR");
            report.put("error", e.getMessage());
        }
        
        return report;
    }

    /**
     * 운영 진단·디버그 목록/상세 조회 (getUsersList)
     * - 주요 처리 흐름: 운영 진단·디버그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "운영 진단·디버그 목록/상세 조회 (getUsersList)", description = "운영 진단·디버그 GET 엔드포인트(/users) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/users")
    public Object getUsersList() {
        try {
            return jdbcTemplate.queryForList("SELECT id, username, name, company_name, role FROM users");
        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }

    /**
     * 운영 진단·디버그 목록/상세 조회 (getAuditsList)
     * - 주요 처리 흐름: 운영 진단·디버그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "운영 진단·디버그 목록/상세 조회 (getAuditsList)", description = "운영 진단·디버그 GET 엔드포인트(/audits) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/audits")
    public Object getAuditsList() {
        try {
            return jdbcTemplate.queryForList("SELECT id, item_code, product_name, manufacturer_name, is_disclosed, is_deleted FROM production_audit");
        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }

    /**
     * 운영 진단·디버그 목록/상세 조회 (getClaim291)
     * - 주요 처리 흐름: 운영 진단·디버그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "운영 진단·디버그 목록/상세 조회 (getClaim291)", description = "운영 진단·디버그 GET 엔드포인트(/claim-291) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/claim-291")
    public Object getClaim291() {
        try {
            return jdbcTemplate.queryForMap("SELECT id, claim_number, updated_at, version, shared_with_manufacturer FROM claims WHERE id = 291");
        } catch (Exception e) {
            return Map.of("error", e.getMessage());
        }
    }
}


