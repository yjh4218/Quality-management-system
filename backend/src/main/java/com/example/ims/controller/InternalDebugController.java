package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [SECURITY HARDENED] 시스템 내부 진단용 컨트롤러
 * 1. ADMIN 권한 필수 (RBAC)
 * 2. 운영 환경(prod)에서는 위험한 복구 기능 원천 차단
 * 3. 민감 정보 노출 방지 및 요약 통계만 제공
 */
/**
 * [기능 정의] 관리자 운영 점검 시 DB 시퀀스·테이블 레코드 상태를 확인하기 위한 내부 진단 컨트롤러입니다.
 * [주요 역할] 운영 점검 및 헬스 진단 데이터 제공
 * [접근 권한/격리 정책] ROLE_ADMIN 전용
 * [연관 서비스/화면] JdbcTemplate / 관리자 운영 도구
 */
@Tag(name = "01-내부 시스템 진단", description = "시스템 테이블 건수·초기화 점검용 내부 진단 API (dev/local 프로파일 전용)")
@RestController
@RequestMapping("/api/internal")
@RequiredArgsConstructor
@Slf4j
@Profile({"dev", "local"})
@PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)") // 클래스 레벨 권한 통제 (prod/ci 환경 빈 등록 차단)
public class InternalDebugController {

    private final JdbcTemplate jdbcTemplate;
    private final com.example.ims.service.SystemInitializationService initializationService;

    /**
     * 내부 시스템 진단 조회 (auditDatabase)
     * - 주요 처리 흐름: 내부 시스템 진단 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부 시스템 진단 조회 (auditDatabase)", description = "내부 시스템 진단 GET 엔드포인트(/db-audit) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/db-audit")
    public Map<String, Object> auditDatabase() {
        log.info("[SECURITY] Database audit access by ADMIN");
        Map<String, Object> audit = new HashMap<>();
        
        try {
            // 실제 데이터 대신 행 수(Count)만 반환하여 정보 유출 차단
            Map<String, Long> counts = new HashMap<>();
            String[] tables = {"users", "roles", "products", "claims", "wms_inbound"};
            for (String table : tables) {
                counts.put(table, getCount(table));
            }
            audit.put("table_counts", counts);
            
            // Admin 계정 존재 여부 확인 (최소 정보만 노출)
            Long adminCount = getCount("users WHERE username = 'admin'");
            audit.put("admin_account_exists", adminCount > 0);
            
            audit.put("status", "HEALTHY");
            audit.put("timestamp", new java.util.Date());
        } catch (Exception e) {
            log.error("Audit failed", e);
            audit.put("status", "ERROR");
        }
        
        return audit;
    }

    /**
     * [DANGER] 시스템 강제 복구 기능
     * 운영 환경(prod)에서는 아예 빈(Bean)이 생성되지 않도록 설정
     */
    @Operation(summary = "내부 시스템 진단 강제 복구 (forceRepair)", description = "내부 시스템 진단 POST 엔드포인트(/force-repair) - 권한: ROLE_ADMIN, dev/local 프로파일 전용, 비밀번호 변경 없음")
    @PostMapping("/force-repair")
    @Profile({"dev", "local"}) // dev/local 프로파일 외에는 호출 불가능
    public Map<String, Object> forceRepair() {
        log.warn("[SECURITY] Manual system repair triggered in non-prod environment (passwords untouched)");
        try {
            initializationService.seedAndRepairData(null); // 비밀번호 재설정 없음
            return Map.of("status", "SUCCESS", "message", "System repair completed.");
        } catch (Exception e) {
            log.error("Force repair failed", e);
            return Map.of("status", "ERROR", "message", "Repair failed.");
        }
    }

    /**
     * 내부 시스템 진단 조회 (checkSchema)
     * - 주요 처리 흐름: 내부 시스템 진단 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부 시스템 진단 조회 (checkSchema)", description = "내부 시스템 진단 GET 엔드포인트(/check-schema) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/check-schema")
    public List<Map<String, Object>> checkSchema() {
        log.info("[SECURITY] Schema check access by ADMIN");
        // 전체 구조 대신 핵심 테이블 존재 여부만 반환
        return jdbcTemplate.queryForList(
            "SELECT table_name FROM information_schema.tables " +
            "WHERE table_schema = 'public' AND table_name IN ('users', 'products', 'claims', 'audit_logs')"
        );
    }

    /**
     * 내부 시스템 진단 조회 (sessionCheck)
     * - 주요 처리 흐름: 내부 시스템 진단 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "내부 시스템 진단 조회 (sessionCheck)", description = "내부 시스템 진단 GET 엔드포인트(/session-check) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/session-check")
    public Map<String, Object> sessionCheck(@org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        Map<String, Object> result = new HashMap<>();
        if (userDetails != null) {
            result.put("username", userDetails.getUsername());
            result.put("roles", userDetails.getAuthorities());
            result.put("session_valid", true);
        }
        return result;
    }

    private Long getCount(String tableCondition) {
        try {
            return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableCondition, Long.class);
        } catch (Exception e) {
            return -1L;
        }
    }
}
