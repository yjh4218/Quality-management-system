package com.example.ims.controller;

import com.example.ims.entity.AccessLog;
import com.example.ims.service.AccessLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.example.ims.repository.UserRepository;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 사용자 접속, 로그인, 페이지 이동 로그를 기록하고 감사 목록을 조회하는 REST 컨트롤러입니다.
 * [주요 역할] 시스템 감사 추적, 페이지 체류/이동 이력 수집 및 접근 통계 제공
 * [접근 권한/격리 정책] POST /page-move 등 로깅 진입점은 익명/인증 허용(SecurityConfig), 관리자 목록 조회는 ROLE_ADMIN 전용
 * [연관 서비스/화면] AccessLogService, UserRepository / AccessLogPage.jsx
 */
@Tag(name = "01-접근 로그 관리", description = "사용자 접근·페이지 이동·활동 로그 기록 및 감사 조회 API")
@RestController
@RequestMapping("/api/logs/access")
@RequiredArgsConstructor
public class AccessLogController {

    private final AccessLogService accessLogService;
    private final UserRepository userRepository;

    /**
     * 접근 로그 관리 목록/상세 조회 (getAllLogs)
     * - 주요 처리 흐름: 접근 로그 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('accessLogs', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "접근 로그 관리 목록/상세 조회 (getAllLogs)", description = "접근 로그 관리 GET 엔드포인트(/) - 권한: @perm.can('accessLogs', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('accessLogs', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<?> getAllLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime startDate,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) java.time.LocalDateTime endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @org.springframework.data.web.PageableDefault(size = 50, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {
        if (page != null || size != null || keyword != null || startDate != null || endDate != null) {
            return ResponseEntity.ok(accessLogService.searchLogs(keyword, startDate, endDate, com.example.ims.util.PageableUtils.clamp(pageable)));
        }
        return ResponseEntity.ok(accessLogService.getAllLogs());
    }

    /**
     * 접근 로그 관리 등록/처리 (logPageMove)
     * - 주요 처리 흐름: 접근 로그 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "접근 로그 관리 등록/처리 (logPageMove)", description = "접근 로그 관리 POST 엔드포인트(/page-move) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/page-move")
    public ResponseEntity<Void> logPageMove(@RequestBody Map<String, String> payload, 
                                          Authentication authentication, 
                                          HttpServletRequest request) {
        if (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName())) {
            String username = authentication.getName();
            String pageKey = payload.get("pageKey");
            String pageTitle = payload.get("pageTitle");
            
            accessLogService.log(username, username, "PAGE_MOVE", pageKey, pageTitle, request);
        }
        return ResponseEntity.ok().build();
    }
}
