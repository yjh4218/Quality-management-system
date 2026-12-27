package com.example.ims.controller;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.AuditLogService;
import com.example.ims.service.EmailService;
import com.example.ims.service.MailService;
import com.example.ims.service.RoleService;
import com.example.ims.config.RoleConstants;
import com.example.ims.dto.UserResponseDto;
import com.example.ims.dto.RoleUpdateRequestDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 관리자 전용 사용자 계정 승인, 잠금 해제, 비밀번호 재설정 및 회원 목록 관리를 담당하는 REST 컨트롤러입니다.
 * [주요 역할] 신규 계정 승인/반려, 실패 잠금 해제, 임시 비밀번호 발급 및 메일 통지
 * [접근 권한/격리 정책] ROLE_ADMIN 전용 (@PreAuthorize hasRole('ADMIN'))
 * [연관 서비스/화면] UserRepository, MailService, EmailService / UserManagementPage.jsx
 */
@Tag(name = "01-관리자 사용자 관리", description = "사용자 가입 승인·잠금 해제·비밀번호 초기화·권한 변경 API")
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@Slf4j
public class AdminController {

    private final UserRepository userRepository;
    private final MailService mailService;
    private final EmailService emailService;
    private final RoleService roleService;
    private final AuditLogService auditLogService;
    private final com.example.ims.service.AuthService authService;
    private final com.example.ims.service.PermissionService permissionService;
    private final com.example.ims.service.UserPermissionService userPermissionService;

    /**
     * 관리자 사용자 관리 목록/상세 조회 (getAllUsers)
     * - 주요 처리 흐름: 관리자 사용자 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('users', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "관리자 사용자 관리 목록/상세 조회 (getAllUsers)", description = "관리자 사용자 관리 GET 엔드포인트(/) - 권한: @perm.can('users', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('users', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<UserResponseDto>> getAllUsers(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String role) {

        List<User> users;
        if ((name != null && !name.isBlank()) || (companyName != null && !companyName.isBlank())
                || (department != null && !department.isBlank()) || (role != null && !role.isBlank())) {
            users = userRepository.searchUsers(name, companyName, department, role);
        } else {
            users = userRepository.findAll();
        }

        // [보안] 엔티티 대신 DTO를 반환하여 패스워드 해시 등 노출 방지
        List<UserResponseDto> response = users.stream()
                .map(UserResponseDto::fromEntity)
                .collect(Collectors.toList());

        return ResponseEntity.ok(response);
    }

    /**
     * 관리자 사용자 관리 수정/상태 전이 (approveUser)
     * - 주요 처리 흐름: 관리자 사용자 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('users', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "관리자 사용자 관리 수정/상태 전이 (approveUser)", description = "관리자 사용자 관리 POST 엔드포인트(/{id}/approve) - 권한: hasRole('ADMIN')")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    @org.springframework.cache.annotation.CacheEvict(value = { "dashboard", "dashboard_stats" }, allEntries = true)
    public ResponseEntity<?> approveUser(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        log.info("[ADMIN] Approving user ID: {}", id);
        return userRepository.findById(id)
                .map(user -> {
                    user.setEnabled(true);
                    user.setEmailVerified(true);
                    userRepository.save(user);
                    permissionService.invalidateCache();

                    if (user.getEmail() != null && !user.getEmail().isBlank()) {
                        mailService.sendApprovalEmail(user.getEmail(), user.getName());
                    } else {
                        log.warn("No email address found for user: {}, skipping notification.", user.getUsername());
                    }

                    String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
                    try {
                        auditLogService.logAction(
                                modifier,
                                "USER_APPROVE",
                                "사용자 승인",
                                String.format("사용자 [%s](ID:%d, %s) 계정 승인 처리", user.getName(), user.getId(),
                                        user.getUsername()));
                    } catch (Exception auditEx) {
                        log.error("Failed to log audit for user approval", auditEx);
                    }

                    return ResponseEntity.ok("User approved successfully");
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}/department")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateUserDepartment(
            @PathVariable Long id,
            @RequestBody java.util.Map<String, String> payload,
            @AuthenticationPrincipal UserDetails userDetails) {
        String department = payload.get("department");
        if (department == null) {
            return ResponseEntity.badRequest().body("department 값이 필요합니다.");
        }
        String cleaned = department.trim();
        if (cleaned.length() > 100) {
            return ResponseEntity.badRequest().body("부서명은 100자 이내여야 합니다.");
        }
        return userRepository.findById(id)
                .map(user -> {
                    String before = user.getDepartment();
                    user.setDepartment(cleaned);
                    userRepository.save(user);
                    userPermissionService.prune(user, userDetails != null ? userDetails.getUsername() : "ADMIN");
                    auditLogService.logAction(userDetails != null ? userDetails.getUsername() : "ADMIN",
                            "USER_DEPARTMENT_UPDATE", "사용자 부서 변경",
                            String.format("사용자 ID:%d 부서 변경: [%s] -> [%s]", user.getId(), before, cleaned));
                    return ResponseEntity.ok("부서가 변경되었습니다.");
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 관리자 사용자 관리 수정/상태 전이 (updateUserRole)
     * - 주요 처리 흐름: 관리자 사용자 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('users', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "관리자 사용자 관리 수정/상태 전이 (updateUserRole)", description = "관리자 사용자 관리 PUT 엔드포인트(/{id}/role) - 권한: hasRole('ADMIN')")
    @PutMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateUserRole(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody RoleUpdateRequestDto payload,
            @AuthenticationPrincipal UserDetails userDetails) {
        String newRole = payload.role();

        // [수정] 하드코딩된 RoleConstants 대신 동적 RoleService를 통해 유효성 검증
        if (!roleService.isValidRole(newRole)) {
            log.warn("[SECURITY] Invalid dynamic role update attempt: {}", newRole);
            return ResponseEntity.badRequest().body("Invalid role specified or not registered in Role Management");
        }

        log.info("[ADMIN] Updating user {} role to {}", id, newRole);
        return userRepository.findById(id)
                .map(user -> {
                    // [보안] 마스터 관리자('admin') 계정의 역할 강등 방어
                    if ("admin".equalsIgnoreCase(user.getUsername()) && !RoleConstants.ADMIN.equals(newRole)) {
                        return ResponseEntity.badRequest().body("시스템 최고 관리자(admin) 계정의 기본 권한은 강등할 수 없습니다.");
                    }

                    String oldRole = user.getRole();
                    String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
                    boolean choose = !java.util.Objects.equals(oldRole, newRole) && !RoleConstants.isSystemAdmin(newRole)
                            && userPermissionService.hasItems(user.getId());
                    if (choose && payload.overrides() == null) {
                        return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                                .body("계정별 권한이 있는 계정입니다. 유지할지 삭제할지 선택해 주세요.");
                    }
                    user.setRole(newRole);
                    userRepository.save(user);
                    if (choose && "DELETE".equals(payload.overrides())) {
                        userPermissionService.deleteAll(user, modifier);
                    } else {
                        userPermissionService.prune(user, modifier);
                    }
                    permissionService.invalidateCache();

                    try {
                        auditLogService.logAction(
                                modifier,
                                "USER_ROLE_UPDATE",
                                "사용자 권한 변경",
                                String.format("사용자 [%s](ID:%d, %s) 권한 변경: [%s] -> [%s]", user.getName(), user.getId(),
                                        user.getUsername(), oldRole, newRole));
                    } catch (Exception auditEx) {
                        log.error("Failed to log audit for user role update", auditEx);
                    }

                    return ResponseEntity.ok("User role updated to " + newRole);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 관리자 사용자 관리 통계/KPI 등록/처리 (toggleUserStatus)
     * - 주요 처리 흐름: 관리자 사용자 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('users', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "관리자 사용자 관리 통계/KPI 등록/처리 (toggleUserStatus)", description = "관리자 사용자 관리 POST 엔드포인트(/{id}/toggle-status) - 권한: @perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/{id}/toggle-status")
    @PreAuthorize("@perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = { "dashboard", "dashboard_stats" }, allEntries = true)
    public ResponseEntity<?> toggleUserStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        return userRepository.findById(id)
                .map(user -> {
                    // Prevent deactivating admin accounts
                    if ("admin".equalsIgnoreCase(user.getUsername()) || RoleConstants.ADMIN.equals(user.getRole())) {
                        return ResponseEntity.badRequest().body("Admin accounts cannot be deactivated");
                    }
                    // [보안] 계정을 켜는 것은 가입 승인과 같으므로 시스템 관리자만 한다. 끄는 것은 사용자 편집 권한으로 가능.
                    if (!user.isEnabled() && (userDetails == null || userDetails.getAuthorities().stream()
                            .noneMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority())))) {
                        return ResponseEntity.status(403).body("계정 활성화는 시스템 관리자만 할 수 있습니다.");
                    }
                    user.setEnabled(!user.isEnabled());
                    userRepository.save(user);
                    permissionService.invalidateCache();
                    log.info("[ADMIN] User {} status toggled to {}", user.getUsername(), user.isEnabled());

                    String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
                    try {
                        auditLogService.logAction(
                                modifier,
                                "USER_STATUS_TOGGLE",
                                "사용자 상태 변경",
                                String.format("사용자 [%s](ID:%d, %s) 상태 변경: [enabled=%s]", user.getName(), user.getId(),
                                        user.getUsername(), user.isEnabled()));
                    } catch (Exception auditEx) {
                        log.error("Failed to log audit for user status toggle", auditEx);
                    }

                    return ResponseEntity.ok("User status toggled to " + user.isEnabled());
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 관리자 화면에서 미인증 사용자의 인증 이메일을 수동 재발송합니다.
     */
    @Operation(summary = "관리자 사용자 관리 메일/독촉 발송 (resendVerificationEmail)", description = "관리자 사용자 관리 POST 엔드포인트(/{id}/resend-verification) - 권한: @perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/{id}/resend-verification")
    @PreAuthorize("@perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> resendVerificationEmail(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        requireAdminForAdminTarget(id, userDetails);
        return userRepository.findById(id)
                .map(user -> {
                    if (user.isEmailVerified()) {
                        return ResponseEntity.badRequest().body("이미 이메일 인증이 완료된 사용자입니다.");
                    }
                    if (user.getEmail() == null || user.getEmail().isBlank()) {
                        return ResponseEntity.badRequest().body("등록된 이메일 주소가 없습니다.");
                    }

                    String newToken = UUID.randomUUID().toString();
                    user.setVerificationToken(newToken);
                    userRepository.save(user);

                    String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
                    emailService.sendVerificationEmail(user.getEmail(), newToken, baseUrl + "/api/auth");

                    String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
                    try {
                        auditLogService.logAction(
                                modifier,
                                "EMAIL_VERIFY_RESEND",
                                "이메일 인증 재발송",
                                String.format("사용자 [%s](%s) 대상 인증 이메일 재발송", user.getName(), user.getEmail()));
                    } catch (Exception auditEx) {
                        log.error("Failed to log audit for email verify resend", auditEx);
                    }

                    return ResponseEntity.ok("인증 이메일이 성공적으로 재발송되었습니다.");
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 폐쇄망/테스트 환경 등을 위해 관리자가 이메일 인증을 수동 강제 완료 처리합니다.
     */
    @Operation(summary = "관리자 사용자 관리 메일/독촉 발송 (manuallyVerifyEmail)", description = "관리자 사용자 관리 POST 엔드포인트(/{id}/verify-email-manual) - 권한: @perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/{id}/verify-email-manual")
    @PreAuthorize("@perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> manuallyVerifyEmail(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        requireAdminForAdminTarget(id, userDetails);
        return userRepository.findById(id)
                .map(user -> {
                    user.setEmailVerified(true);
                    user.setVerificationToken(null);
                    userRepository.save(user);

                    String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
                    try {
                        auditLogService.logAction(
                                modifier,
                                "EMAIL_VERIFY_MANUAL",
                                "이메일 수동 인증 완료",
                                String.format("관리자에 의해 사용자 [%s](%s) 이메일 인증 강제 완료 처리", user.getName(),
                                        user.getUsername()));
                    } catch (Exception auditEx) {
                        log.error("Failed to log audit for manual email verification", auditEx);
                    }

                    return ResponseEntity.ok("이메일 인증이 수동 완료 처리되었습니다.");
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 관리자 화면: 잠긴 사용자 계정 잠금 해제 및 실패 횟수 초기화
     */
    @Operation(summary = "관리자 사용자 관리 전체 수정 (unlockUser)", description = "관리자 사용자 관리 PUT 엔드포인트(/{id}/unlock) - 권한: @perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}/unlock")
    @PreAuthorize("@perm.can('users', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> unlockUser(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        requireAdminForAdminTarget(id, userDetails);
        String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
        authService.unlockUser(id, modifier);
        return ResponseEntity.ok("User unlocked successfully");
    }

    /**
     * 관리자 화면: 사용자 비밀번호 직접 재설정 / 랜덤 메일 발송 초기화
     */
    @Operation(summary = "관리자 사용자 관리 전체 수정 (resetPassword)", description = "관리자 사용자 관리 PUT 엔드포인트(/{id}/reset-password) - 권한: hasRole('ADMIN')")
    @PutMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> resetPassword(
            @PathVariable Long id,
            @RequestBody(required = false) com.example.ims.dto.PasswordResetDto.AdminPasswordResetRequest body,
            @AuthenticationPrincipal UserDetails userDetails) {
        String modifier = (userDetails != null) ? userDetails.getUsername() : "ADMIN";
        String mode = body != null ? body.mode() : "MANUAL";
        String newPassword = body != null ? body.newPassword() : null;
        Boolean bypassPolicy = body != null ? body.bypassPolicy() : Boolean.TRUE;
        try {
            String msg = authService.resetUserPasswordByAdmin(id, mode, newPassword, bypassPolicy, modifier);
            return ResponseEntity.ok(msg);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    private void requireAdminForAdminTarget(Long id, UserDetails requester) {
        boolean adminRequester = requester != null && requester.getAuthorities().stream()
                .anyMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority()));
        if (!adminRequester && userRepository.findById(id).map(u -> RoleConstants.isSystemAdmin(u.getRole())).orElse(false)) {
            throw new org.springframework.security.access.AccessDeniedException("관리자 계정은 시스템 관리자만 처리할 수 있습니다.");
        }
    }
}
