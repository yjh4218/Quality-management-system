package com.example.ims.controller;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.DashboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 로그인 직후 메인 대시보드에 표시되는 핵심 품질·업무 요약 지표를 집계해 제공합니다.
 * [주요 역할] 기간별·역할별 클레임/입고/감리/승인 현황 KPI 집계 반환
 * [접근 권한/격리 정책] 인증 사용자 전체 조회 허용 (ROLE_MANUFACTURER 접속 시 자사 데이터 기준으로만 필터링)
 * [연관 서비스/화면] DashboardService, UserRepository / DashboardPage.jsx
 */
@Tag(name = "05-시스템 통합 대시보드", description = "전사 품질·감리·클레임·결재 요약 통계 및 위젯 데이터 API")
@Slf4j
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class DashboardController {

    private final DashboardService dashboardService;
    private final UserRepository userRepository;

    /**
     * 시스템 통합 대시보드 통계/KPI 조회 (getDashboard)
     * - 주요 처리 흐름: 시스템 통합 대시보드 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 통합 대시보드 통계/KPI 조회 (getDashboard)", description = "시스템 통합 대시보드 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    @PreAuthorize("@perm.can('dashboard', 'VIEW')")
    public ResponseEntity<?> getDashboard(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body("인증이 필요합니다.");
        }
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + userDetails.getUsername()));
        
        return ResponseEntity.ok(dashboardService.getDashboardData(user));
    }

    /**
     * 시스템 통합 대시보드 통계/KPI 조회 (getDashboardStats)
     * - 주요 처리 흐름: 시스템 통합 대시보드 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 통합 대시보드 통계/KPI 조회 (getDashboardStats)", description = "시스템 통합 대시보드 GET 엔드포인트(/stats) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping({"/stats", "/summary"})
    @PreAuthorize("@perm.can('dashboard', 'VIEW')")
    public ResponseEntity<?> getDashboardStats(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body("인증이 필요합니다.");
        }
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + userDetails.getUsername()));
        
        return ResponseEntity.ok(dashboardService.getDashboardStats(user));
    }
}
