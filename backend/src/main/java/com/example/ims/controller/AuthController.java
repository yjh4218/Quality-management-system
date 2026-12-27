package com.example.ims.controller;

import com.example.ims.dto.RegisterRequestDto;
import com.example.ims.dto.VerifyCompanyRequestDto;
import com.example.ims.dto.ProfileUpdateRequestDto;
import com.example.ims.dto.ApiResponse;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.AuthService;
import com.example.ims.service.PasswordResetService;
import com.example.ims.dto.PasswordResetDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 인증 및 사용자 관리 컨트롤러.
 * [아키텍처] 3계층 구조를 준수하며 실제 비즈니스 로직은 AuthService에서 처리합니다.
 * [표준화] 모든 응답은 ApiResponse DTO를 통해 일관된 규격으로 반환됩니다.
 */
/**
 * [기능 정의] 사용자 인증, 회원가입, 이메일 인증, 비밀번호 재설정 및 현재 세션 정보(/me)를 처리합니다.
 * [주요 역할] Spring Session JDBC 기반 인증 상태 반환, 아이디 중복 확인, 계정 잠금/초기화 지원
 * [접근 권한/격리 정책] login/register/verify-email 등은 공개 허용(RateLimitFilter 적용), /unlock·/reset-password는 ROLE_ADMIN 전용
 * [연관 서비스/화면] UserRepository, RoleRepository, AuthService / LoginPage.jsx, FindPasswordModal.jsx, ChangePasswordModal.jsx
 */
@Tag(name = "01-인증·세션·계정", description = "로그인/로그아웃/회원가입/이메일인증/비밀번호 찾기 및 세션 상태 API")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserRepository userRepository;
    private final com.example.ims.service.PermissionService permissionService;
    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    /**
     * 사용자 아이디 중복 여부를 확인합니다.
     */
    @Operation(summary = "인증·세션·계정 등록/처리 (checkUsername)", description = "인증·세션·계정 POST 엔드포인트(/check-username) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/check-username")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> checkUsername(@Valid @RequestBody com.example.ims.dto.CheckUsernameRequestDto body) {
        String username = body.username();
        boolean exists = userRepository.findByUsername(username).isPresent();
        return ResponseEntity.ok(ApiResponse.success(Map.of("exists", exists)));
    }

    /**
     * 회원가입 전 소속 구분(HQ/MANUFACTURER) 및 회사 식별코드를 검증하고 등록 부서 목록을 반환합니다.
     */
    @Operation(summary = "인증·세션·계정 회사 식별코드 인증 및 부서 조회 (verifyCompany)", description = "인증·세션·계정 POST 엔드포인트(/verify-company) - 권한: 공개 허용(RateLimitFilter 분당 10회 제한)")
    @PostMapping("/verify-company")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyCompany(@Valid @RequestBody VerifyCompanyRequestDto body) {
        return ResponseEntity.ok(ApiResponse.success(authService.verifyCompany(body)));
    }

    /**
     * 회원가입 신청을 접수합니다.
     */
    @Operation(summary = "인증·세션·계정 신규 등록/제출 (registerUser)", description = "인증·세션·계정 POST 엔드포인트(/register) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<String>> registerUser(@Valid @RequestBody RegisterRequestDto dto, jakarta.servlet.http.HttpServletRequest request) {
        String baseUrl = org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        authService.register(dto, baseUrl);
        return ResponseEntity.ok(ApiResponse.success("회원가입 신청이 완료되었습니다. 이메일 인증 후 관리자 승인이 필요합니다.", null));
    }

    /**
     * 이메일 링크를 통한 사용자 인증을 처리합니다. (HTML 응답 반환)
     */
    /**
     * 이메일 미인증 사용자 대상 인증 메일 재발송을 처리합니다.
     */
    @Operation(summary = "인증·세션·계정 메일/독촉 발송 (resendVerificationEmail)", description = "인증·세션·계정 POST 엔드포인트(/resend-verification) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/resend-verification")
    public ResponseEntity<ApiResponse<String>> resendVerificationEmail(@RequestBody Map<String, String> body) {
        String usernameOrEmail = body.get("username");
        if (usernameOrEmail == null || usernameOrEmail.isBlank()) {
            usernameOrEmail = body.get("email");
        }
        String baseUrl = org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        authService.resendVerification(usernameOrEmail, baseUrl);
        return ResponseEntity.ok(ApiResponse.success("인증 이메일이 재발송되었습니다. 수신함을 확인해 주세요.", null));
    }

    /**
     * 인증·세션·계정 메일/독촉 발송 (verifyEmail)
     * - 주요 처리 흐름: 인증·세션·계정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "인증·세션·계정 메일/독촉 발송 (verifyEmail)", description = "인증·세션·계정 GET 엔드포인트(/verify-email) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping(value = "/verify-email", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> verifyEmail(@RequestParam String token) {
        try {
            authService.verifyEmail(token);
            return ResponseEntity.ok("<html><body style='font-family: sans-serif; text-align: center; margin-top: 50px; background-color: #f4f6f8;'>" +
                                 "<div style='background: white; padding: 40px; border-radius: 8px; box-shadow: 0 4px 6px rgba(0,0,0,0.1); display: inline-block;'>" +
                                 "<h1 style='color: #5cb85c;'>✅ 이메일 인증 완료</h1>" +
                                 "<p>성공적으로 인증되었습니다. 이제 관리자 승인을 기다려주세요.</p>" +
                                 "<p>승인이 완료되면 시스템을 이용하실 수 있습니다.</p>" +
                                 "</div></body></html>");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("<html><body style='font-family: sans-serif; text-align: center; margin-top: 50px; background-color: #f4f6f8;'>" +
                              "<div style='background: white; padding: 40px; border-radius: 8px; box-shadow: 0 4px 6px rgba(0,0,0,0.1); display: inline-block;'>" +
                              "<h1 style='color: #d9534f;'>❌ 인증 실패</h1>" +
                              "<p>" + e.getMessage() + "</p>" +
                              "</div></body></html>");
        }
    }

    /**
     * 비밀번호 분실 시 임시 비밀번호 발급 절차를 진행합니다.
     */

    /**
     * 비밀번호 재설정 1단계: 사용자 계정 확인 및 마스킹된 연락처 정보 반환
     */
    @Operation(summary = "인증·세션·계정 등록/처리 (checkUserForPasswordReset)", description = "인증·세션·계정 POST 엔드포인트(/password-reset/check-user) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/password-reset/check-user")
    public ResponseEntity<ApiResponse<PasswordResetDto.CheckUserResponse>> checkUserForPasswordReset(
            @Valid @RequestBody PasswordResetDto.CheckUserRequest request) {
        var response = passwordResetService.checkUser(request.username());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * 비밀번호 재설정 2단계-1: 6자리 본인확인 인증번호 발송 (이메일 또는 휴대폰)
     */
    @Operation(summary = "인증·세션·계정 등록/처리 (sendPasswordResetCode)", description = "인증·세션·계정 POST 엔드포인트(/password-reset/send-code) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/password-reset/send-code")
    public ResponseEntity<ApiResponse<Map<String, String>>> sendPasswordResetCode(
            @Valid @RequestBody PasswordResetDto.SendCodeRequest request) {
        passwordResetService.sendVerificationCode(request.username(), request.method());
        String msg = "EMAIL".equalsIgnoreCase(request.method()) 
                ? "등록된 이메일로 6자리 인증번호가 발송되었습니다." 
                : "등록된 휴대폰 번호로 6자리 인증번호가 발송되었습니다.";
        return ResponseEntity.ok(ApiResponse.success(msg, Map.of("method", request.method())));
    }

    /**
     * 비밀번호 재설정 2단계-2: 6자리 인증번호 일치 확인 및 1회용 resetToken 발급
     */
    @Operation(summary = "인증·세션·계정 등록/처리 (verifyPasswordResetCode)", description = "인증·세션·계정 POST 엔드포인트(/password-reset/verify-code) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/password-reset/verify-code")
    public ResponseEntity<ApiResponse<PasswordResetDto.VerifyCodeResponse>> verifyPasswordResetCode(
            @Valid @RequestBody PasswordResetDto.VerifyCodeRequest request) {
        var response = passwordResetService.verifyCode(request.username(), request.code());
        return ResponseEntity.ok(ApiResponse.success("본인인증이 완료되었습니다.", response));
    }

    /**
     * 비밀번호 재설정 3단계: 새 비밀번호 설정 및 계정 잠금 해제
     */
    @Operation(summary = "인증·세션·계정 등록/처리 (confirmPasswordReset)", description = "인증·세션·계정 POST 엔드포인트(/password-reset/confirm) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/password-reset/confirm")
    public ResponseEntity<ApiResponse<Map<String, String>>> confirmPasswordReset(
            @Valid @RequestBody PasswordResetDto.ConfirmResetRequest request) {
        passwordResetService.confirmReset(request.username(), request.resetToken(), request.newPassword());
        return ResponseEntity.ok(ApiResponse.success("비밀번호가 성공적으로 변경되었습니다. 새 비밀번호로 로그인해주세요.", Map.of("status", "SUCCESS")));
    }

    /** 이메일 링크 재설정 요청. 계정 존재 여부가 드러나지 않게 항상 같은 응답을 준다. */
    @Operation(summary = "비밀번호 재설정 링크 요청", description = "아이디·이름·이메일이 일치하면 일회용 링크를 메일로 보낸다.")
    @PostMapping("/password-reset/request-link")
    public ResponseEntity<Map<String, String>> requestPasswordResetLink(@RequestBody Map<String, String> body) {
        authService.processFindPassword(body.get("username"), body.get("name"), body.get("email"));
        return ResponseEntity.ok(Map.of("message", "입력한 정보가 계정과 일치하면 재설정 링크를 메일로 보냅니다."));
    }

    /** 메일로 받은 일회용 토큰으로 새 비밀번호를 설정한다. */
    @Operation(summary = "비밀번호 재설정 링크 확정", description = "만료 20분, 1회용.")
    @PostMapping("/password-reset/token-confirm")
    public ResponseEntity<Map<String, String>> confirmPasswordResetLink(@RequestBody Map<String, String> body) {
        authService.resetPasswordWithToken(body.get("token"), body.get("newPassword"));
        return ResponseEntity.ok(Map.of("message", "비밀번호가 변경되었습니다."));
    }

    /**
     * 사용 중지된 비밀번호 찾기. 메일을 보내지 않으므로 '비밀번호 재설정'(/password-reset/*)을 안내합니다.
     */
    @Operation(summary = "비밀번호 찾기 (사용 중지)", description = "410 Gone. /password-reset/* 를 사용하세요.")
    @PostMapping("/find-password")
    public ResponseEntity<Map<String, String>> findPassword() {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(Map.of("message", "이 기능은 종료되었습니다. 로그인 화면의 '비밀번호 재설정'을 이용해 주세요."));
    }

    /**
     * 현재 로그인한 사용자의 프로필 및 권한 정보를 조회합니다.
     */
    @Operation(summary = "인증·세션·계정 목록/상세 조회 (getCurrentUser)", description = "인증·세션·계정 GET 엔드포인트(/me) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        User user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        Map<String, Object> response = new HashMap<>();
        response.put("username", user.getUsername());
        response.put("name", user.getName());
        response.put("companyName", user.getCompanyName());
        Long mfrId = null;
        try {
            if (user.getManufacturer() != null) mfrId = user.getManufacturer().getId();
        } catch (Exception ignored) {}
        response.put("manufacturerId", mfrId);
        response.put("department", user.getDepartment());
        response.put("manufacturerAccount", com.example.ims.service.ManufacturerScope.isManufacturer(user));
        response.put("passwordResetRequired", Boolean.TRUE.equals(user.getPasswordResetRequired()));

        java.util.List<Map<String, Object>> roles = new java.util.ArrayList<>();
        com.example.ims.service.PermissionService.EffectivePermissions effective = permissionService.effectivePermissions(user);
        java.util.Optional.ofNullable(effective.role()).ifPresent(r -> {
            Map<String, Object> roleMap = new HashMap<>();
            roleMap.put("authority", effective.roleKey());
            roleMap.put("displayName", r.getDisplayName());
            roleMap.put("allowedMenus", effective.allowedMenus());
            roleMap.put("allowedPermissions", effective.allowedPermissions());
            roles.add(roleMap);
        });
        response.put("roles", roles);

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * 사용자의 프로필(성명, 부서 등)을 업데이트합니다.
     */
    @Operation(summary = "인증·세션·계정 수정/상태 전이 (updateProfile)", description = "인증·세션·계정 PUT 엔드포인트(/profile) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<String>> updateProfile(@Valid @RequestBody ProfileUpdateRequestDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        User user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        // [보안] 부서는 결재선을 정하므로 여기서 바꾸지 않는다. 관리자가 사용자 관리에서 변경한다(감사 기록).
        String current = user.getDepartment() == null ? "" : user.getDepartment().trim();
        String requested = dto.department() == null ? "" : dto.department().trim();
        if (!current.equals(requested)) {
            throw new org.springframework.security.access.AccessDeniedException("부서는 관리자만 변경할 수 있습니다.");
        }
        user.setName(dto.name());
        user.setPosition(dto.position());

        // [보안] companyName 및 manufacturer_id는 셀프서비스 변경 금지 (관리자 승인으로만 변경 가능)

        userRepository.save(user);
        return ResponseEntity.ok(ApiResponse.success("프로필 정보가 성공적으로 업데이트되었습니다.", null));
    }

    /**
     * 관리자 전용: 잠긴 사용자 계정 잠금 해제 및 실패 횟수 초기화
     */
    @Operation(summary = "인증·세션·계정 전체 수정 (unlockUser)", description = "인증·세션·계정 PUT 엔드포인트(/unlock/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PutMapping("/unlock/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<String>> unlockUser(
            @PathVariable Long id,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        String modifier = userDetails != null ? userDetails.getUsername() : "ADMIN";
        authService.unlockUser(id, modifier);
        return ResponseEntity.ok(ApiResponse.success("사용자 계정 잠금이 성공적으로 해제되었습니다.", null));
    }

    /**
     * 관리자 전용: 사용자 비밀번호 직접 재설정 / 랜덤 메일 발송 초기화
     */
    @Operation(summary = "인증·세션·계정 전체 수정 (resetUserPassword)", description = "인증·세션·계정 PUT 엔드포인트(/reset-password/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PutMapping("/reset-password/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<String>> resetUserPassword(
            @PathVariable Long id,
            @RequestBody(required = false) com.example.ims.dto.PasswordResetDto.AdminPasswordResetRequest body,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        String modifier = userDetails != null ? userDetails.getUsername() : "ADMIN";
        String mode = body != null ? body.mode() : "MANUAL";
        String newPassword = body != null ? body.newPassword() : null;
        Boolean bypassPolicy = body != null ? body.bypassPolicy() : Boolean.TRUE;
        try {
            String msg = authService.resetUserPasswordByAdmin(id, mode, newPassword, bypassPolicy, modifier);
            return ResponseEntity.ok(ApiResponse.success(msg, null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    /**
     * 사용자 본인 비밀번호 변경 (임시 비밀번호 또는 일반 비밀번호 변경)
     */
    @Operation(summary = "인증·세션·계정 등록/처리 (changePassword)", description = "인증·세션·계정 POST 엔드포인트(/change-password) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<String>> changePassword(
            @RequestBody Map<String, String> body,
            org.springframework.security.core.Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("인증이 필요합니다."));
        }
        String currentPassword = body != null ? body.get("currentPassword") : null;
        String newPassword = body != null ? body.get("newPassword") : null;

        authService.changePassword(authentication.getName(), currentPassword, newPassword);
        return ResponseEntity.ok(ApiResponse.success("비밀번호가 성공적으로 변경되었습니다.", "SUCCESS"));
    }

}
