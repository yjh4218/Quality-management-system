package com.example.ims.config;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * [기능 정의] Spring Security 폼 로그인 실패 시 보안 방어 및 상세 오류 응답을 처리하는 핸들러입니다.
 *
 * [주요 역할]
 * - 동일 IP의 연속 로그인 실패 횟수를 Caffeine 캐시(15분 TTL)로 추적하여 임계치 초과 시 429 Too Many Requests를 반환합니다.
 * - 일반 계정의 로그인 실패 횟수를 누적하여 5회 이상 실패 시 계정을 잠금 처리합니다.
 * - 비활성(`DisabledException` - 이메일 미인증/승인 대기/관리자 비활성화) 및 잠금(`LockedException`) 사유를 구분해 JSON 응답으로 반환합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 마스터 관리자(`admin`) 계정은 시스템 전체 락아웃(Lock-out) 방지를 위해 계정 잠금 대상에서 제외하며 IP 기반 429 차단으로 방어합니다.
 * - `X-Forwarded-For` 헤더를 우선 파싱하여 프록시 환경에서도 실제 클라이언트 IP를 식별합니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig` (formLogin failureHandler)
 * - `CustomAuthenticationSuccessHandler` (로그인 성공 시 IP 실패 카운트 초기화)
 * - `UserRepository`
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CustomAuthenticationFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private final UserRepository userRepository;

    @Value("${app.rate-limit.login-fail-per-ip:10}")
    private int maxIpFailures;

    // IP별 실패 횟수 트래킹 (15분간 보관)
    private final Cache<String, Integer> ipFailureCache = Caffeine.newBuilder()
            .expireAfterWrite(15, TimeUnit.MINUTES)
            .maximumSize(10000)
            .build();

    /**
     * 지정된 클라이언트 IP의 로그인 실패 횟수 캐시를 초기화합니다.
     *
     * @param ip 실패 카운트를 초기화할 클라이언트 IP 주소
     */
    public void resetFailureCount(String ip) {
        if (ip != null) {
            ipFailureCache.invalidate(ip);
        }
    }

    /**
     * 인증 실패 시 IP별 DoS 임계치 검사, 계정 실패 횟수 누적/잠금, 원인별 401/429 JSON 응답을 수행합니다.
     *
     * @param request   현재 HTTP 요청
     * @param response  HTTP 응답 객체
     * @param exception 발생한 Spring Security 인증 예외
     * @throws IOException      응답 출력 중 입출력 오류 발생 시
     * @throws ServletException 서블릿 처리 오류 발생 시
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException, ServletException {
        String username = request.getParameter("username");
        String clientIp = getClientIp(request);

        // IP 기반 DoS 방어: 동일 IP 실패 초과 시 계정 잠금 대신 IP 블록 429 응답
        Integer ipFailures = ipFailureCache.get(clientIp, k -> 0) + 1;
        ipFailureCache.put(clientIp, ipFailures);

        if (ipFailures > maxIpFailures) {
            log.warn("IP DoS 감지: IP {}에서 {}회 이상 로그인 실패", clientIp, maxIpFailures);
            response.setStatus(429); // Too Many Requests
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("해당 IP에서 로그인 실패 횟수가 초과되었습니다. 15분 후 다시 시도해 주세요.");
            response.getWriter().flush();
            return;
        }

        Optional<User> userOpt = (username != null && !username.isBlank()) 
                ? userRepository.findByUsername(username.trim()) 
                : Optional.empty();

        userOpt.ifPresent(user -> {
            if (user.isEnabled() && !user.isLocked()) {
                // [보안/가용성] 마스터 관리자('admin') 계정은 시스템 락아웃(Lock-out) 방지를 위해 계정 잠금 대상에서 제외 (IP 블록으로 무차별 공격 방어)
                if ("admin".equals(user.getUsername())) {
                    log.warn("[SECURITY] Admin account failed login attempt, keeping unlocked to prevent system lockout.");
                    return;
                }
                user.setFailedAttempts(user.getFailedAttempts() + 1);
                if (user.getFailedAttempts() >= 5) {
                    user.setLocked(true);
                }
                userRepository.save(user);
            }
        });

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");

        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isEmpty()) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Access-Control-Allow-Credentials", "true");
        }
        
        String errorMessage = "아이디 또는 비밀번호가 일치하지 않습니다.";
        boolean isDisabled = (exception instanceof org.springframework.security.authentication.DisabledException) ||
                (exception.getMessage() != null && exception.getMessage().contains("User is disabled"));
        boolean isLocked = (exception instanceof org.springframework.security.authentication.LockedException) ||
                (exception.getMessage() != null && exception.getMessage().contains("User account is locked"));

        if (isDisabled) {
            if (userOpt.isPresent()) {
                User u = userOpt.get();
                if (!u.isEmailVerified()) {
                    errorMessage = "이메일 인증이 완료되지 않았습니다. 수신하신 이메일의 인증 링크를 먼저 확인해 주세요.";
                } else if (u.getLastLogin() == null) {
                    errorMessage = "관리자 가입 승인 대기 중입니다. 관리자 승인이 완료되면 이용하실 수 있습니다.";
                } else {
                    errorMessage = "비활성화 된 계정으로 관리자에게 문의해주시기 바랍니다.";
                }
            } else {
                errorMessage = "비활성화 된 계정으로 관리자에게 문의해주시기 바랍니다.";
            }
        } else if (isLocked) {
            errorMessage = "비밀번호 5회 오류로 인해 계정이 잠겼습니다. 본인인증으로 비밀번호를 재설정하거나 관리자에게 문의해 주시기 바랍니다.";
        }

        log.info("로그인 실패 - 계정: {}, IP: {}, 예외: {}, 메시지: {}", username, clientIp, exception.getClass().getSimpleName(), errorMessage);
        
        String jsonBody = String.format("{\"error\":\"Unauthorized\",\"message\":\"%s\",\"success\":false}", errorMessage);
        response.getWriter().write(jsonBody);
        response.getWriter().flush();
    }

    /**
     * `X-Forwarded-For` 헤더 또는 `remoteAddr`에서 실제 클라이언트 IP를 추출합니다.
     *
     * @param request 현재 HTTP 요청
     * @return 추출된 클라이언트 IP 문자열
     */
    private String getClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isEmpty()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
