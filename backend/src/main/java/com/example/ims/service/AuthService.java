package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.RegisterRequestDto;
import com.example.ims.dto.VerifyCompanyRequestDto;
import com.example.ims.entity.Department;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ManufacturerInviteToken;
import com.example.ims.entity.User;
import com.example.ims.repository.DepartmentRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 사용자 회원가입, 회사/초대토큰 검증, 이메일 인증, 비밀번호 찾기 및 관리자 계정 제어 비즈니스 로직을 처리하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 본사(HQ) 및 협력사(제조사) 사용자의 가입·인증·계정 잠금 해제·비밀번호 초기화를 담당합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>회사 식별코드 또는 초대 토큰 검증 및 소속 부서 목록 조회</li>
 *   <li>회원가입 신청 처리(비밀번호 복잡도 검증, BCrypt 해싱, 인증 토큰 발급 및 메일 발송)</li>
 *   <li>이메일 인증 토큰 검증, 재발송 및 관리자 승인 대기 알림 생성</li>
 *   <li>임시 비밀번호 발급, 관리자 비밀번호 초기화(수동/랜덤 메일), 사용자 비밀번호 변경</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>{@link java.security.SecureRandom} 기반 고엔트로피 임시 비밀번호 생성</li>
 *   <li>비밀번호 복잡도(영문/숫자/특수문자 포함 8~64자) 검증 및 {@link PasswordEncoder} 암호화</li>
 *   <li>주요 인증 이벤트(가입, 이메일 인증, 잠금 해제, 비밀번호 변경/초기화) 감사 로그 기록</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link UserRepository}, {@link ManufacturerRepository}, {@link DepartmentRepository},
 * {@link ManufacturerInviteService}, {@link EmailService}, {@link MailService}, {@link AuditLogService}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ManufacturerRepository manufacturerRepository;
    private final DepartmentRepository departmentRepository;
    private final ManufacturerInviteService manufacturerInviteService;
    private final MailService mailService;
    private final EmailService emailService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final org.springframework.beans.factory.ObjectProvider<EmailSender> emailSenderProvider;
    private final com.example.ims.repository.PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordResetTokenNotifier passwordResetTokenNotifier;

    @org.springframework.beans.factory.annotation.Value("${app.company.hq-name:더파운더즈}")
    private String hqCompanyName = "더파운더즈";

    @org.springframework.beans.factory.annotation.Value("${app.security.temp-password-length:12}")
    private int tempPasswordLength = 12;

    private static final java.security.SecureRandom SECURE_RANDOM = new java.security.SecureRandom();
    private static final String TEMP_PW_UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String TEMP_PW_LOWER = "abcdefghjkmnpqrstuvwxyz";
    private static final String TEMP_PW_DIGITS = "23456789";
    private static final String TEMP_PW_SPECIAL = "!@#$%^&*";
    private static final String TEMP_PW_ALL = TEMP_PW_UPPER + TEMP_PW_LOWER + TEMP_PW_DIGITS + TEMP_PW_SPECIAL;

    private static final String INVALID_COMPANY_CODE_MSG = "유효하지 않은 회사 식별코드입니다. 담당자에게 코드를 확인해 주세요.";

    /**
     * 회사 식별코드 또는 초대 토큰으로 활성 제조사(협력사)를 검증하고 반환합니다.
     *
     * @param companyCode 회사 식별코드
     * @param inviteToken 제조사 초대 토큰
     * @return 검증된 활성 제조사 엔티티
     * @throws IllegalArgumentException 코드 또는 토큰이 유효하지 않은 경우
     */
    private Manufacturer resolveVerifiedManufacturer(String companyCode, String inviteToken) {
        if (inviteToken != null && !inviteToken.isBlank()) {
            try {
                ManufacturerInviteToken token = manufacturerInviteService.validateToken(inviteToken.trim());
                if (token.getManufacturer() != null && token.getManufacturer().isActive() && !token.getManufacturer().isDeleted()) {
                    return token.getManufacturer();
                }
            } catch (Exception e) {
                throw new IllegalArgumentException(INVALID_COMPANY_CODE_MSG);
            }
            throw new IllegalArgumentException(INVALID_COMPANY_CODE_MSG);
        }
        if (companyCode != null && !companyCode.isBlank()) {
            List<Manufacturer> matched = manufacturerRepository.findActiveByCompanyCode(companyCode.trim());
            if (!matched.isEmpty()) {
                return matched.get(0);
            }
        }
        throw new IllegalArgumentException(INVALID_COMPANY_CODE_MSG);
    }

    /**
     * 회원가입 전 본사(HQ) 또는 제조사(MANUFACTURER) 소속을 검증하고 활성 부서 목록을 반환합니다.
     *
     * @param dto 회사 구분 및 식별코드/초대토큰 요청 DTO
     * @return 검증 결과, 회사명 및 활성 부서 목록 맵
     */
    @Transactional(readOnly = true)
    public Map<String, Object> verifyCompany(VerifyCompanyRequestDto dto) {
        String type = (dto != null && dto.type() != null) ? dto.type().trim().toUpperCase() : "";
        String targetCompanyName;
        if ("HQ".equals(type)) {
            targetCompanyName = hqCompanyName;
        } else if ("MANUFACTURER".equals(type)) {
            Manufacturer mfr = resolveVerifiedManufacturer(dto.companyCode(), dto.inviteToken());
            targetCompanyName = mfr.getName();
        } else {
            throw new IllegalArgumentException("유효하지 않은 소속 구분입니다.");
        }

        List<Map<String, Object>> departments = departmentRepository
                .findByCompanyNameAndIsActiveTrueOrderByDisplayOrderAsc(targetCompanyName)
                .stream()
                .map(d -> Map.<String, Object>of("id", d.getId(), "name", d.getName()))
                .toList();

        return Map.of(
                "verified", true,
                "type", type,
                "companyName", targetCompanyName,
                "departments", departments
        );
    }

    /**
     * 신규 사용자 가입 신청을 처리합니다.
     * 비밀번호를 암호화하고 인증 토큰을 생성하여 이메일을 발송합니다.
     */
    @Transactional
    public void register(RegisterRequestDto dto, String baseUrl) {
        if (userRepository.findByUsername(dto.username()).isPresent()) {
            throw new IllegalArgumentException("이미 존재하는 아이디입니다.");
        }
        if (dto.email() != null && !dto.email().isBlank() &&
                userRepository.findByEmail(dto.email().trim()).isPresent()) {
            throw new IllegalArgumentException("이미 사용 중인 이메일 주소입니다.");
        }

        Manufacturer matchedManufacturer = null;
        String initialRole = RoleConstants.USER;
        String companyType = dto.companyType() != null ? dto.companyType().trim().toUpperCase() : "";
        boolean hasMfrCode = (dto.companyCode() != null && !dto.companyCode().isBlank())
                || (dto.inviteToken() != null && !dto.inviteToken().isBlank());
        String resolvedCompanyName = dto.companyName().trim();

        if ("MANUFACTURER".equals(companyType) || hasMfrCode) {
            matchedManufacturer = resolveVerifiedManufacturer(dto.companyCode(), dto.inviteToken());
            resolvedCompanyName = matchedManufacturer.getName();
            initialRole = RoleConstants.MANUFACTURER;
        } else if (manufacturerRepository.findByName(resolvedCompanyName).isPresent()) {
            throw new IllegalArgumentException(INVALID_COMPANY_CODE_MSG);
        }

        validatePasswordComplexity(dto.password());

        User newUser = User.builder()
                .username(dto.username().trim())
                .password(passwordEncoder.encode(dto.password()))
                .name(dto.name().trim())
                .companyName(resolvedCompanyName)
                .manufacturer(matchedManufacturer)
                .department(dto.department().trim())
                .phone(dto.phone().trim())
                .email(dto.email().trim())
                .role(initialRole)
                .enabled(false)
                .locked(false)
                .passwordResetRequired(false)
                .emailVerified(false)
                .verificationToken(UUID.randomUUID().toString())
                .build();

        User savedUser = userRepository.save(newUser);

        try {
            auditLogService.logAction(
                    savedUser.getUsername(),
                    "USER_REGISTER",
                    "신규 회원가입 신청",
                    String.format("신규 사용자 가입 신청 [ID: %s, 이메일: %s, 소속: %s, 초기부여권한: %s]",
                            savedUser.getUsername(), savedUser.getEmail(), savedUser.getCompanyName(), initialRole));
        } catch (Exception e) {
            log.warn("감사 로그 적재 실패 (회원가입): {}", e.getMessage());
        }
        log.info("[AUTH] New registration request saved: {} with role: {}", dto.username(), initialRole);

        try {
            // 이메일 인증 링크 발송
            emailService.sendVerificationEmail(newUser.getEmail(), newUser.getVerificationToken(),
                    baseUrl + "/api/auth");
        } catch (Exception e) {
            log.error("Failed to send verification email for {}: {}", newUser.getUsername(), e.getMessage());
        }
    }

    /**
     * 이메일 인증 토큰을 검증하고 사용자 상태를 업데이트합니다.
     */
    @Transactional
    public void verifyEmail(String token) {
        User user = userRepository.findByVerificationToken(token)
                .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 인증 토큰입니다."));

        user.setEmailVerified(true);
        user.setVerificationToken(null);
        User savedUser = userRepository.save(user);

        try {
            auditLogService.logAction(
                    savedUser.getUsername(),
                    "EMAIL_VERIFIED",
                    "이메일 인증 완료",
                    String.format("사용자 이메일 인증 완료 [ID: %s, 이메일: %s]", savedUser.getUsername(), savedUser.getEmail()));
        } catch (Exception e) {
            log.warn("감사 로그 적재 실패 (이메일 인증): {}", e.getMessage());
        }

        // 이메일 인증 완료 후 관리자 승인 대기 알림 발송
        try {
            notificationService.createNotification(
                    "신규 회원가입 승인 대기",
                    String.format("사용자 %s(%s, %s)님이 가입 신청을 완료했습니다. 승인이 필요합니다.",
                            savedUser.getName(), savedUser.getUsername(),
                            savedUser.getCompanyName() != null ? savedUser.getCompanyName() : "소속 없음"),
                    "USER_APPROVAL",
                    null, // targetUsername
                    "ROLE_ADMIN", // targetRole
                    null, // targetCompanyName
                    "/user-management" // linkUrl (사용자 관리 딥링크)
            );
        } catch (Exception e) {
            log.error("Failed to create user approval notification for {}: {}", savedUser.getUsername(),
                    e.getMessage());
        }
    }

    /**
     * 인증 이메일을 재발송합니다.
     */
    @Transactional
    public void resendVerification(String usernameOrEmail, String baseUrl) {
        if (usernameOrEmail == null || usernameOrEmail.isBlank()) {
            throw new IllegalArgumentException("아이디 또는 이메일을 입력해 주세요.");
        }
        String query = usernameOrEmail.trim();
        User user = userRepository.findByUsername(query)
                .or(() -> userRepository.findByEmail(query))
                .orElseThrow(() -> new IllegalArgumentException("일치하는 회원 정보를 찾을 수 없습니다."));

        if (user.isEmailVerified()) {
            throw new IllegalArgumentException("이미 이메일 인증이 완료된 계정입니다. 관리자 승인을 기다려 주시기 바랍니다.");
        }

        String newToken = UUID.randomUUID().toString();
        user.setVerificationToken(newToken);
        userRepository.save(user);

        emailService.sendVerificationEmail(user.getEmail(), newToken, baseUrl + "/api/auth");
        log.info("[AUTH] Verification email resent");
    }

    /**
     * 비밀번호 찾기 요청 시 기존 비밀번호를 즉시 변경하지 않고,
     * 일회용 랜덤 토큰(20분 만료, DB 에는 SHA-256 해시만 저장)을 발급해 알림 인터페이스로 전달합니다.
     */
    @Transactional
    public void processFindPassword(String username, String name, String email) {
        try {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user != null && user.getName() != null && user.getName().equals(name)
                    && user.getEmail() != null && user.getEmail().equals(email)) {
                byte[] tokenBytes = new byte[32];
                new java.security.SecureRandom().nextBytes(tokenBytes);
                String rawToken = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
                String tokenHash = sha256Hex(rawToken);

                com.example.ims.entity.PasswordResetToken resetToken = com.example.ims.entity.PasswordResetToken.builder()
                        .username(user.getUsername())
                        .tokenHash(tokenHash)
                        .expiresAt(java.time.LocalDateTime.now().plusMinutes(20))
                        .used(false)
                        .createdAt(java.time.LocalDateTime.now())
                        .build();
                passwordResetTokenRepository.save(resetToken);

                try {
                    auditLogService.logAction(
                            username,
                            "PASSWORD_RESET_TOKEN_ISSUED",
                            "비밀번호 재설정 토큰 발급",
                            String.format("일회용 비밀번호 재설정 토큰 발급 [ID: %s]", username));
                } catch (Exception ex) {
                    log.warn("감사 로그 적재 실패 (재설정 토큰 발급): {}", ex.getMessage());
                }

                if (passwordResetTokenNotifier != null) {
                    passwordResetTokenNotifier.notifyResetToken(email, name, rawToken);
                }
                log.info("[SECURITY] One-time password reset token issued for user: {}", username);
            }
        } catch (Exception e) {
            log.error("[SECURITY] Error during find-password process for user: {}", username, e);
        }
    }

    /**
     * 발급된 일회용 재설정 토큰(원문)의 SHA-256 해시·만료·재사용 여부를 검증한 뒤 새 비밀번호로 변경합니다.
     */
    @Transactional
    public void resetPasswordWithToken(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("유효하지 않은 재설정 토큰입니다.");
        }
        validatePasswordComplexity(newPassword);

        String tokenHash = sha256Hex(rawToken.trim());
        com.example.ims.entity.PasswordResetToken tokenEntity = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 재설정 토큰입니다."));

        if (tokenEntity.isUsed()) {
            throw new IllegalArgumentException("이미 사용된 재설정 토큰입니다.");
        }
        if (tokenEntity.getExpiresAt().isBefore(java.time.LocalDateTime.now())) {
            throw new IllegalArgumentException("만료된 재설정 토큰입니다.");
        }

        User user = userRepository.findByUsername(tokenEntity.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        tokenEntity.setUsed(true);
        passwordResetTokenRepository.save(tokenEntity);
        passwordResetTokenRepository.invalidateAll(user.getUsername());

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setLocked(false);
        user.setFailedAttempts(0);
        user.setPasswordResetRequired(false);
        userRepository.save(user);
        try {
            auditLogService.logAction(user.getUsername(), "PASSWORD_RESET_COMPLETED", "비밀번호 재설정 완료",
                    "이메일 링크를 통한 비밀번호 변경 및 계정 잠금 해제");
        } catch (Exception e) {
            log.warn("감사 로그 적재 실패 (링크 재설정): {}", e.getClass().getSimpleName());
        }
    }

    private String sha256Hex(String input) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 hashing failed", e);
        }
    }

    /**
     * 관리자 전용: 잠긴 사용자 계정 잠금 해제 및 실패 횟수 초기화
     */
    @Transactional
    public void unlockUser(Long userId, String modifier) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
        user.setLocked(false);
        user.setFailedAttempts(0);
        userRepository.save(user);

        try {
            auditLogService.logAction(
                    modifier != null ? modifier : "ADMIN",
                    "USER_UNLOCK",
                    "계정 잠금 해제",
                    String.format("사용자 [%s](ID:%d, %s) 계정 잠금 해제 및 실패 횟수 초기화", user.getName(), user.getId(),
                            user.getUsername()));
        } catch (Exception e) {
            log.warn("감사 로그 적재 실패 (계정 잠금 해제): {}", e.getMessage());
        }
    }

    /**
     * 관리자 전용: 사용자 비밀번호 직접 재설정 및 잠금 해제 (기존 호환 시그니처)
     */
    @Transactional
    public void resetUserPasswordByAdmin(Long userId, String newPassword, String modifier) {
        resetUserPasswordByAdmin(userId, "MANUAL", newPassword, true, modifier);
    }

    /**
     * 관리자 전용: 2가지 모드(MANUAL / RANDOM_EMAIL) 비밀번호 초기화 및 잠금 해제
     */
    @Transactional
    public String resetUserPasswordByAdmin(Long userId, String mode, String newPassword, Boolean bypassPolicy,
            String modifier) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        String effectiveMode = (mode != null && "RANDOM_EMAIL".equalsIgnoreCase(mode.trim())) ? "RANDOM_EMAIL"
                : "MANUAL";
        String rawPasswordToEncode;

        if ("RANDOM_EMAIL".equals(effectiveMode)) {
            if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                throw new IllegalArgumentException("사용자에 등록된 이메일이 없어 임시 비밀번호를 발송할 수 없습니다.");
            }
            EmailSender sender = emailSenderProvider.getIfAvailable();
            if (sender == null) {
                throw new IllegalStateException("메일 발송기가 설정되어 있지 않습니다.");
            }
            rawPasswordToEncode = generateSecureTempPassword(Math.max(8, tempPasswordLength));
            user.setPassword(passwordEncoder.encode(rawPasswordToEncode));
            user.setLocked(false);
            user.setFailedAttempts(0);
            user.setPasswordResetRequired(true);
            userRepository.save(user);

            String subject = "[QMS 품질관리시스템] 관리자 임시 비밀번호 안내";
            String body = String.format(
                    "<div style='font-family:sans-serif;line-height:1.6;'>"
                            + "<h3>임시 비밀번호 안내</h3>"
                            + "<p>안녕하세요, <strong>%s</strong>님 (%s).</p>"
                            + "<p>관리자에 의해 비밀번호가 초기화되었습니다. 아래 임시 비밀번호로 로그인 후 비밀번호를 변경해 주세요.</p>"
                            + "<div style='padding:12px 16px;background:#f1f5f9;border-radius:8px;font-size:16px;font-weight:bold;letter-spacing:1px;display:inline-block;'>%s</div>"
                            + "</div>",
                    user.getName() != null ? user.getName() : user.getUsername(),
                    user.getUsername(),
                    rawPasswordToEncode);
            try {
                sender.sendSecret(user.getEmail().trim(), subject, body);
            } catch (Exception e) {
                throw new IllegalStateException("임시 비밀번호 메일 발송에 실패하여 초기화가 취소되었습니다: " + e.getMessage(), e);
            }
        } else {
            if (newPassword == null || newPassword.isBlank()) {
                throw new IllegalArgumentException("새 비밀번호를 입력해 주세요.");
            }
            boolean shouldBypass = bypassPolicy == null || Boolean.TRUE.equals(bypassPolicy);
            if (!shouldBypass) {
                validatePasswordComplexity(newPassword);
            }
            rawPasswordToEncode = newPassword;
            user.setPassword(passwordEncoder.encode(rawPasswordToEncode));
            user.setLocked(false);
            user.setFailedAttempts(0);
            user.setPasswordResetRequired(true);
            userRepository.save(user);
        }

        try {
            auditLogService.logAction(
                    modifier != null ? modifier : "ADMIN",
                    "USER_PASSWORD_RESET_ADMIN",
                    "관리자 비밀번호 재설정 (" + effectiveMode + ")",
                    String.format("관리자에 의해 사용자 [%s](ID:%d, %s) 비밀번호 재설정(%s) 및 잠금 해제", user.getName(), user.getId(),
                            user.getUsername(), effectiveMode));
        } catch (Exception e) {
            log.warn("감사 로그 적재 실패 (관리자 비밀번호 재설정): {}", e.getMessage());
        }

        return "RANDOM_EMAIL".equals(effectiveMode)
                ? "임시 비밀번호를 생성하여 등록된 이메일로 발송했습니다."
                : "비밀번호가 성공적으로 변경되었습니다.";
    }

    /**
     * 영문 대소문자, 숫자, 특수문자가 최소 1자 이상 포함된 보안 임시 비밀번호를 생성합니다.
     *
     * @param length 생성할 비밀번호 길이
     * @return 생성된 임시 비밀번호 평문
     */
    private String generateSecureTempPassword(int length) {
        java.util.List<Character> chars = new java.util.ArrayList<>(length);
        chars.add(TEMP_PW_UPPER.charAt(SECURE_RANDOM.nextInt(TEMP_PW_UPPER.length())));
        chars.add(TEMP_PW_LOWER.charAt(SECURE_RANDOM.nextInt(TEMP_PW_LOWER.length())));
        chars.add(TEMP_PW_DIGITS.charAt(SECURE_RANDOM.nextInt(TEMP_PW_DIGITS.length())));
        chars.add(TEMP_PW_SPECIAL.charAt(SECURE_RANDOM.nextInt(TEMP_PW_SPECIAL.length())));
        for (int i = 4; i < length; i++) {
            chars.add(TEMP_PW_ALL.charAt(SECURE_RANDOM.nextInt(TEMP_PW_ALL.length())));
        }
        java.util.Collections.shuffle(chars, SECURE_RANDOM);
        StringBuilder sb = new StringBuilder(length);
        for (char c : chars) {
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * 사용자 본인 비밀번호 변경 (임시 비밀번호 필수 변경 또는 일반 변경)
     */
    @Transactional
    public void changePassword(String username, String currentPassword, String newPassword) {
        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException("새 비밀번호를 입력해 주세요.");
        }
        validatePasswordComplexity(newPassword);

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        // 임시 비밀번호 변경이 아닐 경우 기존 비밀번호 일치 여부 확인
        if (Boolean.FALSE.equals(user.getPasswordResetRequired()) && currentPassword != null
                && !currentPassword.isBlank()) {
            if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
                throw new IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.");
            }
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordResetRequired(false);
        user.setLocked(false);
        user.setFailedAttempts(0);
        userRepository.save(user);

        try {
            auditLogService.logAction(
                    username,
                    "USER_PASSWORD_CHANGE",
                    "비밀번호 변경",
                    String.format("사용자 [%s] 비밀번호 변경 완료", username));
        } catch (Exception e) {
            log.warn("감사 로그 적재 실패 (비밀번호 변경): {}", e.getMessage());
        }
    }

    /**
     * 비밀번호 복잡도 유효성 검사 (영문, 숫자, 특수기호 포함 8~64자리)
     */
    private void validatePasswordComplexity(String password) {
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw new IllegalArgumentException("비밀번호는 8자 이상 64자 이하이어야 합니다.");
        }
        boolean hasLetter = password.matches(".*[a-zA-Z].*");
        boolean hasDigit = password.matches(".*[0-9].*");
        boolean hasSpecial = password.matches(".*[!@#$%^&*()_+={}\\[\\]:;\"'<>,.?/\\\\|~`-].*");
        if (!hasLetter || !hasDigit || !hasSpecial) {
            throw new IllegalArgumentException("비밀번호는 영문, 숫자, 특수기호를 모두 포함해야 합니다.");
        }
    }
}
