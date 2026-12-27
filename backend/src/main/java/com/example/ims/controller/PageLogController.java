package com.example.ims.controller;

import com.example.ims.service.AuditLogService;
import com.example.ims.service.AccessLogService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 프론트엔드 MDI 탭 전환 및 주요 화면 접근 이력을 기록·조회합니다.
 * [주요 역할] 화면 접근 로깅 및 관리자 감사 데이터 제공
 * [접근 권한/격리 정책] 로깅 기록은 인증 사용자 허용, 이력 조회는 ROLE_ADMIN 전용
 * [연관 서비스/화면] AuditLogService, AccessLogService / LogManagementPage.jsx
 */
@Tag(name = "01-화면 이동·활동 로그", description = "MDI 화면 전환 및 사용자 활동 추적 로그 기록/조회 API")
@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class PageLogController {

    private final AuditLogService auditLogService;
    private final AccessLogService accessLogService;

    /**
     * 화면 이동·활동 로그 목록/상세 조회 (getLogs)
     * - 주요 처리 흐름: 화면 이동·활동 로그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('accessLogs', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "화면 이동·활동 로그 목록/상세 조회 (getLogs)", description = "화면 이동·활동 로그 GET 엔드포인트(/) - 권한: @perm.can('accessLogs', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('accessLogs', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<?> getLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime startDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime endDate,
            @org.springframework.data.web.PageableDefault(size = 50, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {
        return ResponseEntity.ok(accessLogService.searchLogs(keyword, startDate, endDate, com.example.ims.util.PageableUtils.clamp(pageable)));
    }

    /**
     * 화면 이동·활동 로그 등록/처리 (logPageView)
     * - 주요 처리 흐름: 화면 이동·활동 로그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "화면 이동·활동 로그 등록/처리 (logPageView)", description = "화면 이동·활동 로그 POST 엔드포인트(/page-view) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/page-view")
    public ResponseEntity<Void> logPageView(@RequestBody PageViewRequest request, Authentication authentication) {
        if (authentication != null && authentication.getName() != null) {
            auditLogService.logPageView(authentication.getName(), request.getPageKey(), request.getPageTitle());
        }
        return ResponseEntity.ok().build();
    }

    @Data
    public static class PageViewRequest {
        private String pageKey;
        private String pageTitle;
    }
}
