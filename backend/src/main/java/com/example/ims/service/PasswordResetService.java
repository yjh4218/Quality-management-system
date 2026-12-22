package com.example.ims.service;

import com.example.ims.dto.PasswordResetDto;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 비밀번호 재설정(본인인증 및 토큰 기반 재설정) 비즈니스 로직 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 사용자 계정 확인, 이메일/SMS 6자리 인증코드 발송 및 검증, 일회성 재설정 토큰 발급과 비밀번호 변경·잠금 해제를 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>1단계: 계정 존재 여부 확인 및 이메일/휴대폰 번호 마스킹 반환({@link #checkUser})</li>
 *   <li>2단계: {@link SecureRandom} 기반 6자리 인증코드 발송({@link #sendVerificationCode}) 및 검증 후 1회용 토큰 발급({@link #verifyCode})</li>
 *   <li>3단계: 재설정 토큰 검증, 비밀번호 정책 검사, 암호화 저장 및 계정 잠금 해제({@link #confirmReset})</li>
 *   <li>주기적 스케줄링을 통한 만료 세션 정리({@link #cleanupExpiredSessions})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>{@code checkUser}는 {@code @Transactional(readOnly = true)}, {@code confirmReset}은 {@code @Transactional}을 적용합니다.</li>
 *   <li>1분 내 재발송 제한(Rate Limiting), 인증코드 3분 유효 및 5회 오류 시 세션 폐기, 재설정 토큰 10분 유효 및 사용 즉시 파기 정책을 적용합니다.</li>
 *   <li>인메모리 {@link ConcurrentHashMap}에 세션을 관리하며 5분 주기로 만료 세션을 일괄 정리합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link UserRepository}, {@link MailService}, {@link SmsService}, {@link PasswordEncoder}, {@link AuditLogService}
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.ims.repository.PasswordResetTokenRepository linkTokens;

    private final UserRepository userRepository;
    private final MailService mailService;
    private final SmsService smsService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    // 인증코드 캐시: username -> VerificationSession (유효시간: 3분)
    private final Map<String, VerificationSession> codeSessions = new ConcurrentHashMap<>();
    
    // 재설정 토큰 캐시: resetToken -> ResetTokenSession (유효시간: 10분)
    private final Map<String, ResetTokenSession> resetTokenSessions = new ConcurrentHashMap<>();

    private final SecureRandom secureRandom = new SecureRandom();

    private static final int MAX_CODES_PER_HOUR = 5;

    // username -> 최근 1시간 발송 시각
    private final Map<String, java.util.Deque<Instant>> sendHistory = new ConcurrentHashMap<>();

    /** 재발송 간격과 시간당 횟수를 확인하고 새 코드를 원자적으로 등록한다. */
    private synchronized void reserveCode(String username, String code, String method) {
        Instant now = Instant.now();
        VerificationSession existing = codeSessions.get(username);
        if (existing != null && now.isBefore(existing.lastSentAt().plusSeconds(60))) {
            long remaining = 60 - (now.getEpochSecond() - existing.lastSentAt().getEpochSecond());
            throw new IllegalStateException(String.format("인증번호가 이미 발송되었습니다. %d초 후에 다시 시도해주세요.", Math.max(1, remaining)));
        }
        java.util.Deque<Instant> sent = sendHistory.computeIfAbsent(username, k -> new java.util.ArrayDeque<>());
        while (!sent.isEmpty() && sent.peekFirst().isBefore(now.minusSeconds(3600))) {
            sent.pollFirst();
        }
        if (sent.size() >= MAX_CODES_PER_HOUR) {
            throw new IllegalStateException("인증번호 요청이 너무 많습니다. 1시간 후에 다시 시도해주세요.");
        }
        sent.addLast(now);
        codeSessions.put(username, new VerificationSession(code, method, now.plusSeconds(180), now, 0));
    }

    private record VerificationSession(
            String code,
            String method,
            Instant expiresAt,
            Instant lastSentAt,
            int attemptCount
    ) {}

    private record ResetTokenSession(
            String username,
            Instant expiresAt
    ) {}

    /**
     * 1단계: 사용자 계정 존재 여부를 확인하고 마스킹된 연락처 정보를 반환합니다.
     *
     * @param username 사용자 아이디
     * @return 마스킹된 이메일/휴대폰 및 잠금 상태 응답 DTO
     * @throws IllegalArgumentException 계정을 찾을 수 없는 경우
     * @throws IllegalStateException    등록된 이메일 및 휴대폰 번호가 모두 없는 경우
     */
    @Transactional(readOnly = true)
    public PasswordResetDto.CheckUserResponse checkUser(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("입력하신 아이디를 가진 계정을 찾을 수 없습니다."));

        String email = user.getEmail();
        String phone = user.getPhone();

        boolean hasEmail = email != null && !email.trim().isEmpty();
        boolean hasPhone = phone != null && !phone.trim().isEmpty();

        if (!hasEmail && !hasPhone) {
            throw new IllegalStateException("해당 계정에는 등록된 이메일 또는 휴대폰 번호가 없어 직접 재설정할 수 없습니다. 시스템 관리자에게 문의하세요.");
        }

        return new PasswordResetDto.CheckUserResponse(
                user.getUsername(),
                maskEmail(email),
                maskPhone(phone),
                hasEmail,
                hasPhone,
                user.isLocked()
        );
    }

    /**
     * 2단계-1: 6자리 인증코드를 생성하여 이메일 또는 SMS로 발송합니다. (1분 재발송 제한 적용)
     *
     * @param username 사용자 아이디
     * @param method   인증 수단 ({@code EMAIL} 또는 {@code PHONE})
     * @throws IllegalArgumentException 계정/연락처가 없거나 지원하지 않는 인증 수단인 경우
     * @throws IllegalStateException    1분 내 재발송 제한에 걸린 경우
     */
    public void sendVerificationCode(String username, String method) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("계정을 찾을 수 없습니다."));

        // 6자리 난수 생성 (000000 ~ 999999)
        String code = String.format("%06d", secureRandom.nextInt(1000000));
        reserveCode(username, code, method);

        if ("EMAIL".equalsIgnoreCase(method)) {
            if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                throw new IllegalArgumentException("계정에 등록된 이메일 주소가 없습니다.");
            }
            try {
                mailService.sendVerificationCode(user.getEmail(), user.getName(), code);
            } catch (IllegalStateException e) {
                codeSessions.remove(username);
                throw e;
            }
        } else if ("PHONE".equalsIgnoreCase(method)) {
            if (user.getPhone() == null || user.getPhone().trim().isEmpty()) {
                throw new IllegalArgumentException("계정에 등록된 휴대폰 번호가 없습니다.");
            }
            if (!smsService.sendVerificationCode(user.getPhone(), code)) {
                codeSessions.remove(username);
                throw new IllegalStateException("문자 인증은 아직 지원하지 않습니다. 이메일 인증을 이용해 주세요.");
            }
        } else {
            throw new IllegalArgumentException("지원하지 않는 인증 수단입니다: " + method);
        }

        try {
            auditLogService.logAction(username, "PASSWORD_RESET_CODE_SENT", "인증코드 발송", 
                    String.format("[%s] 수단으로 비밀번호 재설정 인증번호 발송", method));
        } catch (Exception e) {
            log.warn("감사로그 기록 실패: {}", e.getMessage());
        }
    }

    /**
     * 2단계-2: 사용자가 입력한 6자리 인증코드를 검증하고 10분 유효한 1회용 재설정 토큰을 발급합니다.
     *
     * @param username 사용자 아이디
     * @param code     입력된 6자리 인증코드
     * @return 발급된 재설정 토큰 및 유효시간(초) 응답 DTO
     * @throws IllegalArgumentException 코드 만료, 5회 오류 초과 또는 코드 불일치 시
     */
    public synchronized PasswordResetDto.VerifyCodeResponse verifyCode(String username, String code) {
        VerificationSession session = codeSessions.get(username);
        Instant now = Instant.now();

        if (session == null || now.isAfter(session.expiresAt())) {
            codeSessions.remove(username);
            throw new IllegalArgumentException("인증번호 유효시간(3분)이 만료되었거나 발송 내역이 없습니다. 다시 발송해주세요.");
        }

        if (session.attemptCount() >= 5) {
            throw new IllegalArgumentException("인증번호 입력 오류 5회 초과로 인증이 취소되었습니다. 인증번호를 다시 발송해주세요.");
        }

        if (!session.code().equals(code.trim())) {
            // 실패 카운트 증가
            codeSessions.put(username, new VerificationSession(
                    session.code(),
                    session.method(),
                    session.expiresAt(),
                    session.lastSentAt(),
                    session.attemptCount() + 1
            ));
            int remaining = 5 - (session.attemptCount() + 1);
            throw new IllegalArgumentException(String.format("인증번호가 일치하지 않습니다. (남은 시도 횟수: %d회)", remaining));
        }

        // 인증 성공: 코드 세션 삭제 및 10분 유효 resetToken 발급
        codeSessions.remove(username);
        String resetToken = UUID.randomUUID().toString();
        resetTokenSessions.put(resetToken, new ResetTokenSession(username, now.plusSeconds(600))); // 10분

        try {
            auditLogService.logAction(username, "PASSWORD_RESET_VERIFIED", "본인인증 성공", "인증코드 일치 확인 완료");
        } catch (Exception e) {
            // Ignore
        }

        return new PasswordResetDto.VerifyCodeResponse(resetToken, 600);
    }

    /**
     * 3단계: 1회용 재설정 토큰을 검증한 뒤 새 비밀번호를 암호화 저장하고 계정 잠금을 해제합니다.
     *
     * @param username    사용자 아이디
     * @param resetToken  검증된 1회용 재설정 토큰
     * @param newPassword 새 비밀번호 평문
     * @throws IllegalArgumentException 토큰 만료/불일치, 비밀번호 강도 미달 또는 계정 미존재 시
     */
    @Transactional
    public void confirmReset(String username, String resetToken, String newPassword) {
        ResetTokenSession tokenSession = resetTokenSessions.get(resetToken);
        Instant now = Instant.now();

        if (tokenSession == null || now.isAfter(tokenSession.expiresAt()) || !tokenSession.username().equals(username)) {
            resetTokenSessions.remove(resetToken);
            throw new IllegalArgumentException("비밀번호 재설정 인증 세션이 만료되었습니다. 처음부터 다시 진행해주세요.");
        }

        // 비밀번호 강도 검증
        validatePasswordStrength(newPassword);

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("계정을 찾을 수 없습니다."));

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setLocked(false);
        user.setFailedAttempts(0);
        user.setPasswordResetRequired(false);
        userRepository.save(user);

        if (linkTokens != null) linkTokens.invalidateAll(username);

        // 사용한 토큰 즉시 파기
        resetTokenSessions.remove(resetToken);

        try {
            auditLogService.logAction(username, "PASSWORD_RESET_COMPLETED", "비밀번호 재설정 완료", "본인인증을 통한 비밀번호 변경 및 계정 잠금 해제");
        } catch (Exception e) {
            log.warn("감사로그 기록 실패: {}", e.getMessage());
        }
    }

    private void validatePasswordStrength(String password) {
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw new IllegalArgumentException("비밀번호는 8자 이상 64자 이하이어야 합니다.");
        }
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = password.chars().anyMatch(ch -> "!@#$%^&*()_+-=[]{}|;:,.<>?".indexOf(ch) >= 0);

        if (!hasLetter || !hasDigit || !hasSpecial) {
            throw new IllegalArgumentException("비밀번호는 영문, 숫자, 특수문자를 각각 최소 1개 이상 포함해야 합니다.");
        }
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "";
        String[] parts = email.split("@");
        String idPart = parts[0];
        String domain = parts[1];

        if (idPart.length() <= 2) {
            return idPart.charAt(0) + "*@" + domain;
        } else {
            return idPart.substring(0, 2) + "***@" + domain;
        }
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) return "";
        String clean = phone.replaceAll("[^0-9]", "");
        if (clean.length() == 11) {
            return clean.substring(0, 3) + "-****-" + clean.substring(7);
        } else if (clean.length() == 10) {
            return clean.substring(0, 3) + "-***-" + clean.substring(6);
        }
        return phone;
    }

    /**
     * 5분마다 만료된 인증코드 세션 및 재설정 토큰 세션을 메모리에서 정리합니다.
     */
    @org.springframework.scheduling.annotation.Scheduled(fixedRate = 300000)
    public void cleanupExpiredSessions() {
        Instant now = Instant.now();
        codeSessions.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
        resetTokenSessions.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
    }
}

